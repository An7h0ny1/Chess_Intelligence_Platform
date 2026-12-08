package com.chessplatform.cip.training;

import com.chessplatform.cip.identity.AppUserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "learning_card")
public class LearningCardEntity {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private AppUserEntity user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "exercise_id", nullable = false)
	private TrainingExerciseEntity exercise;

	@Enumerated(EnumType.STRING)
	@Column(name = "fsrs_state", nullable = false, length = 20)
	private FsrsState fsrsState;

	@Column
	private Integer step;

	@Column
	private Double stability;

	@Column
	private Double difficulty;

	@Column(name = "due_at", nullable = false)
	private Instant dueAt;

	@Column(name = "last_review_at")
	private Instant lastReviewAt;

	@Column(name = "desired_retention", nullable = false)
	private double desiredRetention;

	@Enumerated(EnumType.STRING)
	@Column(name = "origin_type", nullable = false, length = 30)
	private CardOriginType originType;

	@Column(name = "priority_boost", nullable = false)
	private int priorityBoost;

	protected LearningCardEntity() {
	}

	public LearningCardEntity(
			UUID id,
			AppUserEntity user,
			TrainingExerciseEntity exercise,
			FsrsState fsrsState,
			Integer step,
			Double stability,
			Double difficulty,
			Instant dueAt,
			Instant lastReviewAt,
			double desiredRetention,
			CardOriginType originType,
			int priorityBoost) {
		this.id = id;
		this.user = user;
		this.exercise = exercise;
		this.fsrsState = fsrsState;
		this.step = step;
		this.stability = stability;
		this.difficulty = difficulty;
		this.dueAt = dueAt;
		this.lastReviewAt = lastReviewAt;
		this.desiredRetention = desiredRetention;
		this.originType = originType;
		this.priorityBoost = priorityBoost;
	}

	public UUID getId() {
		return id;
	}

	public AppUserEntity getUser() {
		return user;
	}

	public TrainingExerciseEntity getExercise() {
		return exercise;
	}

	public FsrsState getFsrsState() {
		return fsrsState;
	}

	public Integer getStep() {
		return step;
	}

	public Double getStability() {
		return stability;
	}

	public Double getDifficulty() {
		return difficulty;
	}

	public Instant getDueAt() {
		return dueAt;
	}

	public Instant getLastReviewAt() {
		return lastReviewAt;
	}

	public double getDesiredRetention() {
		return desiredRetention;
	}

	public CardOriginType getOriginType() {
		return originType;
	}

	public int getPriorityBoost() {
		return priorityBoost;
	}

	public void applyReviewOutcome(
			FsrsState fsrsState,
			Integer step,
			Double stability,
			Double difficulty,
			Instant dueAt,
			Instant lastReviewAt,
			boolean resetPriorityBoost) {
		this.fsrsState = fsrsState;
		this.step = step;
		this.stability = stability;
		this.difficulty = difficulty;
		this.dueAt = dueAt;
		this.lastReviewAt = lastReviewAt;
		if (resetPriorityBoost) {
			this.priorityBoost = 0;
		}
	}

	public void prioritizeForGameDiagnostic(Instant now) {
		this.dueAt = now;
		this.priorityBoost = this.priorityBoost + 1;
		this.originType = CardOriginType.GAME_DIAGNOSTIC;
	}
	public void pullDueToNow(Instant now) {
		this.dueAt = now;
	}
}