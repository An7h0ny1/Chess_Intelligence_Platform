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

	@Column(name = "position_key", nullable = false, length = 120)
	private String positionKey;

	@Column(name = "canonical_fen", nullable = false, columnDefinition = "text")
	private String canonicalFen;

	@Column(name = "is_user_turn", nullable = false)
	private boolean userTurn;

	protected RepertoireNodeEntity() {
	}

	public RepertoireNodeEntity(
			UUID id,
			RepertoireEntity repertoire,
			String positionKey,
			String canonicalFen,
			boolean userTurn) {
		this.id = id;
		this.repertoire = repertoire;
		this.positionKey = positionKey;
		this.canonicalFen = canonicalFen;
		this.userTurn = userTurn;
	}

	public UUID getId() {
		return id;
	}

	public RepertoireEntity getRepertoire() {
		return repertoire;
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
}