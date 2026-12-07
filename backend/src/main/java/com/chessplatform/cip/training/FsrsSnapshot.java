package com.chessplatform.cip.training;

import java.time.Instant;

public record FsrsSnapshot(
		String state,
		Integer step,
		Double stability,
		Double difficulty,
		Instant dueAt,
		Instant lastReviewAt,
		double retrievability,
		String algorithmVersion
) {
}