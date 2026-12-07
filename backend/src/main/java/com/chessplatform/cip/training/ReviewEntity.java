package com.chessplatform.cip.training;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "review")
public class ReviewEntity {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "learning_card_id", nullable = false)
	private LearningCardEntity learningCard;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private FsrsRating rating;

	@Column(name = "submitted_move_uci", nullable = false, length = 5)
	private String submittedMoveUci;

	@Column(name = "was_accepted", nullable = false)
	private boolean wasAccepted;

	@Column(name = "hints_used", nullable = false)
	private int hintsUsed;

	@Column(name = "duration_ms", nullable = false)
	private int durationMs;

	@Column(name = "reviewed_at", nullable = false)
	private Instant reviewedAt;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "fsrs_snapshot", nullable = false, columnDefinition = "jsonb")
	private FsrsSnapshot fsrsSnapshot;

	protected ReviewEntity() {
	}

	public ReviewEntity(
			UUID id,
			LearningCardEntity learningCard,
			FsrsRating rating,
			String submittedMoveUci,
			boolean wasAccepted,
			int hintsUsed,
			int durationMs,
			Instant reviewedAt,
			FsrsSnapshot fsrsSnapshot) {
		this.id = id;
		this.learningCard = learningCard;
		this.rating = rating;
		this.submittedMoveUci = submittedMoveUci;
		this.wasAccepted = wasAccepted;
		this.hintsUsed = hintsUsed;
		this.durationMs = durationMs;
		this.reviewedAt = reviewedAt;
		this.fsrsSnapshot = fsrsSnapshot;
	}

	public UUID getId() {
		return id;
	}

	public LearningCardEntity getLearningCard() {
		return learningCard;
	}

	public FsrsRating getRating() {
		return rating;
	}

	public String getSubmittedMoveUci() {
		return submittedMoveUci;
	}

	public boolean isWasAccepted() {
		return wasAccepted;
	}

	public int getHintsUsed() {
		return hintsUsed;
	}

	public int getDurationMs() {
		return durationMs;
	}

	public Instant getReviewedAt() {
		return reviewedAt;
	}

	public FsrsSnapshot getFsrsSnapshot() {
		return fsrsSnapshot;
	}
}