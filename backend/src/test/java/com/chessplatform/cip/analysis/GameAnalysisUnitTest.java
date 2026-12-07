package com.chessplatform.cip.analysis;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GameAnalysisUnitTest {

	@Test
	void shouldClassifySeverityAtExactBoundaries() {
		assertEquals(DeviationSeverity.BOOK_ALTERNATIVE, GameAnalysisService.classifySeverity(0));
		assertEquals(DeviationSeverity.BOOK_ALTERNATIVE, GameAnalysisService.classifySeverity(29));
		assertEquals(DeviationSeverity.INACCURACY, GameAnalysisService.classifySeverity(30));
		assertEquals(DeviationSeverity.INACCURACY, GameAnalysisService.classifySeverity(99));
		assertEquals(DeviationSeverity.MISTAKE, GameAnalysisService.classifySeverity(100));
		assertEquals(DeviationSeverity.MISTAKE, GameAnalysisService.classifySeverity(249));
		assertEquals(DeviationSeverity.BLUNDER, GameAnalysisService.classifySeverity(250));
		assertEquals(DeviationSeverity.BLUNDER, GameAnalysisService.classifySeverity(9999));
	}
}