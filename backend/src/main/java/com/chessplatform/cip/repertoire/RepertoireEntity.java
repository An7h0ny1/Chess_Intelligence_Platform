package com.chessplatform.cip.repertoire;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "repertoire")
public class RepertoireEntity {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 150)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(name = "player_side", nullable = false, length = 10)
	private PlayerSide playerSide;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected RepertoireEntity() {
	}

	public RepertoireEntity(UUID id, String name, PlayerSide playerSide, Instant createdAt) {
		this.id = id;
		this.name = name;
		this.playerSide = playerSide;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public PlayerSide getPlayerSide() {
		return playerSide;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}