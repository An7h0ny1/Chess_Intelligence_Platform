package com.chessplatform.cip.training;

import com.chessplatform.cip.chess.AppliedMoveResult;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.CurrentUserProvider;
import com.chessplatform.cip.shared.web.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class TrainingService {

	private final CurrentUserProvider currentUserProvider;
	private final TrainingExerciseRepository exerciseRepository;
	private final LearningCardRepository cardRepository;
	private final ReviewRepository reviewRepository;
	private final FsrsSchedulerService fsrsSchedulerService;
	private final ChessService chessService;
	private final Clock clock;

	public TrainingService(
			CurrentUserProvider currentUserProvider,
			TrainingExerciseRepository exerciseRepository,
			LearningCardRepository cardRepository,
			ReviewRepository reviewRepository,
			FsrsSchedulerService fsrsSchedulerService,
			ChessService chessService,
			Clock clock) {
		this.currentUserProvider = currentUserProvider;
		this.exerciseRepository = exerciseRepository;
		this.cardRepository = cardRepository;
		this.reviewRepository = reviewRepository;
		this.fsrsSchedulerService = fsrsSchedulerService;
		this.chessService = chessService;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public TrainingQueueResponse getDueQueue() {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		Instant now = Instant.now(clock);
		List<TrainingQueueResponse.QueueCardDto> cards = cardRepository.findDueQueue(user.getId(), now).stream()
				.map(c -> new TrainingQueueResponse.QueueCardDto(
						c.getId(),
						c.getExercise().getId(),
						c.getExercise().getRepertoireNode().getId(),
						c.getExercise().getRepertoireNode().getRepertoire().getName(),
						c.getExercise().getRepertoireNode().getRepertoire().getPlayerSide().name(),
						c.getExercise().getFen(),
						c.getExercise().getAcceptedMoves().stream().map(AcceptedMove::moveUci).toList(),
						c.getFsrsState().name(),
						c.getOriginType().name(),
						c.getPriorityBoost(),
						c.getDueAt()
				))
				.toList();
		return new TrainingQueueResponse(cards.size(), cards);
	}

	@Transactional
	public AttemptResponse submitAttempt(UUID exerciseId, SubmitAttemptRequest request) {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		TrainingExerciseEntity exercise = exerciseRepository.findById(exerciseId)
				.orElseThrow(() -> new ResourceNotFoundException("Ejercicio no encontrado: " + exerciseId));

		LearningCardEntity card = cardRepository.findByUserIdAndExerciseId(user.getId(), exerciseId)
				.orElseThrow(() -> new ResourceNotFoundException("Tarjeta no encontrada para el ejercicio: " + exerciseId));

		// Regla 3.3 #1: validación estricta vía legalMoves() antes de mutar nada
		AppliedMoveResult applied = chessService.applyUciMove(exercise.getFen(), request.moveUci());
		String normalizedUci = applied.moveUci();

		boolean wasAccepted = exercise.getAcceptedMoves().stream()
				.anyMatch(m -> m.moveUci().equalsIgnoreCase(normalizedUci));

		FsrsRating effectiveRating = resolveEffectiveRating(wasAccepted, request);
		Instant now = Instant.now(clock);

		FsrsSnapshot snapshot = fsrsSchedulerService.applyReview(card, effectiveRating, now, request.durationMs());
		FsrsState newState = FsrsState.valueOf(snapshot.state());

		card.applyReviewOutcome(
				newState,
				snapshot.step(),
				snapshot.stability(),
				snapshot.difficulty(),
				snapshot.dueAt(),
				snapshot.lastReviewAt(),
				wasAccepted && card.getPriorityBoost() > 0
		);
		cardRepository.save(card);

		reviewRepository.save(new ReviewEntity(
				UUID.randomUUID(),
				card,
				effectiveRating,
				normalizedUci,
				wasAccepted,
				request.hintsUsed(),
				request.durationMs(),
				now,
				snapshot
		));

		return new AttemptResponse(
				card.getId(),
				exercise.getId(),
				wasAccepted,
				effectiveRating,
				normalizedUci,
				applied.moveSan(),
				exercise.getAcceptedMoves(),
				exercise.getExplanation(),
				newState,
				snapshot.dueAt(),
				snapshot.retrievability()
		);
	}

	@Transactional
	public LearningCardEntity prioritizeForGameDiagnostic(UUID userId, UUID repertoireNodeId) {
		TrainingExerciseEntity exercise = exerciseRepository.findByRepertoireNodeId(repertoireNodeId)
				.orElseThrow(() -> new ResourceNotFoundException(
						"No existe ejercicio para el nodo de repertorio: " + repertoireNodeId));

		LearningCardEntity card = cardRepository.findByUserIdAndExerciseId(userId, exercise.getId())
				.orElseThrow(() -> new ResourceNotFoundException(
						"No existe tarjeta para el usuario en el ejercicio: " + exercise.getId()));

		card.prioritizeForGameDiagnostic(Instant.now(clock));
		return cardRepository.save(card);
	}

	private FsrsRating resolveEffectiveRating(boolean wasAccepted, SubmitAttemptRequest request) {
		if (!wasAccepted) {
			return FsrsRating.AGAIN;
		}
		if (request.hintsUsed() > 0) {
			return FsrsRating.HARD;
		}
		if (request.requestedRating() == null) {
			return FsrsRating.GOOD;
		}
		if (request.requestedRating() == FsrsRating.AGAIN) {
			throw new IllegalArgumentException("Una jugada aceptada no puede calificarse manualmente como AGAIN.");
		}
		return request.requestedRating();
	}

	@Transactional
	public TrainingQueueResponse pullUpcomingCards(int limit) {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		Instant now = Instant.now(clock);
		List<LearningCardEntity> upcoming = cardRepository.findUpcomingCards(user.getId(), now);
		upcoming.stream().limit(limit).forEach(card -> {
			card.pullDueToNow(now);
			cardRepository.save(card);
		});
		return getDueQueue();
	}
}