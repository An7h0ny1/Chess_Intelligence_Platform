package com.chessplatform.cip.analysis.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UciEngineServiceTest {

	@Test
	void shouldParseStockfishCpAndMateScores() {
		assertEquals(32, UciEngineService.parseScoreCp("info depth 12 score cp 32 nodes 100 pv e2e4"));
		assertEquals(-145, UciEngineService.parseScoreCp("info depth 10 score cp -145 nodes 100 pv d7d5"));
		assertEquals(9998, UciEngineService.parseScoreCp("info depth 8 score mate 2 nodes 50 pv d1h5"));
		assertEquals(-9997, UciEngineService.parseScoreCp("info depth 8 score mate -3 nodes 50 pv e1d2"));
	}
}
