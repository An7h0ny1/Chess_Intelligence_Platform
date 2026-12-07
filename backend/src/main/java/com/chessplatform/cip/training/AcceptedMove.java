package com.chessplatform.cip.training;

public record AcceptedMove(
		String moveUci,
		String moveSan,
		String moveRole,
		String explanation
) {
}