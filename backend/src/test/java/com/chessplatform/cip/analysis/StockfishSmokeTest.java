package com.chessplatform.cip.analysis;

import com.chessplatform.cip.analysis.engine.EngineEvaluation;
import com.chessplatform.cip.analysis.engine.UciEngineService;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.chess.ParsedPgnGame;
import com.chessplatform.cip.chess.ParsedPgnMove;
import com.chessplatform.cip.shared.config.AppProperties;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StockfishSmokeTest {

	private static String resolveStockfishPath() {
		String envPath = System.getenv("STOCKFISH_PATH");
		if (envPath != null && !envPath.isBlank() && Files.isRegularFile(Path.of(envPath))) {
			return envPath;
		}
		Path winLocal = Path.of("C:\\Users\\ANTHONY\\Desktop\\chess\\stockfish\\stockfish-windows-x86-64-universal.exe");
		if (Files.isRegularFile(winLocal)) {
			return winLocal.toString();
		}
		Path linuxLocal = Path.of("/usr/local/bin/stockfish");
		if (Files.isRegularFile(linuxLocal)) {
			return linuxLocal.toString();
		}
		return null;
	}

	@Test
	void shouldValidateBothDemoPgnsAgainstRealStockfish19() throws Exception {
		String stockfishPath = resolveStockfishPath();
		Assumptions.assumeTrue(stockfishPath != null, "Binario Stockfish no encontrado; se omite test de humo.");

		UciEngineService engine = new UciEngineService(new AppProperties(
				new AppProperties.StockfishProperties(stockfishPath, 1, 32, 60_000),
				new AppProperties.FsrsProperties(0.90, 365, false)
		));
		ChessService chessService = new ChessService();

		// Demo 1: 3. g4?? (ply 5) debe ser MISTAKE o BLUNDER
		String mistakePgn = new ClassPathResource("demo-games/londres-mistake.pgn")
				.getContentAsString(StandardCharsets.UTF_8);
		ParsedPgnGame mistakeGame = chessService.parseSinglePgn(mistakePgn);
		ParsedPgnMove g4Move = mistakeGame.moves().get(4); // ply 5
		EngineEvaluation beforeG4 = engine.evaluatePosition(g4Move.fenBefore(), 400);
		EngineEvaluation afterG4 = engine.evaluatePosition(g4Move.fenAfter(), 400);
		int lossG4 = Math.max(0, beforeG4.scoreCpFromSideToMove() - (-afterG4.scoreCpFromSideToMove()));
		DeviationSeverity severityG4 = GameAnalysisService.classifySeverity(lossG4);
		System.out.println("[Stockfish Real] 3. g4?? cpLoss=" + lossG4 + ", severity=" + severityG4);
		assertTrue(severityG4 == DeviationSeverity.MISTAKE || severityG4 == DeviationSeverity.BLUNDER,
				"Esperado MISTAKE o BLUNDER pero fue " + severityG4 + " (cpLoss=" + lossG4 + ")");

		// Demo 2: 3. Nf3 (ply 5) debe ser BOOK_ALTERNATIVE (< 30 cp)
		String altPgn = new ClassPathResource("demo-games/londres-book-alternative.pgn")
				.getContentAsString(StandardCharsets.UTF_8);
		ParsedPgnGame altGame = chessService.parseSinglePgn(altPgn);
		ParsedPgnMove nf3Move = altGame.moves().get(4); // ply 5
		EngineEvaluation beforeNf3 = engine.evaluatePosition(nf3Move.fenBefore(), 400);
		EngineEvaluation afterNf3 = engine.evaluatePosition(nf3Move.fenAfter(), 400);
		int lossNf3 = Math.max(0, beforeNf3.scoreCpFromSideToMove() - (-afterNf3.scoreCpFromSideToMove()));
		DeviationSeverity severityNf3 = GameAnalysisService.classifySeverity(lossNf3);
		System.out.println("[Stockfish Real] 3. Nf3 cpLoss=" + lossNf3 + ", severity=" + severityNf3);
		assertEquals(DeviationSeverity.BOOK_ALTERNATIVE, severityNf3,
				"Esperado BOOK_ALTERNATIVE pero fue " + severityNf3 + " (cpLoss=" + lossNf3 + ")");
	}
}