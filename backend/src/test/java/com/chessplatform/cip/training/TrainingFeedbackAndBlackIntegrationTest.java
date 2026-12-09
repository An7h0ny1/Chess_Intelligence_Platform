package com.chessplatform.cip.training;

import com.chessplatform.cip.TestcontainersConfiguration;
import com.chessplatform.cip.analysis.GameAnalysisService;
import com.chessplatform.cip.analysis.GameDtos;
import com.chessplatform.cip.analysis.ImportGameRequest;
import com.chessplatform.cip.analysis.engine.EngineCapabilities;
import com.chessplatform.cip.analysis.engine.EngineEvaluation;
import com.chessplatform.cip.analysis.engine.EngineService;
import com.chessplatform.cip.identity.CurrentUserProvider;
import com.chessplatform.cip.repertoire.PlayerSide;
import com.chessplatform.cip.repertoire.RepertoireDtos;
import com.chessplatform.cip.repertoire.RepertoireEntity;
import com.chessplatform.cip.repertoire.RepertoireGraphService;
import com.chessplatform.cip.repertoire.RepertoireImportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TrainingFeedbackAndBlackIntegrationTest.FakeFeedbackEngineConfig.class})
class TrainingFeedbackAndBlackIntegrationTest {

	@TestConfiguration
	static class FakeFeedbackEngineConfig {
		@Bean
		@Primary
		EngineService fakeEngineService() {
			return new EngineService() {
				@Override
				public EngineCapabilities probeCapabilities() {
					return new EngineCapabilities(true, "FakeSF", "fake", null);
				}

				@Override
				public EngineEvaluation evaluatePosition(String fen, int movetimeMs) {
					// Después de 3. g4?? (rank 4 con 3P1BP1)
					if (fen.contains("3P1BP1")) {
						return new EngineEvaluation("f6g4", 180);
					}
					// Después de 3. Nf3 (sólida fuera de libro en 1. d4 d5 2. Bf4 Nf6)
					if (fen.contains("5N2/PPP1PPPP")) {
						return new EngineEvaluation("e7e6", -15);
					}
					// En Negras: después de 1. e4 Na6?? (caballo negro en a6)
					if (fen.contains("n7/")) {
						return new EngineEvaluation("d2d4", 150);
					}
					return new EngineEvaluation("e2e3", 20);
				}
			};
		}
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepertoireImportService importService;

	@Autowired
	private RepertoireGraphService graphService;

	@Autowired
	private TrainingExerciseRepository exerciseRepository;

	@Autowired
	private GameAnalysisService gameAnalysisService;

	@Autowired
	private CurrentUserProvider currentUserProvider;

