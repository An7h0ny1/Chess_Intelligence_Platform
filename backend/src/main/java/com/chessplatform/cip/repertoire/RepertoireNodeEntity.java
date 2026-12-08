package com.chessplatform.cip.repertoire;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "repertoire_node")
public class RepertoireNodeEntity {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "repertoire_id", nullable = false)
	private RepertoireEntity repertoire;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "position_id", nullable = false)
	private PositionEntity position;

	@Column(name = "position_key", nullable = false, length = 120)
	private String positionKey;

	@Column(name = "canonical_fen", nullable = false, columnDefinition = "text")
	private String canonicalFen;

	@Column(name = "is_user_turn", nullable = false)
	private boolean userTurn;

	@Column(length = 200)
	private String title;

	@Column(columnDefinition = "text")
	private String explanation;

	@Column(name = "learning_objective", columnDefinition = "text")
	private String learningObjective;

	@Column(name = "is_root", nullable = false)
	private boolean root;

	protected RepertoireNodeEntity() {
	}

	public RepertoireNodeEntity(
			UUID id,
			RepertoireEntity repertoire,
			PositionEntity position,
			String positionKey,
			String canonicalFen,
			boolean userTurn,
			String title,
			String explanation,
			String learningObjective,
			boolean root) {
		this.id = id;
		this.repertoire = repertoire;
		this.position = position;
		this.positionKey = positionKey;
		this.canonicalFen = canonicalFen;
		this.userTurn = userTurn;
		this.title = title;
		this.explanation = explanation;
		this.learningObjective = learningObjective;
		this.root = root;
	}

	public UUID getId() {
		return id;
	}

	public RepertoireEntity getRepertoire() {
		return repertoire;
	}

	public PositionEntity getPosition() {
		return position;
	}

	public String getPositionKey() {
		return positionKey;
	}

	public String getCanonicalFen() {
		return canonicalFen;
	}

	public boolean isUserTurn() {
		return userTurn;
	}

	public String getTitle() {
		return title;
	}

	public String getExplanation() {
		return explanation;
	}

	public String getLearningObjective() {
		return learningObjective;
	}

	public boolean isRoot() {
		return root;
	}

	public void setExplanation(String explanation) {
		this.explanation = explanation;
	}
}