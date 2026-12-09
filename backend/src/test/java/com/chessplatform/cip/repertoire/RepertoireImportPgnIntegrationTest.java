package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.TestcontainersConfiguration;
import com.chessplatform.cip.identity.CurrentUserProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RepertoireImportPgnIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepertoireRepository repertoireRepository;

	@Autowired
	private RepertoireNodeRepository nodeRepository;

	@Autowired
	private RepertoireEdgeRepository edgeRepository;

	@Autowired
	private RepertoireImportService importService;

	@Autowired
	private CurrentUserProvider currentUserProvider;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void londresMiniPgnShouldMatchExactJsonGraph() {
		RepertoireEntity londres = repertoireRepository.findByName("Londres mini").orElseThrow();
		// 38 nodos únicos y 39 aristas para las 6 líneas originales con clave board-only
		assertEquals(38, nodeRepository.countByRepertoireId(londres.getId()));
		assertEquals(39, edgeRepository.countByFromNodeRepertoireIdAndArchivedFalse(londres.getId()));
	}

	@Test
	void shouldImportMergeReplaceDetectCyclesTrapsAndRollbackIllegalPgn() throws Exception {
		RepertoireEntity rep = repertoireRepository.save(new RepertoireEntity(
				UUID.randomUUID(),
				"Test PGN Import " + UUID.randomUUID(),
				null,
				PlayerSide.WHITE,
				currentUserProvider.getCurrentUser(),
				null,
				0,
				false,
				Instant.now()
		));

		// 1. Importar con comentario previo, posterior, TRAMPA:, NAGs y ciclo de repetición
		String validPgn = """
				[Event "Test"]
				[Result "*"]

				1. d4 {Centro} d5
				  ({TRAMPA: gambito} 1... c5 {Siciliana} 2. dxc5)
				  2. Bf4! Nf6 (2... Nc6 3. Nc3 Nb8 4. Nb1) *
				""";

		RepertoireDtos.ImportReportResponse report = importService.importPgnIntoRepertoire(
				rep.getId(), validPgn, ImportMode.MERGE, false, "valid.pgn"
		);
		assertEquals(ImportStatus.SUCCESS, report.status());
		assertEquals(1, report.contentVersion());
		assertEquals(1, report.warnings().size());
		assertTrue(report.warnings().getFirst().startsWith("REPETITION_CYCLE:"));

		long nodesBefore = nodeRepository.countByRepertoireId(rep.getId());
		long activeEdgesBefore = edgeRepository.countByFromNodeRepertoireIdAndArchivedFalse(rep.getId());

		// Verificar que TRAMPA: se guardó como MoveRole.TRAP
		List<RepertoireEdgeEntity> edges = edgeRepository.findAllByFromNodeRepertoireId(rep.getId());
		assertTrue(edges.stream().anyMatch(e -> e.getMoveSan().equals("c5") && e.getMoveRole() == MoveRole.TRAP));
		assertTrue(edges.stream().anyMatch(e -> e.getMoveSan().equals("Bf4") && e.getNags().contains("$1")));

		// 2. Idempotencia en MERGE
		RepertoireDtos.ImportReportResponse mergeAgain = importService.importPgnIntoRepertoire(
				rep.getId(), validPgn, ImportMode.MERGE, false, "valid.pgn"
		);
		assertEquals(0, mergeAgain.nodesCreated());
		assertEquals(0, mergeAgain.edgesCreated());
		assertEquals(nodesBefore, nodeRepository.countByRepertoireId(rep.getId()));
		assertEquals(activeEdgesBefore, edgeRepository.countByFromNodeRepertoireIdAndArchivedFalse(rep.getId()));

		// 3. Jugada ilegal en variante profunda -> 422 ILLEGAL_MOVE_IN_IMPORT con ruta y sin guardar nada
		String illegalPgn = """
				[Event "Ilegal"]
				[Result "*"]

				1. d4 d5 (1... Nf6 2. Bf4 (2. e3 Nxe4)) 2. Bf4 *
				""";
		String illegalBody = jsonMapper.writeValueAsString(Map.of(
				"pgn", illegalPgn,
				"mode", "MERGE",
				"overwriteText", false,
				"filename", "ilegal.pgn"
		));

		mockMvc.perform(post("/api/v1/repertoires/{id}/import-pgn", rep.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(illegalBody))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errorCode").value("ILLEGAL_MOVE_IN_IMPORT"))
				.andExpect(jsonPath("$.errors[0]").exists());

		// El grafo quedó intacto tras el rollback
		assertEquals(nodesBefore, nodeRepository.countByRepertoireId(rep.getId()));
		assertEquals(activeEdgesBefore, edgeRepository.countByFromNodeRepertoireIdAndArchivedFalse(rep.getId()));

		// 4. REPLACE archiva las aristas ausentes sin borrarlas
		String reducedPgn = "1. d4 d5 2. Bf4 *";
		RepertoireDtos.ImportReportResponse replaceReport = importService.importPgnIntoRepertoire(
				rep.getId(), reducedPgn, ImportMode.REPLACE, false, "reduced.pgn"
		);
		assertTrue(replaceReport.edgesArchived() > 0);
		assertEquals(3, edgeRepository.countByFromNodeRepertoireIdAndArchivedFalse(rep.getId()));
		assertEquals(activeEdgesBefore, edgeRepository.countByFromNodeRepertoireId(rep.getId()));
	}

	@Test
	void shouldRejectOfficialRepertoireEditWith422() throws Exception {
		RepertoireEntity official = repertoireRepository.save(new RepertoireEntity(
				UUID.randomUUID(),
				"Oficial Curso " + UUID.randomUUID(),
				null,
				PlayerSide.WHITE,
				null,
				UUID.randomUUID(),
				1,
				false,
				Instant.now()
		));

		String pgn = new ClassPathResource("repertoires/londres-mini.pgn")
				.getContentAsString(StandardCharsets.UTF_8);

		String body = jsonMapper.writeValueAsString(Map.of("pgn", pgn, "mode", "MERGE"));
		mockMvc.perform(post("/api/v1/repertoires/{id}/import-pgn", official.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errorCode").value("REPERTOIRE_NOT_EDITABLE"));
	}
}