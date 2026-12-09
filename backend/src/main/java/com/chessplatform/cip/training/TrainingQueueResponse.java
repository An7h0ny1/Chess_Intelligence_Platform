package com.chessplatform.cip.training;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TrainingQueueResponse(
		int totalDue,
		List<QueueCardDto> cards
) {
	public record QueueCardDto(
			UUID learningCardId,
			UUID exerciseId,
			UUID repertoireNodeId,
			String repertoireName,
			String playerSide,
			boolean repertoireEditable,
			String fen,
			List<String> acceptedMoveUcis,
			String fsrsState,
			String originType,
			int priorityBoost,
			Instant dueAt
	) {
	}
}