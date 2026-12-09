package com.chessplatform.cip.training;

import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.repertoire.MoveRole;
import com.chessplatform.cip.repertoire.RepertoireEdgeEntity;
import com.chessplatform.cip.repertoire.RepertoireEdgeRepository;
import com.chessplatform.cip.repertoire.RepertoireEntity;
import com.chessplatform.cip.repertoire.RepertoireNodeEntity;
import com.chessplatform.cip.repertoire.RepertoireNodeRepository;
import com.chessplatform.cip.shared.config.AppProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

@Service
public class TrainingSetupService {

	private static final int MAX_NEW_CARDS_PER_DAY = 5;

	private final RepertoireNodeRepository nodeRepository;
	private final RepertoireEdgeRepository edgeRepository;
	private final TrainingExerciseRepository exerciseRepository;
	private final LearningCardRepository cardRepository;
	private final ChessService chessService;
	private final AppProperties properties;
	private final Clock clock;

	public TrainingSetupService(
			RepertoireNodeRepository nodeRepository,
			RepertoireEdgeRepository edgeRepository,
			TrainingExerciseRepository exerciseRepository,
			LearningCardRepository cardRepository,
			ChessService chessService,
			AppProperties properties,
			Clock clock) {
		this.nodeRepository = nodeRepository;
		this.edgeRepository = edgeRepository;
		this.exerciseRepository = exerciseRepository;
		this.cardRepository = cardRepository;
		this.chessService = chessService;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional
	public void generateExercisesAndEnrollUser(RepertoireEntity repertoire, AppUserEntity user) {
		List<RepertoireNodeEntity> orderedNodes = orderNodesByBfsFromRoot(repertoire.getId());
		List<TrainingExerciseEntity> userTurnExercises = new ArrayList<>();

		for (RepertoireNodeEntity node : orderedNodes) {
			if (!node.isUserTurn()) {
				continue;
			}
			List<RepertoireEdgeEntity> outgoing = edgeRepository.findAllByFromNodeIdAndArchivedFalse(node.getId());
			if (outgoing.isEmpty()) {
				continue;
			}

			TrainingExerciseEntity exercise = exerciseRepository.findByRepertoireNodeId(node.getId())
					.orElseGet(() -> createExerciseForNode(node, outgoing));
			userTurnExercises.add(exercise);
		}

		Instant now = Instant.now(clock);
		int createdIndex = 0;
		for (TrainingExerciseEntity exercise : userTurnExercises) {
			if (cardRepository.findByUserIdAndExerciseId(user.getId(), exercise.getId()).isPresent()) {
				continue;
			}
			int dayOffset = createdIndex / MAX_NEW_CARDS_PER_DAY;
			Instant staggeredDueAt = now.plus(dayOffset, ChronoUnit.DAYS);

			cardRepository.save(new LearningCardEntity(
					UUID.randomUUID(),
					user,
					exercise,
					FsrsState.LEARNING,
					0,
					null,
					null,
					staggeredDueAt,
					null,
					properties.fsrs().desiredRetention(),
					CardOriginType.REPERTOIRE,
					0
			));
			createdIndex++;
		}
	}

	private TrainingExerciseEntity createExerciseForNode(
			RepertoireNodeEntity node,
			List<RepertoireEdgeEntity> outgoing) {
		List<RepertoireEdgeEntity> validEdges = outgoing.stream()
				.filter(e -> !e.isArchived() && e.getMoveRole() != MoveRole.TRAP)
				.sorted(Comparator
						.comparing((RepertoireEdgeEntity e) -> e.getMoveRole() == MoveRole.MAINLINE ? 0 : 1)
						.thenComparing(RepertoireEdgeEntity::getMoveSan))
				.toList();

		String primarySan = validEdges.getFirst().getMoveSan();
		String explanation = "Jugada principal del repertorio: " + primarySan;

		TrainingExerciseEntity exercise = new TrainingExerciseEntity(
				UUID.randomUUID(),
				node,
				node.getPosition(),
				node.getCanonicalFen(),
				ExerciseSourceType.REPERTOIRE,
				ExerciseType.FIND_REPERTOIRE_MOVE,
				1,
				explanation,
				false
		);

		for (RepertoireEdgeEntity edge : validEdges) {
			AcceptanceType type = edge.getMoveRole() == MoveRole.MAINLINE
					? AcceptanceType.PRIMARY
					: AcceptanceType.ALTERNATIVE;
			exercise.addAcceptedMove(new ExerciseAcceptedMoveEntity(
					UUID.randomUUID(),
					exercise,
					edge.getMoveUci(),
					edge.getMoveSan(),
					type,
					edge.getExplanation()
			));
		}

		return exerciseRepository.save(exercise);
	}

	private List<RepertoireNodeEntity> orderNodesByBfsFromRoot(UUID repertoireId) {
		String startKey = chessService.canonicalPositionKey(chessService.initialFen());
		RepertoireNodeEntity root = nodeRepository.findByRepertoireIdAndPositionKey(repertoireId, startKey)
				.orElse(null);

		List<RepertoireNodeEntity> allNodes = nodeRepository.findAllByRepertoireId(repertoireId);
		if (root == null) {
			return allNodes;
		}

		Map<UUID, List<RepertoireEdgeEntity>> edgesByFrom = new HashMap<>();
		for (RepertoireNodeEntity node : allNodes) {
			List<RepertoireEdgeEntity> outgoing = edgeRepository.findAllByFromNodeIdAndArchivedFalse(node.getId()).stream()
					.sorted(Comparator
							.comparing((RepertoireEdgeEntity e) -> e.getMoveRole() == MoveRole.MAINLINE ? 0 : 1)
							.thenComparing(RepertoireEdgeEntity::getMoveSan))
					.toList();
			edgesByFrom.put(node.getId(), outgoing);
		}

		List<RepertoireNodeEntity> ordered = new ArrayList<>();
		Set<UUID> visited = new HashSet<>();
		Queue<RepertoireNodeEntity> queue = new ArrayDeque<>();

		queue.add(root);
		visited.add(root.getId());

		while (!queue.isEmpty()) {
			RepertoireNodeEntity current = queue.poll();
			ordered.add(current);
			for (RepertoireEdgeEntity edge : edgesByFrom.getOrDefault(current.getId(), List.of())) {
				RepertoireNodeEntity next = edge.getToNode();
				if (visited.add(next.getId())) {
					queue.add(next);
				}
			}
		}
		return ordered;
	}
}