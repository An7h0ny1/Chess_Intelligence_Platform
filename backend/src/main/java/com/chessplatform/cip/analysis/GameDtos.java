package com.chessplatform.cip.analysis;

import com.chessplatform.cip.training.AcceptedMove;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class GameDtos {

	private GameDtos() {
	}

	public record DeviationDto(
			UUID id,
			int plyNumber,
			UUID repertoireNodeId,
			String fenBefore,
			List<AcceptedMove> expectedMoves,
			String playedMoveUci,
			String playedMoveSan,
			String engineBestUci,
			int evalBeforeCp,
			int evalAfterCp,
			int centipawnLoss,
			DeviationSeverity severity,
			UUID remediationCardId
	) {
		public static DeviationDto from(GameDeviationEntity e) {
			return new DeviationDto(
					e.getId(),
					e.getPlyNumber(),
					e.getRepertoireNode().getId(),
					e.getFenBefore(),
					e.getExpectedMoves(),
					e.getPlayedMoveUci(),
					e.getPlayedMoveSan(),
					e.getEngineBestUci(),
					e.getEvalBeforeCp(),
					e.getEvalAfterCp(),
					e.getCentipawnLoss(),
					e.getSeverity(),
					e.getRemediationCard() != null ? e.getRemediationCard().getId() : null
			);
		}
	}

	public record GameDetailResponse(
			UUID id,
			boolean duplicate,
			String whitePlayer,
			String blackPlayer,
			String result,
			String userSide,
			String pgnText,
			Instant createdAt,
			DeviationDto deviation
	) {
	}

	public record GameSummaryDto(
			UUID id,
			String whitePlayer,
			String blackPlayer,
			String result,
			String userSide,
			Instant createdAt,
			DeviationSeverity severity,
			Integer centipawnLoss,
			String playedMoveSan,
			Integer plyNumber,
			boolean hasRemediation
	) {
	}

	public record SampleGameDto(
			String id,
			String title,
			String description,
			String userSide,
			String pgn
	) {
	}
}