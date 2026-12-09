package com.chessplatform.cip.training;

import com.chessplatform.cip.repertoire.PositionEntity;
import com.chessplatform.cip.repertoire.RepertoireNodeEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "training_exercise")
public class TrainingExerciseEntity {

	@Id
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "repertoire_node_id", nullable = false, unique = true)
	private RepertoireNodeEntity repertoireNode;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "position_id", nullable = false)
	private PositionEntity position;

	@Column(nullable = false, columnDefinition = "text")
	private String fen;

	@Enumerated(EnumType.STRING)
	@Column(name = "source_type", nullable = false, length = 30)
	private ExerciseSourceType sourceType;

	@Enumerated(EnumType.STRING)
	@Column(name = "exercise_type", nullable = false, length = 40)
	private ExerciseType exerciseType;

	@Column(nullable = false)
	private int difficulty;

	@OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<ExerciseAcceptedMoveEntity> acceptedMoves = new ArrayList<>();

	@Column(columnDefinition = "text")
	private String explanation;

	@Column(name = "is_archived", nullable = false)
	private boolean archived;

	protected TrainingExerciseEntity() {
	}

	public TrainingExerciseEntity(
			UUID id,
			RepertoireNodeEntity repertoireNode,
			PositionEntity position,
			String fen,
			ExerciseSourceType sourceType,
			ExerciseType exerciseType,
			int difficulty,
			String explanation,
			boolean archived) {
		this.id = id;
		this.repertoireNode = repertoireNode;
		this.position = position;
		this.fen = fen;
		this.sourceType = sourceType;
		this.exerciseType = exerciseType;
		this.difficulty = difficulty;
		this.explanation = explanation;
		this.archived = archived;
	}

	public UUID getId() {
		return id;
	}

	public RepertoireNodeEntity getRepertoireNode() {
		return repertoireNode;
	}

	public PositionEntity getPosition() {
		return position;
	}

	public String getFen() {
		return fen;
	}

	public ExerciseSourceType getSourceType() {
		return sourceType;
	}

	public ExerciseType getExerciseType() {
		return exerciseType;
	}

	public int getDifficulty() {
		return difficulty;
	}

	public List<ExerciseAcceptedMoveEntity> getAcceptedMoveEntities() {
		return acceptedMoves;
	}

	public List<AcceptedMove> getAcceptedMoves() {
		return acceptedMoves.stream()
				.sorted(Comparator
						.comparing((ExerciseAcceptedMoveEntity m) -> m.getAcceptanceType() == AcceptanceType.PRIMARY ? 0 : 1)
						.thenComparing(ExerciseAcceptedMoveEntity::getMoveSan))
				.map(ExerciseAcceptedMoveEntity::toDto)
				.toList();
	}

	public void addAcceptedMove(ExerciseAcceptedMoveEntity move) {
		this.acceptedMoves.add(move);
	}

	public String getExplanation() {
		return explanation;
	}

	public boolean isArchived() {
		return archived;
	}

	public void setArchived(boolean archived) {
		this.archived = archived;
	}
	
	public void setExplanation(String explanation) {
		this.explanation = explanation;
	}
}