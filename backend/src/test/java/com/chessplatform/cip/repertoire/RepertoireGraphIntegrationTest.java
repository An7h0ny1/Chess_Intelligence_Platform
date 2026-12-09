package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.TestcontainersConfiguration;
import com.chessplatform.cip.identity.CurrentUserProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RepertoireGraphIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepertoireImportService importService;

	@Autowired
	private RepertoireGraphService graphService;

	@Autowired
	private RepertoireRepository repertoireRepository;

	@Autowired
	private CurrentUserProvider currentUserProvider;

	@Test
	void shouldDetectSingleConvergentNodeWithTwoSanArrivalsForTransposicionPgn() throws Exception {
		String pgn = new ClassPathResource("repertoires/transposicion.pgn")
				.getContentAsString(StandardCharsets.UTF_8);

		RepertoireEntity rep = importService.createAndImportPgn(
				"Transposición Test " + UUID.randomUUID(),
				PlayerSide.WHITE,
				null,
				currentUserProvider.getCurrentUser(),
				pgn,
				"transposicion.pgn"
		);

		RepertoireDtos.RepertoireGraphResponse graph = graphService.getGraph(rep.getId(), null);

		// 8 nodos únicos y 8 aristas (las dos rutas convergen en un solo nodo)
		assertEquals(8, graph.nodes().size());
		assertEquals(8, graph.edges().size());
		assertEquals(1, graph.transpositions().size());

		RepertoireDtos.TranspositionDto trans = graph.transpositions().getFirst();
		assertEquals(2, trans.arrivals().size());

		List<String> lines = trans.arrivals().stream()
				.map(RepertoireDtos.TranspositionPathDto::formattedLine)
				.toList();
		assertTrue(lines.contains("1. d4 Nf6 2. Nf3 e6 3. Bf4"));
		assertTrue(lines.contains("1. d4 Nf6 2. Bf4 e6 3. Nf3"));

		// Verificar endpoint HTTP y parámetro maxDepth
		mockMvc.perform(get("/api/v1/repertoires/{id}/graph", rep.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.transpositions.length()").value(1))
				.andExpect(jsonPath("$.transpositions[0].arrivals.length()").value(2));

		mockMvc.perform(get("/api/v1/repertoires/{id}/graph", rep.getId()).param("maxDepth", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nodes.length()").value(3))
				.andExpect(jsonPath("$.transpositions.length()").value(0));
	}

	@Test
	void shouldConvergeTranspositionWhenOneLineHasFictitiousEnPassant() {
		// Ruta 1 termina con 2. e4 (FEN genera ep ficticio e3 sin captura legal)
		// Ruta 2 termina con 2. Nf3 (FEN tiene ep '-')
		String pgn = """
				[Event "Fictitious EP"]
				[Result "*"]

				1. e4 (1. Nf3 Nc6 2. e4) 1... Nc6 2. Nf3 *
				""";

		RepertoireEntity rep = importService.createAndImportPgn(
				"EP Ficticio " + UUID.randomUUID(),
				PlayerSide.WHITE,
				null,
				currentUserProvider.getCurrentUser(),
				pgn,
				"ep-ficticio.pgn"
		);

		RepertoireDtos.RepertoireGraphResponse graph = graphService.getGraph(rep.getId(), null);

		assertEquals(1, graph.transpositions().size());
		List<String> lines = graph.transpositions().getFirst().arrivals().stream()
				.map(RepertoireDtos.TranspositionPathDto::formattedLine)
				.toList();
		assertTrue(lines.contains("1. e4 Nc6 2. Nf3"));
		assertTrue(lines.contains("1. Nf3 Nc6 2. e4"));
	}

	@Test
	void londresMiniShouldReportTwoTranspositions() {
		RepertoireEntity londres = repertoireRepository.findByName("Londres mini").orElseThrow();
		RepertoireDtos.RepertoireGraphResponse graph = graphService.getGraph(londres.getId(), null);
		assertEquals(38, graph.nodes().size());
		assertEquals(39, graph.edges().size());
		assertEquals(2, graph.transpositions().size());
	}
}