	@Test
	void shouldClassifyAllFourFeedbackKindsAndAllowAddingEngineEqual() throws Exception {
		RepertoireEntity rep = importService.createAndImportPgn(
				"Feedback 4 Tipos " + UUID.randomUUID(),
				PlayerSide.WHITE,
				null,
				currentUserProvider.getCurrentUser(),
				"1. d4 d5 2. Bf4 (2. Nf3) 2... Nf6 3. e3 *",
				"feedback.pgn"
		);

		RepertoireDtos.RepertoireGraphResponse graph = graphService.getGraph(rep.getId(), null);

		// Nodo 1: 1. d4 d5 -> tiene MAINLINE (Bf4 = c1f4) y ALTERNATIVE (Nf3 = g1f3)
		UUID nodeD4D5Id = graph.nodes().stream()
				.filter(n -> n.depth() == 2)
				.findFirst().orElseThrow().id();
		TrainingExerciseEntity exD4D5 = exerciseRepository.findByRepertoireNodeId(nodeD4D5Id).orElseThrow();

		// 1. OPTIMAL
		mockMvc.perform(post("/api/v1/training/exercises/{id}/attempt", exD4D5.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"c1f4","durationMs":1000,"hintsUsed":0,"requestedRating":"GOOD"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.feedbackKind").value("OPTIMAL"))
				.andExpect(jsonPath("$.wasAccepted").value(true));

		// 2. VALID_ALTERNATIVE
		mockMvc.perform(post("/api/v1/training/exercises/{id}/attempt", exD4D5.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"g1f3","durationMs":1000,"hintsUsed":0,"requestedRating":"GOOD"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.feedbackKind").value("VALID_ALTERNATIVE"))
				.andExpect(jsonPath("$.wasAccepted").value(true));

		// Nodo 2: 1. d4 d5 2. Bf4 Nf6 -> espera e3 (e2e3)
		UUID nodeDepth4Id = graph.nodes().stream()
				.filter(n -> n.depth() == 4)
				.findFirst().orElseThrow().id();
		TrainingExerciseEntity exDepth4 = exerciseRepository.findByRepertoireNodeId(nodeDepth4Id).orElseThrow();

		// 3. TACTICAL_ERROR (3. g4?? -> pérdida 200 cp >= 30)
		mockMvc.perform(post("/api/v1/training/exercises/{id}/attempt", exDepth4.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"g2g4","durationMs":1000,"hintsUsed":0}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.feedbackKind").value("TACTICAL_ERROR"))
				.andExpect(jsonPath("$.appliedRating").value("AGAIN"))
				.andExpect(jsonPath("$.centipawnLoss").value(200));

		// 4. OFF_BOOK_PLAYABLE (3. Nf3 -> pérdida 5 cp < 30)
		mockMvc.perform(post("/api/v1/training/exercises/{id}/attempt", exDepth4.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"g1f3","durationMs":1000,"hintsUsed":0}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.feedbackKind").value("OFF_BOOK_PLAYABLE"))
				.andExpect(jsonPath("$.appliedRating").value("AGAIN"))
				.andExpect(jsonPath("$.repertoireEditable").value(true));

		// 5. Añadir 3. Nf3 como ENGINE_EQUAL -> siguiente intento pasa a VALID_ALTERNATIVE
		mockMvc.perform(post("/api/v1/training/exercises/{id}/accepted-moves", exDepth4.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"g1f3","acceptanceType":"ENGINE_EQUAL","explanation":"Orden flexible"}
								"""))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/v1/training/exercises/{id}/attempt", exDepth4.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"g1f3","durationMs":1000,"hintsUsed":0,"requestedRating":"GOOD"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.feedbackKind").value("VALID_ALTERNATIVE"))
				.andExpect(jsonPath("$.wasAccepted").value(true));
	}

	@Test
	void shouldDetectDeviationInBlackRepertoireAndIgnoreValidTransposition() throws Exception {
		String blackPgn = new ClassPathResource("repertoires/negras-mini.pgn")
				.getContentAsString(StandardCharsets.UTF_8);

		RepertoireEntity blackRep = importService.createAndImportPgn(
				"Caro-Kann Test " + UUID.randomUUID(),
				PlayerSide.BLACK,
				null,
				currentUserProvider.getCurrentUser(),
				blackPgn,
				"negras-mini.pgn"
		);

		// Partida donde Negras fallan en la jugada 1... Na6?? en vez de 1... c6
		String blunderBlackGame = """
				[Event "Black Deviation"]
				[White "Rival"]
				[Black "Demo"]
				[Result "1-0"]

				1. e4 Na6 2. d4 1-0
				""";

		GameDtos.GameDetailResponse res = gameAnalysisService.importAndAnalyze(
				new ImportGameRequest(blunderBlackGame, PlayerSide.BLACK, blackRep.getId())
		);
		assertNotNull(res.deviation());
		assertEquals(2, res.deviation().plyNumber());
		assertEquals("Na6", res.deviation().playedMoveSan());
		assertEquals("MISTAKE", res.deviation().severity().name());
		assertNotNull(res.deviation().remediationCardId());

		// Transposición en repertorio de Blancas: 1. d4 Nf6 2. Bf4 e6 3. e3 d5 (alcanzado por orden inverso)
		String transPgn = """
				[Event "Transposition Game"]
				[White "Demo"]
				[Black "Rival"]
				[Result "*"]

				1. d4 d5 2. Bf4 Nf6 3. e3 e6 4. Nf3 *
				""";
		GameDtos.GameDetailResponse noFalseDev = gameAnalysisService.importAndAnalyze(
				new ImportGameRequest(transPgn, PlayerSide.WHITE, null)
		);
		assertNull(noFalseDev.deviation(), "Una transposición del repertorio no debe contar como desviación");
	}
}