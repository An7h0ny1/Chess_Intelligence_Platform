package com.chessplatform.cip.chess;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChessServiceTest {

	private final ChessService chessService = new ChessService();

	@Test
	void shouldProduceSamePositionKeyAcrossTranspositions() {
		String fenA = chessService.initialFen();
		fenA = chessService.applySanMove(fenA, "Nf3").fenAfter();
		fenA = chessService.applySanMove(fenA, "d5").fenAfter();
		AppliedMoveResult endA = chessService.applySanMove(fenA, "g3");

		String fenB = chessService.initialFen();
		fenB = chessService.applySanMove(fenB, "g3").fenAfter();
		fenB = chessService.applySanMove(fenB, "d5").fenAfter();
		AppliedMoveResult endB = chessService.applySanMove(fenB, "Nf3");

		assertNotEquals(endA.fenAfter(), endB.fenAfter());
		assertEquals(endA.positionKeyAfter(), endB.positionKeyAfter());
	}

	@Test
	void shouldNormalizeFalseEnPassantAndPreserveLegalEnPassant() {
		// 1. e4 marca e3 en el FEN, pero ningún peón negro puede capturar al paso
		AppliedMoveResult afterE4 = chessService.applyUciMove(chessService.initialFen(), "e2e4");
		assertTrue(afterE4.fenAfter().contains(" e3 "));
		assertEquals(
				"rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq -",
				afterE4.positionKeyAfter()
		);

		// En esta posición el peón blanco en e5 SÍ puede capturar al paso en d6
		String realEpFen = "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1";
		assertEquals(
				"4k3/8/8/3pP3/8/8/8/4K3 w - d6",
				chessService.canonicalPositionKey(realEpFen)
		);

		// Si el peón en e5 está clavado verticalmente (rey e1, torre e8), d6 NO es captura legal al paso
		String pinnedEpFen = "4r1k1/8/8/3pP3/8/8/8/4K3 w - d6 0 1";
		assertEquals(
				"4r1k1/8/8/3pP3/8/8/8/4K3 w - -",
				chessService.canonicalPositionKey(pinnedEpFen)
		);
	}

	@Test
	void shouldValidateLegalityUsingLegalMovesAndConvertUciSan() {
		String startFen = chessService.initialFen();

		assertTrue(chessService.isMoveLegal(startFen, "e2e4"));
		assertFalse(chessService.isMoveLegal(startFen, "e2e5"));

		assertThrows(InvalidChessDataException.class,
				() -> chessService.applyUciMove(startFen, "e2e5"));

		// Caso histórico issue #131: peón no puede capturar avanzando recto
		String forwardCaptureFen = "4k3/8/3q4/3P4/8/8/8/4K3 w - - 0 1";
		assertFalse(chessService.isMoveLegal(forwardCaptureFen, "d5d6"));
		assertThrows(InvalidChessDataException.class,
				() -> chessService.applyUciMove(forwardCaptureFen, "d5d6"));

		// Conversión SAN <-> UCI
		AppliedMoveResult nf3 = chessService.applySanMove(startFen, "Nf3");
		assertEquals("g1f3", nf3.moveUci());
		assertEquals("Nf3", nf3.moveSan());

		// Enroque y promoción
		String castlingFen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1";
		AppliedMoveResult castle = chessService.applySanMove(castlingFen, "O-O");
		assertEquals("e1g1", castle.moveUci());

		String promoFen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1";
		AppliedMoveResult promo = chessService.applyUciMove(promoFen, "a7a8q");
		assertEquals("a8=Q+", promo.moveSan());
	}

	@Test
	void shouldParseValidSinglePgnAndRejectInvalidOrMultiGame() {
		String pgn = """
				[Event "London Test"]
				[Site "Local"]
				[Date "2026.12.06"]
				[Round "1"]
				[White "Demo"]
				[Black "Opponent"]
				[Result "1-0"]

				1. d4 d5 2. Bf4 Nf6 1-0
				""";

		ParsedPgnGame game = chessService.parseSinglePgn(pgn);
		assertEquals("Demo", game.whitePlayer());
		assertEquals("Opponent", game.blackPlayer());
		assertEquals(4, game.moves().size());
		assertEquals("d2d4", game.moves().get(0).moveUci());
		assertEquals("d4", game.moves().get(0).moveSan());
		assertEquals("c1f4", game.moves().get(2).moveUci());
		assertEquals("Bf4", game.moves().get(2).moveSan());

		assertThrows(InvalidChessDataException.class, () -> chessService.parseSinglePgn(""));

		String twoGames = """
				[Event "G1"]
				[Result "*"]
				1. d4 d5 *

				[Event "G2"]
				[Result "*"]
				1. e4 e5 *
				""";
		assertEquals(2, chessService.parsePgn(twoGames).size());
		assertThrows(InvalidChessDataException.class, () -> chessService.parseSinglePgn(twoGames));
	}
}