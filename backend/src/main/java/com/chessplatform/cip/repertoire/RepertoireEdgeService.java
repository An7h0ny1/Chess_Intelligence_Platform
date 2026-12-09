package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.chess.AppliedMoveResult;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.CurrentUserProvider;
import com.chessplatform.cip.shared.web.ResourceNotFoundException;
import com.chessplatform.cip.training.ExerciseSynchronizer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

@Service
public class RepertoireEdgeService {

	private final RepertoireRepository repertoireRepository;
	private final PositionRepository positionRepository;
	private final RepertoireNodeRepository nodeRepository;
	private final RepertoireEdgeRepository edgeRepository;
	private final CurrentUserProvider currentUserProvider;
	private final ChessService chessService;
	private final ExerciseSynchronizer exerciseSynchronizer;
	private final Clock clock;

	public RepertoireEdgeService(
			RepertoireRepository repertoireRepository,
			PositionRepository positionRepository,
			RepertoireNodeRepository nodeRepository,
			RepertoireEdgeRepository edgeRepository,
			CurrentUserProvider currentUserProvider,
			ChessService chessService,
			ExerciseSynchronizer exerciseSynchronizer,
			Clock clock) {
		this.repertoireRepository = repertoireRepository;
		this.positionRepository = positionRepository;
		this.nodeRepository = nodeRepository;
		this.edgeRepository = edgeRepository;
		this.currentUserProvider = currentUserProvider;
		this.chessService = chessService;
		this.exerciseSynchronizer = exerciseSynchronizer;
		this.clock = clock;
	}

	@Transactional
	public RepertoireDtos.GraphEdgeDto addEdge(UUID repertoireId, RepertoireDtos.CreateEdgeRequest request) {
		AppUserEntity currentUser = currentUserProvider.getCurrentUser();
		RepertoireEntity repertoire = repertoireRepository.findById(repertoireId)
				.orElseThrow(() -> new ResourceNotFoundException("Repertorio no encontrado: " + repertoireId));

		assertEditable(repertoire, currentUser);

		RepertoireNodeEntity fromNode = nodeRepository.findById(request.fromNodeId())
				.filter(n -> n.getRepertoire().getId().equals(repertoireId))
				.orElseThrow(() -> new ResourceNotFoundException("Nodo origen no encontrado en este repertorio."));

		// Valida legalidad estricta vía ChessService.applyUciMove (board.legalMoves())
		AppliedMoveResult applied = chessService.applyUciMove(fromNode.getCanonicalFen(), request.moveUci());

		RepertoireNodeEntity toNode;
		if (request.toNodeId() != null) {
			toNode = nodeRepository.findById(request.toNodeId())
					.filter(n -> n.getRepertoire().getId().equals(repertoireId))
					.orElseThrow(() -> new ResourceNotFoundException("Nodo destino no encontrado en este repertorio."));
			if (!toNode.getPositionKey().equals(applied.positionKeyAfter())) {
				throw new RepertoireImportException(
						"EDGE_POSITION_MISMATCH",
						"El nodo destino especificado no coincide con la posición resultante de la jugada "
								+ applied.moveSan() + ".",
						List.of("Esperado: " + applied.positionKeyAfter() + ", recibido: " + toNode.getPositionKey())
				);
			}
		} else {
			toNode = findOrCreateNode(repertoire, applied.positionKeyAfter(), applied.fenAfter());
		}

		if (createsCycle(repertoireId, fromNode.getId(), toNode.getId())) {
			throw new RepertoireImportException(
					"REPETITION_CYCLE",
					"La jugada " + applied.moveSan() + " forma un ciclo con una posición previa.",
					List.of("Ciclo detectado hacia el nodo " + toNode.getId())
			);
		}

		List<RepertoireEdgeEntity> existingOutgoing = edgeRepository.findAllByFromNodeIdAndArchivedFalse(fromNode.getId());
		MoveRole role = request.moveRole() != null
				? request.moveRole()
				: (existingOutgoing.isEmpty() ? MoveRole.MAINLINE : MoveRole.ALTERNATIVE);

		RepertoireEdgeEntity edge = edgeRepository.findByFromNodeIdAndMoveUci(fromNode.getId(), applied.moveUci())
				.orElse(null);

		if (edge != null && !edge.isArchived()) {
			throw new RepertoireImportException(
					"DUPLICATE_EDGE",
					"La jugada " + applied.moveSan() + " ya existe en este nodo.",
					List.of("Arista duplicada: " + applied.moveUci())
			);
		}

		if (edge == null) {
			edge = new RepertoireEdgeEntity(
					UUID.randomUUID(),
					fromNode,
					toNode,
					applied.moveUci(),
					applied.moveSan(),
					role,
					existingOutgoing.size(),
					List.of(),
					false,
					request.explanation()
			);
		} else {
			edge.updateMetadata(role, existingOutgoing.size(), edge.getNags(), request.explanation());
		}

		edge = edgeRepository.save(edge);
		repertoire.incrementContentVersion();
		repertoireRepository.save(repertoire);
		exerciseSynchronizer.synchronizeRepertoire(repertoire, currentUser);

		return toDto(edge);
	}

