package com.chessplatform.cip.training;

import com.chessplatform.cip.shared.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FsrsSchedulerServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

	private final FsrsSchedulerService schedulerService = new FsrsSchedulerService(
			new AppProperties(
					new AppProperties.StockfishProperties("stockfish", 1, 32, 5000),
					new AppProperties.FsrsProperties(0.90, 365, false)
			)
	);

	private LearningCardEntity newCard() {
		return new LearningCardEntity(
				UUID.fromString("11111111-1111-1111-1111-111111111111"),
				null,
				null,
				FsrsState.LEARNING,
				0,
				null,
				null,
				NOW,
				null,
				0.90,
				CardOriginType.REPERTOIRE,
				0
		);
	}

	@Test
	void shouldApplyAllRatingsDeterministicallyWithFixedClock() {
		FsrsSnapshot again = schedulerService.applyReview(newCard(), FsrsRating.AGAIN, NOW, 1500);
		assertEquals("LEARNING", again.state());
		assertEquals(0, again.step());
		assertEquals(NOW.plus(Duration.ofMinutes(1)), again.dueAt());

		FsrsSnapshot hard = schedulerService.applyReview(newCard(), FsrsRating.HARD, NOW, 3000);
		assertEquals("LEARNING", hard.state());
		assertEquals(0, hard.step());
		assertEquals(NOW.plus(Duration.ofMinutes(5).plusSeconds(30)), hard.dueAt());

		FsrsSnapshot good = schedulerService.applyReview(newCard(), FsrsRating.GOOD, NOW, 2000);
		assertEquals("LEARNING", good.state());
		assertEquals(1, good.step());
		assertEquals(NOW.plus(Duration.ofMinutes(10)), good.dueAt());

		FsrsSnapshot easy = schedulerService.applyReview(newCard(), FsrsRating.EASY, NOW, 1000);
		assertEquals("REVIEW", easy.state());
		assertNull(easy.step());
		assertTrue(easy.dueAt().isAfter(NOW.plus(Duration.ofDays(1))));
	}

	@Test
	void shouldLapseFromReviewToRelearningOnAgain() {
		LearningCardEntity card = newCard();
		FsrsSnapshot graduated = schedulerService.applyReview(card, FsrsRating.EASY, NOW, 1000);
		card.applyReviewOutcome(
				FsrsState.REVIEW,
				graduated.step(),
				graduated.stability(),
				graduated.difficulty(),
				graduated.dueAt(),
				graduated.lastReviewAt(),
				false
		);

		Instant reviewTime = graduated.dueAt();
		FsrsSnapshot lapsed = schedulerService.applyReview(card, FsrsRating.AGAIN, reviewTime, 5000);
		assertEquals("RELEARNING", lapsed.state());
		assertEquals(0, lapsed.step());
		assertEquals(reviewTime.plus(Duration.ofMinutes(10)), lapsed.dueAt());
	}
}