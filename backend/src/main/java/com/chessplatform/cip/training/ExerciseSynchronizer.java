package com.chessplatform.cip.training;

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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ExerciseSynchronizer {

	private final RepertoireNodeRepository nodeRepository;
	private final RepertoireEdgeRepository edgeRepository;
	private final TrainingExerciseRepository exerciseRepository;
	private final LearningCardRepository cardRepository;
	private final AppProperties properties;
	private final Clock clock;

	public ExerciseSynchronizer(
			RepertoireNodeRepository nodeRepository,
			RepertoireEdgeRepository edgeRepository,
			TrainingExerciseRepository exerciseRepository,
			LearningCardRepository cardRepository,
			AppProperties properties,
			Clock clock) {
		this.nodeRepository = nodeRepository;
		this.edgeRepository = edgeRepository;
		this.exerciseRepository = exerciseRepository;
		this.cardRepository = cardRepository;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional
	public void synchronizeRepertoire(RepertoireEntity repertoire, AppUserEntity user) {
		List<RepertoireNodeEntity> nodes = nodeRepository.findAllByRepertoireId(repertoire.getId());
		List<RepertoireEdgeEntity> allEdges = edgeRepository.findAllByFromNodeRepertoireId(repertoire.getId());

		Map<UUID, List<RepertoireEdgeEntity>> validEdgesByFrom = new HashMap<>();
		for (RepertoireEdgeEntity edge : allEdges) {
			if (!edge.isArchived() && edge.getMoveRole() != MoveRole.TRAP) {
				validEdgesByFrom
						.computeIfAbsent(edge.getFromNode().getId(), ignored -> new java.util.ArrayList<>())
						.add(edge);
			}
		}

		Instant now = Instant.now(clock);

		for (RepertoireNodeEntity node : nodes) {
			List<RepertoireEdgeEntity> validEdges = validEdgesByFrom.getOrDefault(node.getId(), List.of()).stream()
					.sorted(Comparator
							.comparing((RepertoireEdgeEntity e) -> e.getMoveRole() == MoveRole.MAINLINE ? 0 : 1)
							.thenComparingInt(RepertoireEdgeEntity::getPriority)
							.thenComparing(RepertoireEdgeEntity::getMoveSan))
					.toList();

			TrainingExerciseEntity existingExercise = exerciseRepository
					.findByRepertoireNodeId(node.getId())
					.orElse(null);

			if (!node.isUserTurn() || validEdges.isEmpty()) {
				if (existingExercise != null && !existingExercise.isArchived()) {
					existingExercise.setArchived(true);
					exerciseRepository.save(existingExercise);
				}
				continue;
			}

			TrainingExerciseEntity exercise = synchronizeNodeExercise(node, validEdges, existingExercise);

			if (user != null && cardRepository.findByUserIdAndExerciseId(user.getId(), exercise.getId()).isEmpty()) {
				cardRepository.save(new LearningCardEntity(
						UUID.randomUUID(),
						user,
						exercise,
						FsrsState.LEARNING,
						0,
						null,
						null,
						now,
						null,
						properties.fsrs().desiredRetention(),
						CardOriginType.REPERTOIRE,
						0
				));
			}
		}
	}

	private TrainingExerciseEntity synchronizeNodeExercise(
			RepertoireNodeEntity node,
			List<RepertoireEdgeEntity> validEdges,
			TrainingExerciseEntity existingExercise) {

		String primarySan = validEdges.stream()
				.filter(e -> e.getMoveRole() == MoveRole.MAINLINE)
				.findFirst()
				.orElse(validEdges.getFirst())
				.getMoveSan();
		String derivedExplanation = "Jugada principal del repertorio: " + primarySan;

		TrainingExerciseEntity exercise;
		if (existingExercise == null) {
			exercise = new TrainingExerciseEntity(
					UUID.randomUUID(),
					node,
					node.getPosition(),
					node.getCanonicalFen(),
					ExerciseSourceType.REPERTOIRE,
					ExerciseType.FIND_REPERTOIRE_MOVE,
					1,
					derivedExplanation,
					false
			);
		} else {
			exercise = existingExercise;
			exercise.setArchived(false);
			exercise.setExplanation(derivedExplanation);
		}

		Map<String, RepertoireEdgeEntity> desiredByUci = new HashMap<>();
		for (RepertoireEdgeEntity edge : validEdges) {
			desiredByUci.put(edge.getMoveUci(), edge);
		}

		Map<String, ExerciseAcceptedMoveEntity> existingByUci = new HashMap<>();
		for (ExerciseAcceptedMoveEntity move : exercise.getAcceptedMoveEntities()) {
			existingByUci.put(move.getMoveUci(), move);
		}

		Set<String> desiredUcis = desiredByUci.keySet();
		// Elimina solo PRIMARY/ALTERNATIVE que ya no existen en el grafo; conserva ENGINE_EQUAL
		exercise.getAcceptedMoveEntities().removeIf(m ->
				m.getAcceptanceType() != AcceptanceType.ENGINE_EQUAL && !desiredUcis.contains(m.getMoveUci())
		);

		Set<String> presentUcis = new HashSet<>();
		for (ExerciseAcceptedMoveEntity move : exercise.getAcceptedMoveEntities()) {
			presentUcis.add(move.getMoveUci());
			RepertoireEdgeEntity edge = desiredByUci.get(move.getMoveUci());
			if (edge != null && move.getAcceptanceType() != AcceptanceType.ENGINE_EQUAL) {
				move.setAcceptanceType(toAcceptanceType(edge.getMoveRole()));
				move.setExplanation(edge.getExplanation());
			}
		}

		for (RepertoireEdgeEntity edge : validEdges) {
			if (!presentUcis.contains(edge.getMoveUci())) {
				exercise.addAcceptedMove(new ExerciseAcceptedMoveEntity(
						UUID.randomUUID(),
						exercise,
						edge.getMoveUci(),
						edge.getMoveSan(),
						toAcceptanceType(edge.getMoveRole()),
						edge.getExplanation()
				));
			}
		}

		return exerciseRepository.save(exercise);
	}

	private AcceptanceType toAcceptanceType(MoveRole role) {
		return role == MoveRole.MAINLINE ? AcceptanceType.PRIMARY : AcceptanceType.ALTERNATIVE;
	}
}
