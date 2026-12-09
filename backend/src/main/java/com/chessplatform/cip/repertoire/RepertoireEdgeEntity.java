package com.chessplatform.cip.repertoire;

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

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "repertoire_edge")
public class RepertoireEdgeEntity {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "from_node_id", nullable = false)
	private RepertoireNodeEntity fromNode;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "to_node_id", nullable = false)
	private RepertoireNodeEntity toNode;

	@Column(name = "move_uci", nullable = false, length = 5)
	private String moveUci;

	@Column(name = "move_san", nullable = false, length = 16)
	private String moveSan;

	@Enumerated(EnumType.STRING)
	@Column(name = "move_role", nullable = false, length = 20)
	private MoveRole moveRole;

	@Column(nullable = false)
	private int priority;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private List<String> nags;

	@Column(name = "is_archived", nullable = false)
	private boolean archived;

	@Column(columnDefinition = "text")
	private String explanation;

	protected RepertoireEdgeEntity() {
	}

	public RepertoireEdgeEntity(
			UUID id,
			RepertoireNodeEntity fromNode,
			RepertoireNodeEntity toNode,
			String moveUci,
			String moveSan,
			MoveRole moveRole,
			int priority,
			List<String> nags,
			boolean archived,
			String explanation) {
		this.id = id;
		this.fromNode = fromNode;
		this.toNode = toNode;
		this.moveUci = moveUci;
		this.moveSan = moveSan;
		this.moveRole = moveRole;
		this.priority = priority;
		this.nags = nags;
		this.archived = archived;
		this.explanation = explanation;
	}

	public UUID getId() {
		return id;
	}

	public RepertoireNodeEntity getFromNode() {
		return fromNode;
	}

	public RepertoireNodeEntity getToNode() {
		return toNode;
	}

	public String getMoveUci() {
		return moveUci;
	}

	public String getMoveSan() {
		return moveSan;
	}

	public MoveRole getMoveRole() {
		return moveRole;
	}

	public int getPriority() {
		return priority;
	}

	public List<String> getNags() {
		return nags;
	}

	public boolean isArchived() {
		return archived;
	}

	public String getExplanation() {
		return explanation;
	}

	public void updateMetadata(MoveRole moveRole, int priority, List<String> nags, String explanation) {
		this.moveRole = moveRole;
		this.priority = priority;
		this.nags = nags;
		this.explanation = explanation;
		this.archived = false;
	}

	public void setArchived(boolean archived) {
		this.archived = archived;
	}
}