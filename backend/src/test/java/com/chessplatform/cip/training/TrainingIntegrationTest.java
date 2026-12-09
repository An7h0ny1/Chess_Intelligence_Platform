package com.chessplatform.cip.training;

import com.chessplatform.cip.TestcontainersConfiguration;
import com.chessplatform.cip.identity.CurrentUserProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TrainingIntegrationTest.FixedClockConfig.class})
@TestPropertySource(properties = "cip.fsrs.enable-fuzzing=false")
class TrainingIntegrationTest {

	static final Instant FIXED_NOW = Instant.parse("2026-12-06T12:00:00Z");

	@TestConfiguration
	static class FixedClockConfig {
		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
		}

		@Bean
		@Primary
		com.chessplatform.cip.analysis.engine.EngineService fakeEngineService() {
			return new com.chessplatform.cip.analysis.engine.EngineService() {
				@Override
				public com.chessplatform.cip.analysis.engine.EngineCapabilities probeCapabilities() {
					return new com.chessplatform.cip.analysis.engine.EngineCapabilities(true, "FakeSF", "fake", null);
				}

				@Override
				public com.chessplatform.cip.analysis.engine.EngineEvaluation evaluatePosition(String fen, int movetimeMs) {
					return new com.chessplatform.cip.analysis.engine.EngineEvaluation("d2d4", 20);
				}
			};
		}
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TrainingService trainingService;

	@Autowired
	private CurrentUserProvider currentUserProvider;

	@Autowired
	private LearningCardRepository cardRepository;

	@Autowired
	private ReviewRepository reviewRepository;

	@Test
	void shouldSeedStaggeredQueueAndUpdateCardAndReviewDeterministically() throws Exception {
		UUID userId = currentUserProvider.getCurrentUser().getId();
		long totalCards = cardRepository.countByUserId(userId);
		assertTrue(totalCards > 5, "Debe haber más de 5 tarjetas totales en Londres mini");

		// Regla 4.5 C: máximo 5 tarjetas nuevas vencidas hoy
		TrainingQueueResponse queue = trainingService.getDueQueue();
		assertEquals(5, queue.totalDue());

		mockMvc.perform(get("/api/v1/training/queue"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalDue").value(5));

		TrainingQueueResponse.QueueCardDto firstCard = queue.cards().getFirst();
		UUID exerciseId = firstCard.exerciseId();

		// 1. Jugada ilegal -> 422 ILLEGAL_MOVE sin crear review
		mockMvc.perform(post("/api/v1/training/exercises/{id}/attempt", exerciseId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"e2e5","durationMs":1000,"hintsUsed":0}
								"""))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errorCode").value("ILLEGAL_MOVE"));

		assertTrue(reviewRepository.findAllByLearningCardIdOrderByReviewedAtAsc(firstCard.learningCardId()).isEmpty());

		// 2. Jugada legal pero no aceptada (a2a3) -> AGAIN automático
		mockMvc.perform(post("/api/v1/training/exercises/{id}/attempt", exerciseId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"a2a3","durationMs":2500,"hintsUsed":0}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.wasAccepted").value(false))
				.andExpect(jsonPath("$.appliedRating").value("AGAIN"))
				.andExpect(jsonPath("$.newState").value("LEARNING"))
				.andExpect(jsonPath("$.nextDueAt").value("2026-12-06T12:01:00Z"));

		// 3. Jugada correcta (d2d4 en posición inicial) con pista -> HARD forzado aunque pida EASY
		mockMvc.perform(post("/api/v1/training/exercises/{id}/attempt", exerciseId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveUci":"d2d4","durationMs":1200,"hintsUsed":1,"requestedRating":"EASY"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.wasAccepted").value(true))
				.andExpect(jsonPath("$.appliedRating").value("HARD"))
				.andExpect(jsonPath("$.nextDueAt").value("2026-12-06T12:05:30Z"));

		List<ReviewEntity> reviews = reviewRepository
				.findAllByLearningCardIdOrderByReviewedAtAsc(firstCard.learningCardId());
		assertEquals(2, reviews.size());
		assertEquals(FsrsRating.AGAIN, reviews.get(0).getRating());
		assertEquals(FsrsRating.HARD, reviews.get(1).getRating());
		assertNotNull(reviews.get(1).getFsrsSnapshot().stability());

		// 4. Priorizar una tarjeta futura por GAME_DIAGNOSTIC la coloca primera en la cola
		LearningCardEntity futureCard = cardRepository
				.findDueQueue(userId, FIXED_NOW.plus(30, java.time.temporal.ChronoUnit.DAYS)).stream()
				.filter(c -> c.getDueAt().isAfter(FIXED_NOW))
				.findFirst()
				.orElseThrow();
		trainingService.prioritizeForGameDiagnostic(userId, futureCard.getExercise().getRepertoireNode().getId());

		TrainingQueueResponse updatedQueue = trainingService.getDueQueue();
		assertEquals(futureCard.getId(), updatedQueue.cards().getFirst().learningCardId());
		assertEquals("GAME_DIAGNOSTIC", updatedQueue.cards().getFirst().originType());
		assertEquals(1, updatedQueue.cards().getFirst().priorityBoost());
	}
}