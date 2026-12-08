package com.chessplatform.cip.chess;

import com.github.bhlangonijr.chesslib.game.Game;
import com.github.bhlangonijr.chesslib.pgn.PgnIterator;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

class ChesslibNestedPgnSpikeTest {

	@Test
	void probeChesslibSupportForNestedVariationsCommentsAndNags() {
		String nestedPgn = """
				[Event "Spike"]
				[White "A"]
				[Black "B"]
				[Result "*"]

				{Comentario inicial} 1. d4 {Centro} d5
				(1... Nf6 {India}
					(1... c5 ; comentario punto y coma
						2. d5 (2. e3 e6!))
					2. Bf4!?)
				2. Bf4 $1 *
				""";

		try (PgnIterator it = new PgnIterator(Arrays.asList(nestedPgn.split("\\R")))) {
			for (Game g : it) {
				System.out.println("=== SPIKE NESTED ===");
				System.out.println("HalfMoves: " + g.getHalfMoves());
				System.out.println("Variations: " + g.getVariations());
				System.out.println("Comments: " + g.getComments());
				System.out.println("NAGs: " + g.getNag());
				System.out.println("Properties: " + g.getProperty());
			}
		} catch (Exception e) {
			System.out.println("=== SPIKE NESTED ERROR ===");
			e.printStackTrace(System.out);
		}

		String illegalInNestedPgn = """
				[Event "Illegal Nested"]
				[Result "*"]

				1. d4 d5 (1... Nf6 2. Bf4 (2. e3 Nxe4)) 2. Bf4 *
				""";

		try (PgnIterator it = new PgnIterator(Arrays.asList(illegalInNestedPgn.split("\\R")))) {
			for (Game g : it) {
				System.out.println("=== SPIKE ILLEGAL ===");
				System.out.println("HalfMoves: " + g.getHalfMoves());
				System.out.println("Variations: " + g.getVariations());
			}
		} catch (Exception e) {
			System.out.println("=== SPIKE ILLEGAL ERROR ===");
			System.out.println(e.getClass().getSimpleName() + ": " + e.getMessage());
		}
	}
}