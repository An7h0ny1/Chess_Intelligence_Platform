package com.chessplatform.cip.training;

import com.chessplatform.cip.shared.config.AppProperties;
import io.github.openspacedrepetition.Card;
import io.github.openspacedrepetition.CardAndReviewLog;
import io.github.openspacedrepetition.Rating;
import io.github.openspacedrepetition.Scheduler;
import io.github.openspacedrepetition.State;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class FsrsSchedulerService {

	private static final String ALGORITHM_VERSION = "FSRS-5";
	private final Scheduler scheduler;

	public FsrsSchedulerService(AppProperties properties) {
		AppProperties.FsrsProperties fsrs = properties.fsrs();
		this.scheduler = Scheduler.builder()
				.desiredRetention(fsrs.desiredRetention())
				.learningSteps(new Duration[]{
						Duration.ofMinutes(1),
						Duration.ofMinutes(10)
				})
				.relearningSteps(new Duration[]{
						Duration.ofMinutes(10)
				})
				.maximumInterval(fsrs.maximumIntervalDays())
				.enableFuzzing(fsrs.enableFuzzing())
				.build();
	}

	public FsrsSnapshot applyReview(LearningCardEntity entity, FsrsRating rating, Instant now, int durationMs) {
		Card card = Card.builder()
				.cardId(entity.getId().hashCode())
				.state(toLibState(entity.getFsrsState()))
				.step(entity.getStep())
				.stability(entity.getStability())
				.difficulty(entity.getDifficulty())
				.due(entity.getDueAt())
				.lastReview(entity.getLastReviewAt())
				.build();

		CardAndReviewLog result = scheduler.reviewCard(
				card,
				toLibRating(rating),
				now,
				Math.max(0, durationMs)
		);

		Card updated = result.card();
		double retrievability = scheduler.getCardRetrievability(updated, now);

		return new FsrsSnapshot(
				toDomainState(updated.getState()).name(),
				updated.getStep(),
				updated.getStability(),
				updated.getDifficulty(),
				updated.getDue(),
				updated.getLastReview(),
				retrievability,
				ALGORITHM_VERSION
		);
	}

	private State toLibState(FsrsState state) {
		return switch (state) {
			case LEARNING -> State.LEARNING;
			case REVIEW -> State.REVIEW;
			case RELEARNING -> State.RELEARNING;
		};
	}

	private FsrsState toDomainState(State state) {
		return switch (state) {
			case LEARNING -> FsrsState.LEARNING;
			case REVIEW -> FsrsState.REVIEW;
			case RELEARNING -> FsrsState.RELEARNING;
		};
	}

	private Rating toLibRating(FsrsRating rating) {
		return switch (rating) {
			case AGAIN -> Rating.AGAIN;
			case HARD -> Rating.HARD;
			case GOOD -> Rating.GOOD;
			case EASY -> Rating.EASY;
		};
	}
}