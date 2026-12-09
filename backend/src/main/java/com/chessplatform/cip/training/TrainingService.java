package com.chessplatform.cip.training;

import com.chessplatform.cip.analysis.engine.EngineEvaluation;
import com.chessplatform.cip.analysis.engine.EngineService;
import com.chessplatform.cip.analysis.engine.EngineUnavailableException;
import com.chessplatform.cip.chess.AppliedMoveResult;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.CurrentUserProvider;
import com.chessplatform.cip.repertoire.RepertoireEntity;
import com.chessplatform.cip.repertoire.RepertoireImportException;
import com.chessplatform.cip.shared.config.AppProperties;
import com.chessplatform.cip.shared.web.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class TrainingService {

	private static final int FEEDBACK_ENGINE_MOVETIME_MS = 250;
	private static final int PLAYABLE_CP_THRESHOLD = 30;

	private final CurrentUserProvider currentUserProvider;
	private final TrainingExerciseRepository exerciseRepository;
	private final LearningCardRepository cardRepository;
	private final ReviewRepository reviewRepository;
	private final FsrsSchedulerService fsrsSchedulerService;
	private final ChessService chessService;
	private final EngineService engineService;
	private final AppProperties properties;
	private final Clock clock;

	public TrainingService(
			CurrentUserProvider currentUserProvider,
			TrainingExerciseRepository exerciseRepository,
			LearningCardRepository cardRepository,
			ReviewRepository reviewRepository,
			FsrsSchedulerService fsrsSchedulerService,
			ChessService chessService,
			EngineService engineService,
			AppProperties properties,
			Clock clock) {
		this.currentUserProvider = currentUserProvider;
		this.exerciseRepository = exerciseRepository;
		this.cardRepository = cardRepository;
		this.reviewRepository = reviewRepository;
		this.fsrsSchedulerService = fsrsSchedulerService;
		this.chessService = chessService;
		this.engineService = engineService;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public TrainingQueueResponse getDueQueue() {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		Instant now = Instant.now(clock);
		List<TrainingQueueResponse.QueueCardDto> cards = cardRepository.findDueQueue(user.getId(), now).stream()
				.map(c -> {
					RepertoireEntity rep = c.getExercise().getRepertoireNode().getRepertoire();
					return new TrainingQueueResponse.QueueCardDto(
							c.getId(),
							c.getExercise().getId(),
							c.getExercise().getRepertoireNode().getId(),
							rep.getName(),
							rep.getPlayerSide().name(),
							isEditableBy(rep, user),
							c.getExercise().getFen(),
							c.getExercise().getAcceptedMoves().stream().map(AcceptedMove::moveUci).toList(),
							c.getFsrsState().name(),
							c.getOriginType().name(),
							c.getPriorityBoost(),
							c.getDueAt()
					);
				})
				.toList();
		return new TrainingQueueResponse(cards.size(), cards);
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

	@Transactional
	public AttemptResponse submitAttempt(UUID exerciseId, SubmitAttemptRequest request) {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		TrainingExerciseEntity exercise = exerciseRepository.findById(exerciseId)
				.orElseThrow(() -> new ResourceNotFoundException("Ejercicio no encontrado: " + exerciseId));

		LearningCardEntity card = cardRepository.findByUserIdAndExerciseId(user.getId(), exerciseId)
				.orElseThrow(() -> new ResourceNotFoundException("Tarjeta no encontrada para el ejercicio: " + exerciseId));

		RepertoireEntity rep = exercise.getRepertoireNode().getRepertoire();
		boolean editable = isEditableBy(rep, user);

		// Regla 3.3 #1: validación estricta vía legalMoves()
		AppliedMoveResult applied = chessService.applyUciMove(exercise.getFen(), request.moveUci());
		String normalizedUci = applied.moveUci();

		Optional<AcceptedMove> matchedAccepted = exercise.getAcceptedMoves().stream()
				.filter(m -> m.moveUci().equalsIgnoreCase(normalizedUci))
				.findFirst();

		boolean wasAccepted = matchedAccepted.isPresent();
		FeedbackKind feedbackKind;
		Integer centipawnLoss = null;
		String engineBestSan = null;
		String responseExplanation = exercise.getExplanation();

		if (wasAccepted) {
			AcceptanceType type = AcceptanceType.valueOf(matchedAccepted.get().moveRole());
			if (type == AcceptanceType.PRIMARY) {
				feedbackKind = FeedbackKind.OPTIMAL;
			} else {
				feedbackKind = FeedbackKind.VALID_ALTERNATIVE;
				responseExplanation = "Alternativa válida (existe una línea principal preferida)."
						+ (matchedAccepted.get().explanation() != null
						? " " + matchedAccepted.get().explanation()
						: "");
			}
		} else {
			OffBookEvaluation offBook = evaluateOffBookMove(exercise.getFen(), applied);
			centipawnLoss = offBook.centipawnLoss();
			engineBestSan = offBook.engineBestSan();
			if (centipawnLoss != null && centipawnLoss < PLAYABLE_CP_THRESHOLD) {
				feedbackKind = FeedbackKind.OFF_BOOK_PLAYABLE;
				responseExplanation = "Jugada sólida fuera de tu repertorio (diferencia < 0.30 peones), "
						+ "pero el ejercicio evalúa la memoria de tu repertorio.";
			} else {
				feedbackKind = FeedbackKind.TACTICAL_ERROR;
			}
		}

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
				feedbackKind,
				effectiveRating,
				normalizedUci,
				applied.moveSan(),
				centipawnLoss,
				engineBestSan,
				editable,
				exercise.getAcceptedMoves(),
				responseExplanation,
				newState,
				snapshot.dueAt(),
				snapshot.retrievability()
		);
	}

	@Transactional
	public List<AcceptedMove> addAcceptedMove(UUID exerciseId, AddAcceptedMoveRequest request) {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		TrainingExerciseEntity exercise = exerciseRepository.findById(exerciseId)
				.orElseThrow(() -> new ResourceNotFoundException("Ejercicio no encontrado: " + exerciseId));

		RepertoireEntity rep = exercise.getRepertoireNode().getRepertoire();
		if (!isEditableBy(rep, user)) {
			throw new RepertoireImportException(
					"REPERTOIRE_NOT_EDITABLE",
					"No se pueden añadir alternativas en un repertorio oficial o de otro usuario.",
					List.of("Repertorio '" + rep.getName() + "' de solo lectura.")
			);
		}

		if (request.acceptanceType() == AcceptanceType.PRIMARY) {
			throw new IllegalArgumentException("Usa la edición de aristas del grafo para cambiar la jugada PRIMARY.");
		}

		AppliedMoveResult applied = chessService.applyUciMove(exercise.getFen(), request.moveUci());

		ExerciseAcceptedMoveEntity existing = exercise.getAcceptedMoveEntities().stream()
				.filter(m -> m.getMoveUci().equalsIgnoreCase(applied.moveUci()))
				.findFirst()
				.orElse(null);

		if (existing != null) {
			if (existing.getAcceptanceType() == AcceptanceType.PRIMARY) {
				throw new IllegalArgumentException("La jugada ya es la línea principal (PRIMARY) del ejercicio.");
			}
			existing.setAcceptanceType(request.acceptanceType());
			if (request.explanation() != null) {
				existing.setExplanation(request.explanation());
			}
		} else {
			exercise.addAcceptedMove(new ExerciseAcceptedMoveEntity(
					UUID.randomUUID(),
					exercise,
					applied.moveUci(),
					applied.moveSan(),
					request.acceptanceType(),
					request.explanation()
			));
		}

		exerciseRepository.save(exercise);
		return exercise.getAcceptedMoves();
	}

	@Transactional
	public LearningCardEntity prioritizeForGameDiagnostic(UUID userId, UUID repertoireNodeId) {
		TrainingExerciseEntity exercise = exerciseRepository.findByRepertoireNodeId(repertoireNodeId)
				.orElseThrow(() -> new ResourceNotFoundException(
						"No existe ejercicio para el nodo de repertorio: " + repertoireNodeId));

		LearningCardEntity card = cardRepository.findByUserIdAndExerciseId(userId, exercise.getId())
				.orElseGet(() -> cardRepository.save(new LearningCardEntity(
						UUID.randomUUID(),
						currentUserProvider.getCurrentUser(),
						exercise,
						FsrsState.LEARNING,
						0,
						null,
						null,
						Instant.now(clock),
						null,
						properties.fsrs().desiredRetention(),
						CardOriginType.GAME_DIAGNOSTIC,
						0
				)));

		card.prioritizeForGameDiagnostic(Instant.now(clock));
		return cardRepository.save(card);
	}

	private OffBookEvaluation evaluateOffBookMove(String fenBefore, AppliedMoveResult applied) {
		try {
			EngineEvaluation beforeEval = engineService.evaluatePosition(fenBefore, FEEDBACK_ENGINE_MOVETIME_MS);
			int evalBeforeCp = beforeEval.scoreCpFromSideToMove();

			int evalAfterCp;
			if (applied.checkmate()) {
				evalAfterCp = 10000;
			} else if (applied.stalemate()) {
				evalAfterCp = 0;
			} else {
				EngineEvaluation afterEval = engineService.evaluatePosition(applied.fenAfter(), FEEDBACK_ENGINE_MOVETIME_MS);
				evalAfterCp = -afterEval.scoreCpFromSideToMove();
			}

			int loss = Math.max(0, evalBeforeCp - evalAfterCp);
			String bestSan = chessService.applyUciMove(fenBefore, beforeEval.bestMoveUci()).moveSan();
			return new OffBookEvaluation(loss, bestSan);
		} catch (EngineUnavailableException ex) {
			return new OffBookEvaluation(null, null);
		}
	}

	private boolean isEditableBy(RepertoireEntity repertoire, AppUserEntity user) {
		return repertoire.getOwnerUser() != null && repertoire.getOwnerUser().getId().equals(user.getId());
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

	private record OffBookEvaluation(Integer centipawnLoss, String engineBestSan) {
	}
}