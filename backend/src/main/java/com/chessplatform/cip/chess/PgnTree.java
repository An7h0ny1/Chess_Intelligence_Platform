package com.chessplatform.cip.chess;

import java.util.List;
import java.util.Map;

public record PgnTree(
		Map<String, String> headers,
		List<PgnMoveNode> rootMoves
) {
}