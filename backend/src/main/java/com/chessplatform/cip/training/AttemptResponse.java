package com.chessplatform.cip.training;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AttemptResponse(
		UUID learningCardId,
		UUID exerciseId,
		boolean wasAccepted,
		FsrsRating appliedRating,
		String submittedMoveUci,
		String submittedMoveSan,
		List<AcceptedMove> acceptedMoves,
		String explanation,
		FsrsState newState,
		Instant nextDueAt,
		double retrievability
) {
}