package com.chessplatform.cip.repertoire;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class RepertoireDtos {

	private RepertoireDtos() {
	}

	public record CreateRepertoireRequest(
			@NotBlank String name,
			@NotNull PlayerSide playerSide,
			String description
	) {
	}

	public record ImportPgnRequest(
			@NotBlank String pgn,
			ImportMode mode,
			Boolean overwriteText,
			String filename
	) {
	}

	public record RepertoireSummary(
			UUID id,
			String name,
			String description,
			PlayerSide playerSide,
			int contentVersion,
			boolean editable,
			long nodeCount,
			long edgeCount,
			Instant createdAt
	) {
	}

	public record ImportReportResponse(
			UUID importId,
			UUID repertoireId,
			ImportMode mode,
			ImportStatus status,
			int contentVersion,
			int nodesCreated,
			int edgesCreated,
			int edgesArchived,
			List<String> warnings
	) {
	}

	public record TranspositionPathDto(
			List<String> movesSan,
			String formattedLine
	) {
	}

	public record TranspositionDto(
			UUID nodeId,
			String positionKey,
			String canonicalFen,
			List<TranspositionPathDto> arrivals
	) {
	}

	public record GraphNodeDto(
			UUID id,
			UUID positionId,
			String positionKey,
			String canonicalFen,
			boolean userTurn,
			boolean root,
			int depth,
			String title,
			String explanation,
			String learningObjective,
			boolean transposition,
			List<TranspositionPathDto> transpositionPaths
	) {
	}

	public record GraphEdgeDto(
			UUID id,
			UUID fromNodeId,
			UUID toNodeId,
			String moveUci,
			String moveSan,
			MoveRole moveRole,
			int priority,
			List<String> nags,
			String explanation
	) {
	}

	public record RepertoireGraphResponse(
			UUID repertoireId,
			String name,
			PlayerSide playerSide,
			int contentVersion,
			UUID rootNodeId,
			List<GraphNodeDto> nodes,
			List<GraphEdgeDto> edges,
			List<TranspositionDto> transpositions
	) {
	}

	public record CreateEdgeRequest(
			@NotNull UUID fromNodeId,
			UUID toNodeId,
			@NotBlank String moveUci,
			MoveRole moveRole,
			String explanation
	) {
	}

	public record UpdateEdgeRequest(
			MoveRole moveRole,
			Integer priority,
			String explanation
	) {
	}
}