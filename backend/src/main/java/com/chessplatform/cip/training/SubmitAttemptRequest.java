package com.chessplatform.cip.training;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record SubmitAttemptRequest(
		@NotBlank String moveUci,
		@Min(0) int durationMs,
		@Min(0) int hintsUsed,
		FsrsRating requestedRating
) {
}