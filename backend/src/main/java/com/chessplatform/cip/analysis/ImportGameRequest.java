package com.chessplatform.cip.analysis;

import com.chessplatform.cip.repertoire.PlayerSide;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ImportGameRequest(
		@NotBlank String pgn,
		@NotNull PlayerSide userSide
) {
}