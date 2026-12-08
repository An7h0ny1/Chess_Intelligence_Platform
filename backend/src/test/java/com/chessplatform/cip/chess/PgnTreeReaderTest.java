package com.chessplatform.cip.chess;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PgnTreeReaderTest {

	private final PgnTreeReader reader = new RecursivePgnTreeReader();

	@Test
	void shouldParseNestedVariationsCommentsBeforeAfterSemicolonAndNags() {
		String pgn = """
				[Event "Londres Completo"]
				[White "Blancas"]
				[Black "Negras"]
				[Result "*"]

				{Introducción al Londres} 1. d4 {Centro clásico} d5
				({TRAMPA: gambito inesperado} 1... Nf6 {India de Rey}
					(1... c5 ; comentario de fin de linea
						2. d5 (2. e3 e6!))
					2. Bf4!?)
				2. Bf4 $1 *
				""";

		PgnTree tree = reader.read(pgn);
		assertEquals("Londres Completo", tree.headers().get("Event"));
		assertEquals(1, tree.rootMoves().size());

		PgnMoveNode d4 = tree.rootMoves().getFirst();
		assertEquals("d4", d4.san());
		assertEquals(1, d4.plyNumber());
		assertEquals("Introducción al Londres", d4.commentBefore());
		assertEquals("Centro clásico", d4.commentAfter());

		// Después de 1. d4 hay 3 respuestas: d5 (principal), Nf6 (variante 1), c5 (variante 1.1)
		assertEquals(3, d4.children().size());

		PgnMoveNode d5 = d4.children().get(0);
		assertEquals("d5", d5.san());
		assertEquals("Línea principal", d5.variationPath());
		assertEquals(1, d5.children().size());
		PgnMoveNode mainBf4 = d5.children().getFirst();
		assertEquals("Bf4", mainBf4.san());
		assertEquals(List.of("$1"), mainBf4.nags());

		PgnMoveNode nf6 = d4.children().get(1);
		assertEquals("Nf6", nf6.san());
		assertEquals("Variante 1", nf6.variationPath());
		assertEquals("TRAMPA: gambito inesperado", nf6.commentBefore());
		assertEquals("India de Rey", nf6.commentAfter());
		assertEquals(1, nf6.children().size());
		PgnMoveNode nf6Bf4 = nf6.children().getFirst();
		assertEquals("Bf4", nf6Bf4.san());
		assertEquals(List.of("$5"), nf6Bf4.nags());

		PgnMoveNode c5 = d4.children().get(2);
		assertEquals("c5", c5.san());
		assertEquals("Variante 1.1", c5.variationPath());
		assertEquals("comentario de fin de linea", c5.commentAfter());
		assertEquals(2, c5.children().size());

		PgnMoveNode c5D5 = c5.children().get(0);
		assertEquals("d5", c5D5.san());
		assertEquals(3, c5D5.plyNumber());

		PgnMoveNode c5E3 = c5.children().get(1);
		assertEquals("e3", c5E3.san());
		assertEquals(3, c5E3.plyNumber());
		assertEquals(1, c5E3.children().size());
		PgnMoveNode c5E6 = c5E3.children().getFirst();
		assertEquals("e6", c5E6.san());
		assertEquals(4, c5E6.plyNumber());
		assertEquals(List.of("$1"), c5E6.nags());
	}

	@Test
	void shouldDistinguishBeforeAndAfterCommentsOnSameMove() {
		String pgn = """
				[Event "Comments"]
				[Result "*"]

				1. d4 {Nodo d4} {Explica arista d5} d5 {Nodo d5} *
				""";

		PgnTree tree = reader.read(pgn);
		PgnMoveNode d4 = tree.rootMoves().getFirst();
		assertEquals("Nodo d4", d4.commentAfter());

		PgnMoveNode d5 = d4.children().getFirst();
		assertEquals("Explica arista d5", d5.commentBefore());
		assertEquals("Nodo d5", d5.commentAfter());
	}

	@Test
	void shouldRejectSetUpOrCustomFenHeaderWithNonStandardStart() {
		String pgn = """
				[Event "Custom FEN"]
				[SetUp "1"]
				[FEN "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"]
				[Result "*"]

				1. O-O *
				""";

		PgnParseException ex = assertThrows(PgnParseException.class, () -> reader.read(pgn));
		assertEquals("NON_STANDARD_START", ex.getErrorCode());
	}

	@Test
	void shouldRejectEmptyPgnAndSyntaxErrors() {
		PgnParseException emptyEx = assertThrows(PgnParseException.class, () -> reader.read("   "));
		assertEquals("EMPTY_PGN", emptyEx.getErrorCode());

		PgnParseException unclosedParen = assertThrows(
				PgnParseException.class,
				() -> reader.read("1. d4 d5 (1... Nf6 2. Bf4 *")
		);
		assertEquals("INVALID_PGN_SYNTAX", unclosedParen.getErrorCode());

		PgnParseException unclosedComment = assertThrows(
				PgnParseException.class,
				() -> reader.read("1. d4 {sin cerrar d5 *")
		);
		assertEquals("INVALID_PGN_SYNTAX", unclosedComment.getErrorCode());
	}
}