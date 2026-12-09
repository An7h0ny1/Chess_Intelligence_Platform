package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.TestcontainersConfiguration;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.chess.InvalidChessDataException;
import com.chessplatform.cip.identity.CurrentUserProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RepertoireSeederIntegrationTest {

	@Autowired
	private CurrentUserProvider currentUserProvider;

	@Autowired
	private RepertoireRepository repertoireRepository;

	@Autowired
	private RepertoireNodeRepository nodeRepository;

	@Autowired
	private RepertoireEdgeRepository edgeRepository;

	@Autowired
	private RepertoireImportService importService;

	@Autowired
	private DemoDataSeeder demoDataSeeder;

	@Autowired
	private ChessService chessService;

	@Test
	void shouldSeedDemoUserAndLondresMiniWithTranspositionsAndIdempotency() {
		assertTrue(currentUserProvider.getCurrentUser().isDemo());

		RepertoireEntity londres = repertoireRepository.findByName("Londres mini").orElseThrow();
		assertEquals(PlayerSide.WHITE, londres.getPlayerSide());

		long nodeCount = nodeRepository.countByRepertoireId(londres.getId());
		long edgeCount = edgeRepository.countByFromNodeRepertoireId(londres.getId());
		assertTrue(nodeCount >= 30 && nodeCount <= 45, "Nodos esperados ~30-40, encontrados: " + nodeCount);
		assertTrue(edgeCount >= nodeCount - 1);

		// Transposición real: 1. d4 Nf6 2. Bf4 e6 3. e3 d5 == 1. d4 d5 2. Bf4 Nf6 3. e3 e6
		String fenAfterPath1 = chessService.applySanMove(
				chessService.applySanMove(
						chessService.applySanMove(
								chessService.applySanMove(
										chessService.applySanMove(
												chessService.applySanMove(chessService.initialFen(), "d4").fenAfter(),
												"d5").fenAfter(),
										"Bf4").fenAfter(),
								"Nf6").fenAfter(),
						"e3").fenAfter(),
				"e6").positionKeyAfter();

		RepertoireNodeEntity transposedNode = nodeRepository
				.findByRepertoireIdAndPositionKey(londres.getId(), fenAfterPath1)
				.orElseThrow();
		assertTrue(transposedNode.isUserTurn());

		// En 1. d4 d5 debe haber 2 aristas: Bf4 (MAINLINE) y Nf3 (ALTERNATIVE)
		String afterD4D5Key = chessService.applySanMove(
				chessService.applySanMove(chessService.initialFen(), "d4").fenAfter(),
				"d5").positionKeyAfter();
		RepertoireNodeEntity afterD4D5 = nodeRepository
				.findByRepertoireIdAndPositionKey(londres.getId(), afterD4D5Key)
				.orElseThrow();
		List<RepertoireEdgeEntity> edges = edgeRepository.findAllByFromNodeIdAndArchivedFalse(afterD4D5.getId());
		assertEquals(2, edges.size());
		assertTrue(edges.stream().anyMatch(e -> e.getMoveSan().equals("Bf4") && e.getMoveRole() == MoveRole.MAINLINE));
		assertTrue(edges.stream().anyMatch(e -> e.getMoveSan().equals("Nf3") && e.getMoveRole() == MoveRole.ALTERNATIVE));

		// Idempotencia del seeder
		ApplicationArguments emptyArgs = new DefaultApplicationArguments();
		demoDataSeeder.run(emptyArgs);
		assertEquals(nodeCount, nodeRepository.countByRepertoireId(londres.getId()));
		assertEquals(edgeCount, edgeRepository.countByFromNodeRepertoireId(londres.getId()));
	}

	@Test
	void shouldFailAndRollbackWhenRepertoireContainsIllegalMove() {
		RepertoireDefinition invalid = new RepertoireDefinition(
				"Repertorio Ilegal",
				PlayerSide.WHITE,
				List.of("d4 d5 e5")
		);

		assertThrows(InvalidChessDataException.class, () -> importService.importRepertoire(invalid));
		assertTrue(repertoireRepository.findByName("Repertorio Ilegal").isEmpty());
	}
}