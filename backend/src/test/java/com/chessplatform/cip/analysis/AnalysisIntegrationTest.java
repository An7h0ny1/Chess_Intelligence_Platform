package com.chessplatform.cip.analysis;

import com.chessplatform.cip.TestcontainersConfiguration;
import com.chessplatform.cip.analysis.engine.EngineCapabilities;
import com.chessplatform.cip.analysis.engine.EngineEvaluation;
import com.chessplatform.cip.analysis.engine.EngineService;
import com.chessplatform.cip.training.TrainingQueueResponse;
import com.chessplatform.cip.training.TrainingService;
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
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AnalysisIntegrationTest.FakeEngineConfig.class})
class AnalysisIntegrationTest {

	@TestConfiguration
	static class FakeEngineConfig {
		@Bean
		@Primary
		EngineService fakeEngineService() {
			return new EngineService() {
				@Override
				public EngineCapabilities probeCapabilities() {
					return new EngineCapabilities(true, "FakeStockfish", "fake", null);
				}

				@Override
				public EngineEvaluation evaluatePosition(String fen, int movetimeMs) {
					// Después de 3. g4?? (peón blanco en g4, turno de negras)
					if (fen.contains("3P1BP1")) {
						return new EngineEvaluation("f6g4", 180); // +180 cp para negras => -180 cp para blancas
					}
					// Antes de 3. g4 o en alternativa sólida 3. Nf3
					if (fen.contains("5N2")) {
						return new EngineEvaluation("e7e6", -15); // +15 cp para blancas => pérdida < 30 cp
					}
					return new EngineEvaluation("e2e3", 20);
				}
			};
		}
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TrainingService trainingService;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void shouldDetectDeviationPrioritizeQueueAndHandleIdempotencyAndOpponentLeavingBook() throws Exception {
		String mistakePgn = new ClassPathResource("demo-games/londres-mistake.pgn")
				.getContentAsString(StandardCharsets.UTF_8);

		String bodyMistake = jsonMapper.writeValueAsString(Map.of("pgn", mistakePgn, "userSide", "WHITE"));

		// 1. Importar partida con error (3. g4??) -> MISTAKE (180+20 = 200 cp) + remediación prioritaria
		mockMvc.perform(post("/api/v1/games/import")
						.contentType(MediaType.APPLICATION_JSON)
						.content(bodyMistake))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.duplicate").value(false))
				.andExpect(jsonPath("$.deviation.plyNumber").value(5))
				.andExpect(jsonPath("$.deviation.playedMoveSan").value("g4"))
				.andExpect(jsonPath("$.deviation.severity").value("MISTAKE"))
				.andExpect(jsonPath("$.deviation.centipawnLoss").value(200))
				.andExpect(jsonPath("$.deviation.remediationCardId").isNotEmpty());

		// Verificar que esa posición pasó al frente de la cola con origen GAME_DIAGNOSTIC
		TrainingQueueResponse queue = trainingService.getDueQueue();
		assertFalse(queue.cards().isEmpty());
		assertEquals("GAME_DIAGNOSTIC", queue.cards().getFirst().originType());
		assertEquals(1, queue.cards().getFirst().priorityBoost());

		// 2. Idempotencia: reimportar mismo PGN devuelve duplicate = true
		mockMvc.perform(post("/api/v1/games/import")
						.contentType(MediaType.APPLICATION_JSON)
						.content(bodyMistake))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.duplicate").value(true));

		// 3. Rival sale del libro primero (1. d4 e5 2. dxe5) -> NO hay desviación del usuario
		String opponentOutOfBookPgn = """
				[Event "Opponent Deviates"]
				[White "Demo"]
				[Black "Rival"]
				[Result "1-0"]

				1. d4 e5 2. dxe5 Nc6 1-0
				""";
		String bodyOpponent = jsonMapper.writeValueAsString(Map.of("pgn", opponentOutOfBookPgn, "userSide", "WHITE"));
		mockMvc.perform(post("/api/v1/games/import")
						.contentType(MediaType.APPLICATION_JSON)
						.content(bodyOpponent))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.deviation").isEmpty());

		// 4. Bando sin repertorio (BLACK) -> 422
		String bodyBlack = jsonMapper.writeValueAsString(Map.of("pgn", opponentOutOfBookPgn, "userSide", "BLACK"));
		mockMvc.perform(post("/api/v1/games/import")
						.contentType(MediaType.APPLICATION_JSON)
						.content(bodyBlack))
				.andExpect(status().isUnprocessableEntity());

		mockMvc.perform(get("/api/v1/games"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
	}
}