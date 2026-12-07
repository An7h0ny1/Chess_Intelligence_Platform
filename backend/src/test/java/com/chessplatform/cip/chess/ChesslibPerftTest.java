package com.chessplatform.cip.chess;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.move.Move;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChesslibPerftTest {

	private long perft(Board board, int depth) {
		if (depth == 0) {
			return 1;
		}
		long nodes = 0;
		for (Move move : board.legalMoves()) {
			board.doMove(move);
			nodes += perft(board, depth - 1);
			board.undoMove();
		}
		return nodes;
	}

	@Test
	void shouldMatchAllSixClassicPerftPositions() {
		Board board = new Board();
		assertEquals(20, perft(board, 1));
		assertEquals(400, perft(board, 2));
		assertEquals(8902, perft(board, 3));
		assertEquals(197281, perft(board, 4));

		board.loadFromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq -");
		assertEquals(48, perft(board, 1));
		assertEquals(2039, perft(board, 2));
		assertEquals(97862, perft(board, 3));

		board.loadFromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - -");
		assertEquals(14, perft(board, 1));
		assertEquals(191, perft(board, 2));
		assertEquals(2812, perft(board, 3));
		assertEquals(43238, perft(board, 4));

		board.loadFromFen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq -");
		assertEquals(6, perft(board, 1));
		assertEquals(264, perft(board, 2));
		assertEquals(9467, perft(board, 3));
		assertEquals(422333, perft(board, 4));

		board.loadFromFen("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ -");
		assertEquals(44, perft(board, 1));
		assertEquals(1486, perft(board, 2));
		assertEquals(62379, perft(board, 3));
		assertEquals(2103487, perft(board, 4));

		board.loadFromFen("r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10");
		assertEquals(46, perft(board, 1));
		assertEquals(2079, perft(board, 2));
		assertEquals(89890, perft(board, 3));
		assertEquals(3894594, perft(board, 4));
	}
}