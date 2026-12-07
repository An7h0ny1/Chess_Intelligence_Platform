package com.chessplatform.cip.chess;

public record ParsedPgnMove(
		int plyNumber,
		ChessSide sideToMove,
		String moveUci,
		String moveSan,
		String fenBefore,
		String positionKeyBefore,
		String fenAfter,
		String positionKeyAfter,
		boolean checkmate,
		boolean stalemate
) {
}