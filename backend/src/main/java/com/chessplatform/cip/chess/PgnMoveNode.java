package com.chessplatform.cip.chess;

import java.util.List;

public record PgnMoveNode(
		String san,
		int plyNumber,
		String variationPath,
		String commentBefore,
		String commentAfter,
		List<String> nags,
		List<PgnMoveNode> children
) {
}