	@Transactional
	public RepertoireDtos.GraphEdgeDto updateEdge(UUID edgeId, RepertoireDtos.UpdateEdgeRequest request) {
		AppUserEntity currentUser = currentUserProvider.getCurrentUser();
		RepertoireEdgeEntity edge = edgeRepository.findById(edgeId)
				.orElseThrow(() -> new ResourceNotFoundException("Arista no encontrada: " + edgeId));

		RepertoireEntity repertoire = edge.getFromNode().getRepertoire();
		assertEditable(repertoire, currentUser);

		MoveRole newRole = request.moveRole() != null ? request.moveRole() : edge.getMoveRole();
		int newPriority = request.priority() != null ? request.priority() : edge.getPriority();
		String newExplanation = request.explanation() != null ? request.explanation() : edge.getExplanation();

		edge.updateMetadata(newRole, newPriority, edge.getNags(), newExplanation);
		edge = edgeRepository.save(edge);

		repertoire.incrementContentVersion();
		repertoireRepository.save(repertoire);
		exerciseSynchronizer.synchronizeRepertoire(repertoire, currentUser);

		return toDto(edge);
	}

	@Transactional
	public void archiveEdge(UUID edgeId) {
		AppUserEntity currentUser = currentUserProvider.getCurrentUser();
		RepertoireEdgeEntity edge = edgeRepository.findById(edgeId)
				.orElseThrow(() -> new ResourceNotFoundException("Arista no encontrada: " + edgeId));

		RepertoireEntity repertoire = edge.getFromNode().getRepertoire();
		assertEditable(repertoire, currentUser);

		if (!edge.isArchived()) {
			edge.setArchived(true);
			edgeRepository.save(edge);
			repertoire.incrementContentVersion();
			repertoireRepository.save(repertoire);
			exerciseSynchronizer.synchronizeRepertoire(repertoire, currentUser);
		}
	}

	private void assertEditable(RepertoireEntity repertoire, AppUserEntity user) {
		if (repertoire.getOwnerUser() == null || !repertoire.getOwnerUser().getId().equals(user.getId())) {
			throw new RepertoireImportException(
					"REPERTOIRE_NOT_EDITABLE",
					"Este repertorio oficial o de otro usuario no es editable.",
					List.of("Repertorio '" + repertoire.getName() + "' de solo lectura.")
			);
		}
	}

	private RepertoireNodeEntity findOrCreateNode(
			RepertoireEntity repertoire,
			String positionKey,
			String canonicalFen) {
		return nodeRepository.findByRepertoireIdAndPositionKey(repertoire.getId(), positionKey)
				.orElseGet(() -> {
					Instant now = Instant.now(clock);
					PositionEntity position = positionRepository.findByPositionKey(positionKey)
							.orElseGet(() -> positionRepository.save(
									new PositionEntity(UUID.randomUUID(), positionKey, canonicalFen, now)
							));
					boolean isUserTurn = chessService.sideToMove(canonicalFen).name()
							.equals(repertoire.getPlayerSide().name());
					return nodeRepository.save(new RepertoireNodeEntity(
							UUID.randomUUID(),
							repertoire,
							position,
							positionKey,
							canonicalFen,
							isUserTurn,
							null,
							null,
							null,
							false
					));
				});
	}

	private boolean createsCycle(UUID repertoireId, UUID fromNodeId, UUID toNodeId) {
		if (fromNodeId.equals(toNodeId)) {
			return true;
		}
		Map<UUID, List<UUID>> adj = new HashMap<>();
		for (RepertoireEdgeEntity e : edgeRepository.findAllByFromNodeRepertoireId(repertoireId)) {
			if (!e.isArchived()) {
				adj.computeIfAbsent(e.getFromNode().getId(), ignored -> new java.util.ArrayList<>())
						.add(e.getToNode().getId());
			}
		}
		Queue<UUID> queue = new ArrayDeque<>();
		Set<UUID> visited = new HashSet<>();
		queue.add(toNodeId);
		visited.add(toNodeId);

		while (!queue.isEmpty()) {
			UUID cur = queue.poll();
			if (cur.equals(fromNodeId)) {
				return true;
			}
			for (UUID next : adj.getOrDefault(cur, List.of())) {
				if (visited.add(next)) {
					queue.add(next);
				}
			}
		}
		return false;
	}

	private RepertoireDtos.GraphEdgeDto toDto(RepertoireEdgeEntity e) {
		return new RepertoireDtos.GraphEdgeDto(
				e.getId(),
				e.getFromNode().getId(),
				e.getToNode().getId(),
				e.getMoveUci(),
				e.getMoveSan(),
				e.getMoveRole(),
				e.getPriority(),
				e.getNags(),
				e.getExplanation()
		);
	}
}