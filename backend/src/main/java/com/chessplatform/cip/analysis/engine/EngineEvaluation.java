package com.chessplatform.cip.analysis.engine;

public record EngineEvaluation(
		String bestMoveUci,
		int scoreCpFromSideToMove
) {
}
