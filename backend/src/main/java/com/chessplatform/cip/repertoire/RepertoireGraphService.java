package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.shared.web.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
public class RepertoireGraphService {

	private final RepertoireRepository repertoireRepository;
	private final RepertoireNodeRepository nodeRepository;
	private final RepertoireEdgeRepository edgeRepository;
	private final TranspositionDetector transpositionDetector;

	public RepertoireGraphService(
			RepertoireRepository repertoireRepository,
			RepertoireNodeRepository nodeRepository,
			RepertoireEdgeRepository edgeRepository,
			TranspositionDetector transpositionDetector) {
		this.repertoireRepository = repertoireRepository;
		this.nodeRepository = nodeRepository;
		this.edgeRepository = edgeRepository;
		this.transpositionDetector = transpositionDetector;
	}

	@Transactional(readOnly = true)
	public RepertoireDtos.RepertoireGraphResponse getGraph(UUID repertoireId, Integer maxDepth) {
		RepertoireEntity repertoire = repertoireRepository.findById(repertoireId)
				.orElseThrow(() -> new ResourceNotFoundException("Repertorio no encontrado: " + repertoireId));

		List<RepertoireNodeEntity> allNodes = nodeRepository.findAllByRepertoireId(repertoireId);
		List<RepertoireEdgeEntity> allActiveEdges = edgeRepository.findAllByFromNodeRepertoireId(repertoireId).stream()
				.filter(e -> !e.isArchived())
				.sorted(Comparator.comparingInt(RepertoireEdgeEntity::getPriority)
						.thenComparing(RepertoireEdgeEntity::getMoveSan))
				.toList();

		RepertoireNodeEntity rootNode = allNodes.stream()
				.filter(RepertoireNodeEntity::isRoot)
				.findFirst()
				.orElse(allNodes.isEmpty() ? null : allNodes.getFirst());

		Map<UUID, Integer> depthByNodeId = computeBfsDepths(rootNode, allActiveEdges);

		List<RepertoireNodeEntity> visibleNodes = allNodes.stream()
				.filter(n -> depthByNodeId.containsKey(n.getId()))
				.filter(n -> maxDepth == null || depthByNodeId.get(n.getId()) <= maxDepth)
				.sorted(Comparator.comparingInt((RepertoireNodeEntity n) -> depthByNodeId.get(n.getId()))
						.thenComparing(RepertoireNodeEntity::getPositionKey))
				.toList();

		Set<UUID> visibleNodeIds = new HashSet<>();
		for (RepertoireNodeEntity node : visibleNodes) {
			visibleNodeIds.add(node.getId());
		}

		List<RepertoireEdgeEntity> visibleEdges = allActiveEdges.stream()
				.filter(e -> visibleNodeIds.contains(e.getFromNode().getId())
						&& visibleNodeIds.contains(e.getToNode().getId()))
				.toList();

		Map<UUID, List<RepertoireDtos.TranspositionPathDto>> transpositionsMap =
				transpositionDetector.detect(
						rootNode != null ? rootNode.getId() : null,
						visibleNodes,
						visibleEdges
				);

		List<RepertoireDtos.GraphNodeDto> nodeDtos = visibleNodes.stream()
				.map(n -> {
					List<RepertoireDtos.TranspositionPathDto> paths =
							transpositionsMap.getOrDefault(n.getId(), List.of());
					return new RepertoireDtos.GraphNodeDto(
							n.getId(),
							n.getPosition().getId(),
							n.getPositionKey(),
							n.getCanonicalFen(),
							n.isUserTurn(),
							n.isRoot(),
							depthByNodeId.get(n.getId()),
							n.getTitle(),
							n.getExplanation(),
							n.getLearningObjective(),
							!paths.isEmpty(),
							paths
					);
				})
				.toList();

		List<RepertoireDtos.GraphEdgeDto> edgeDtos = visibleEdges.stream()
				.map(e -> new RepertoireDtos.GraphEdgeDto(
						e.getId(),
						e.getFromNode().getId(),
						e.getToNode().getId(),
						e.getMoveUci(),
						e.getMoveSan(),
						e.getMoveRole(),
						e.getPriority(),
						e.getNags(),
						e.getExplanation()
				))
				.toList();

		Map<UUID, RepertoireNodeEntity> nodesById = new HashMap<>();
		for (RepertoireNodeEntity node : visibleNodes) {
			nodesById.put(node.getId(), node);
		}

		List<RepertoireDtos.TranspositionDto> transpositionDtos = new ArrayList<>();
		for (Map.Entry<UUID, List<RepertoireDtos.TranspositionPathDto>> entry : transpositionsMap.entrySet()) {
			RepertoireNodeEntity target = nodesById.get(entry.getKey());
			if (target != null) {
				transpositionDtos.add(new RepertoireDtos.TranspositionDto(
						target.getId(),
						target.getPositionKey(),
						target.getCanonicalFen(),
						entry.getValue()
				));
			}
		}

		return new RepertoireDtos.RepertoireGraphResponse(
				repertoire.getId(),
				repertoire.getName(),
				repertoire.getPlayerSide(),
				repertoire.getContentVersion(),
				rootNode != null ? rootNode.getId() : null,
				nodeDtos,
				edgeDtos,
				transpositionDtos
		);
	}

	private Map<UUID, Integer> computeBfsDepths(
			RepertoireNodeEntity rootNode,
			List<RepertoireEdgeEntity> activeEdges) {
		Map<UUID, Integer> depths = new HashMap<>();
		if (rootNode == null) {
			return depths;
		}

		Map<UUID, List<UUID>> adj = new HashMap<>();
		for (RepertoireEdgeEntity edge : activeEdges) {
			adj.computeIfAbsent(edge.getFromNode().getId(), ignored -> new ArrayList<>())
					.add(edge.getToNode().getId());
		}

		Queue<UUID> queue = new ArrayDeque<>();
		depths.put(rootNode.getId(), 0);
		queue.add(rootNode.getId());

		while (!queue.isEmpty()) {
			UUID cur = queue.poll();
			int nextDepth = depths.get(cur) + 1;
			for (UUID next : adj.getOrDefault(cur, List.of())) {
				if (!depths.containsKey(next)) {
					depths.put(next, nextDepth);
					queue.add(next);
				}
			}
		}
		return depths;
	}
}