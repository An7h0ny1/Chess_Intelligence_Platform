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
}