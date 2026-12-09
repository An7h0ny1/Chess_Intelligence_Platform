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

import java.util.UUID;

@Entity
@Table(name = "exercise_accepted_move")
public class ExerciseAcceptedMoveEntity {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "exercise_id", nullable = false)
	private TrainingExerciseEntity exercise;

	@Column(name = "move_uci", nullable = false, length = 5)
	private String moveUci;

	@Column(name = "move_san", nullable = false, length = 16)
	private String moveSan;

	@Enumerated(EnumType.STRING)
	@Column(name = "acceptance_type", nullable = false, length = 20)
	private AcceptanceType acceptanceType;

	@Column(columnDefinition = "text")
	private String explanation;

	protected ExerciseAcceptedMoveEntity() {
	}

	public ExerciseAcceptedMoveEntity(
			UUID id,
			TrainingExerciseEntity exercise,
			String moveUci,
			String moveSan,
			AcceptanceType acceptanceType,
			String explanation) {
		this.id = id;
		this.exercise = exercise;
		this.moveUci = moveUci;
		this.moveSan = moveSan;
		this.acceptanceType = acceptanceType;
		this.explanation = explanation;
	}

	public UUID getId() {
		return id;
	}

	public TrainingExerciseEntity getExercise() {
		return exercise;
	}

	public String getMoveUci() {
		return moveUci;
	}

	public String getMoveSan() {
		return moveSan;
	}

	public AcceptanceType getAcceptanceType() {
		return acceptanceType;
	}

	public String getExplanation() {
		return explanation;
	}

	public AcceptedMove toDto() {
		return new AcceptedMove(moveUci, moveSan, acceptanceType.name(), explanation);
	}
	public void setAcceptanceType(AcceptanceType acceptanceType) {
		this.acceptanceType = acceptanceType;
	}

	public void setExplanation(String explanation) {
		this.explanation = explanation;
	}
}