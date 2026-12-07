package com.chessplatform.cip.training;

import com.chessplatform.cip.repertoire.RepertoireNodeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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

	@Column(nullable = false, columnDefinition = "text")
	private String fen;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "accepted_moves", nullable = false, columnDefinition = "jsonb")
	private List<AcceptedMove> acceptedMoves;

	@Column(columnDefinition = "text")
	private String explanation;

	@Column(name = "is_archived", nullable = false)
	private boolean archived;

	protected TrainingExerciseEntity() {
	}

	public TrainingExerciseEntity(
			UUID id,
			RepertoireNodeEntity repertoireNode,
			String fen,
			List<AcceptedMove> acceptedMoves,
			String explanation,
			boolean archived) {
		this.id = id;
		this.repertoireNode = repertoireNode;
		this.fen = fen;
		this.acceptedMoves = acceptedMoves;
		this.explanation = explanation;
		this.archived = archived;
	}

	public UUID getId() {
		return id;
	}

	public RepertoireNodeEntity getRepertoireNode() {
		return repertoireNode;
	}

	public String getFen() {
		return fen;
	}

	public List<AcceptedMove> getAcceptedMoves() {
		return acceptedMoves;
	}

	public String getExplanation() {
		return explanation;
	}

	public boolean isArchived() {
		return archived;
	}
}