package com.chessplatform.cip.chess;

import java.util.List;

public record ParsedPgnGame(
		String whitePlayer,
		String blackPlayer,
		String result,
		String startFen,
		List<ParsedPgnMove> moves
) {
}