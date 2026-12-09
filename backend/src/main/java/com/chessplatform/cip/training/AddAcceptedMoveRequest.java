package com.chessplatform.cip.training;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AddAcceptedMoveRequest(
		@NotBlank String moveUci,
		@NotNull AcceptanceType acceptanceType,
		String explanation
) {
}