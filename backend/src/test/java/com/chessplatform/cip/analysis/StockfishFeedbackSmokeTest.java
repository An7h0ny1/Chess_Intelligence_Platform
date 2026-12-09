package com.chessplatform.cip.analysis;

import com.chessplatform.cip.analysis.engine.EngineEvaluation;
import com.chessplatform.cip.analysis.engine.UciEngineService;
import com.chessplatform.cip.chess.AppliedMoveResult;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.shared.config.AppProperties;
import com.chessplatform.cip.training.FeedbackKind;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StockfishFeedbackSmokeTest {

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
	void shouldDistinguishOffBookPlayableVsTacticalErrorWithRealStockfish19() {
		String stockfishPath = resolveStockfishPath();
		Assumptions.assumeTrue(stockfishPath != null, "Binario Stockfish no encontrado; se omite smoke test.");

		UciEngineService engine = new UciEngineService(new AppProperties(
				new AppProperties.StockfishProperties(stockfishPath, 1, 32, 60_000),
				new AppProperties.FsrsProperties(0.90, 365, false)
		));
		ChessService chessService = new ChessService();

		// Posición tras 1. d4 d5 2. Bf4 Nf6 (Blancas juegan, repertorio espera 3. e3)
		String fen = chessService.initialFen();
		fen = chessService.applySanMove(fen, "d4").fenAfter();
		fen = chessService.applySanMove(fen, "d5").fenAfter();
		fen = chessService.applySanMove(fen, "Bf4").fenAfter();
		fen = chessService.applySanMove(fen, "Nf6").fenAfter();

		EngineEvaluation baseEval = engine.evaluatePosition(fen, 300);

		// 3. Nf3 -> pérdida < 30 cp => OFF_BOOK_PLAYABLE
		AppliedMoveResult nf3 = chessService.applySanMove(fen, "Nf3");
		EngineEvaluation afterNf3 = engine.evaluatePosition(nf3.fenAfter(), 300);
		int lossNf3 = Math.max(0, baseEval.scoreCpFromSideToMove() - (-afterNf3.scoreCpFromSideToMove()));
		FeedbackKind kindNf3 = lossNf3 < 30 ? FeedbackKind.OFF_BOOK_PLAYABLE : FeedbackKind.TACTICAL_ERROR;
		System.out.println("[Stockfish Real Feedback] 3. Nf3 cpLoss=" + lossNf3 + " -> " + kindNf3);
		assertEquals(FeedbackKind.OFF_BOOK_PLAYABLE, kindNf3);

		// 3. g4?? -> pérdida >= 30 cp => TACTICAL_ERROR
		AppliedMoveResult g4 = chessService.applySanMove(fen, "g4");
		EngineEvaluation afterG4 = engine.evaluatePosition(g4.fenAfter(), 300);
		int lossG4 = Math.max(0, baseEval.scoreCpFromSideToMove() - (-afterG4.scoreCpFromSideToMove()));
		FeedbackKind kindG4 = lossG4 < 30 ? FeedbackKind.OFF_BOOK_PLAYABLE : FeedbackKind.TACTICAL_ERROR;
		System.out.println("[Stockfish Real Feedback] 3. g4?? cpLoss=" + lossG4 + " -> " + kindG4);
		assertEquals(FeedbackKind.TACTICAL_ERROR, kindG4);
	}
}