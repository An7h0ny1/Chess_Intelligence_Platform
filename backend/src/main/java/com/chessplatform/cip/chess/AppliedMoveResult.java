package com.chessplatform.cip.chess;

public record AppliedMoveResult(
		String moveUci,
		String moveSan,
		String fenBefore,
		String fenAfter,
		String positionKeyAfter,
		boolean checkmate,
		boolean stalemate
) {
}