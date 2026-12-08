package com.chessplatform.cip.repertoire;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "position")
public class PositionEntity {

	@Id
	private UUID id;

	@Column(name = "position_key", nullable = false, unique = true, length = 120)
	private String positionKey;

	@Column(name = "canonical_fen", nullable = false, columnDefinition = "text")
	private String canonicalFen;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected PositionEntity() {
	}

	public PositionEntity(UUID id, String positionKey, String canonicalFen, Instant createdAt) {
		this.id = id;
		this.positionKey = positionKey;
		this.canonicalFen = canonicalFen;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public String getPositionKey() {
		return positionKey;
	}

	public String getCanonicalFen() {
		return canonicalFen;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}