package com.chessplatform.cip.repertoire;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class TranspositionDetector {

	private static final int MAX_PATHS_PER_NODE = 20;

	public Map<UUID, List<RepertoireDtos.TranspositionPathDto>> detect(
			UUID rootNodeId,
			List<RepertoireNodeEntity> activeNodes,
			List<RepertoireEdgeEntity> activeEdges) {

		if (rootNodeId == null || activeNodes.isEmpty() || activeEdges.isEmpty()) {
			return Map.of();
		}

		Map<UUID, Set<UUID>> distinctParentsByTarget = new HashMap<>();
		Map<UUID, List<RepertoireEdgeEntity>> outgoingByNode = new HashMap<>();

		for (RepertoireEdgeEntity edge : activeEdges) {
			UUID fromId = edge.getFromNode().getId();
			UUID toId = edge.getToNode().getId();
			distinctParentsByTarget.computeIfAbsent(toId, ignored -> new HashSet<>()).add(fromId);
			outgoingByNode.computeIfAbsent(fromId, ignored -> new ArrayList<>()).add(edge);
		}

		for (List<RepertoireEdgeEntity> list : outgoingByNode.values()) {
			list.sort(Comparator.comparingInt(RepertoireEdgeEntity::getPriority)
					.thenComparing(RepertoireEdgeEntity::getMoveSan));
		}

		Set<UUID> transpositionTargets = new HashSet<>();
		for (Map.Entry<UUID, Set<UUID>> entry : distinctParentsByTarget.entrySet()) {
			if (entry.getValue().size() >= 2) {
				transpositionTargets.add(entry.getKey());
			}
		}

		if (transpositionTargets.isEmpty()) {
			return Map.of();
		}

		Map<UUID, List<RepertoireDtos.TranspositionPathDto>> pathsByTarget = new LinkedHashMap<>();
		for (UUID targetId : transpositionTargets) {
			pathsByTarget.put(targetId, new ArrayList<>());
		}

		Set<UUID> visitedInBranch = new HashSet<>();
		visitedInBranch.add(rootNodeId);
		List<String> currentMoves = new ArrayList<>();

		collectPaths(
				rootNodeId,
				outgoingByNode,
				transpositionTargets,
				visitedInBranch,
				currentMoves,
				pathsByTarget
		);

		return pathsByTarget;
	}

	private void collectPaths(
			UUID currentNodeId,
			Map<UUID, List<RepertoireEdgeEntity>> outgoingByNode,
			Set<UUID> transpositionTargets,
			Set<UUID> visitedInBranch,
			List<String> currentMoves,
			Map<UUID, List<RepertoireDtos.TranspositionPathDto>> pathsByTarget) {

		if (!currentMoves.isEmpty() && transpositionTargets.contains(currentNodeId)) {
			List<RepertoireDtos.TranspositionPathDto> list = pathsByTarget.get(currentNodeId);
			if (list.size() < MAX_PATHS_PER_NODE) {
				List<String> snapshot = List.copyOf(currentMoves);
				list.add(new RepertoireDtos.TranspositionPathDto(snapshot, formatSanPath(snapshot)));
			}
		}

		for (RepertoireEdgeEntity edge : outgoingByNode.getOrDefault(currentNodeId, List.of())) {
			UUID nextId = edge.getToNode().getId();
			if (!visitedInBranch.add(nextId)) {
				continue;
			}
			currentMoves.add(edge.getMoveSan());
			collectPaths(nextId, outgoingByNode, transpositionTargets, visitedInBranch, currentMoves, pathsByTarget);
			currentMoves.removeLast();
			visitedInBranch.remove(nextId);
		}
	}

	static String formatSanPath(List<String> movesSan) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < movesSan.size(); i++) {
			if (i > 0) {
				sb.append(' ');
			}
			if (i % 2 == 0) {
				sb.append((i / 2) + 1).append(". ");
			}
			sb.append(movesSan.get(i));
		}
		return sb.toString();
	}
}