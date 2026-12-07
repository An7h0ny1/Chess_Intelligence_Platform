package com.chessplatform.cip.analysis;

import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.repertoire.PlayerSide;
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
@Table(name = "game")
public class GameEntity {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private AppUserEntity user;

	@Enumerated(EnumType.STRING)
	@Column(name = "user_side", nullable = false, length = 10)
	private PlayerSide userSide;

	@Column(name = "white_player", nullable = false, length = 150)
	private String whitePlayer;

	@Column(name = "black_player", nullable = false, length = 150)
	private String blackPlayer;

	@Column(nullable = false, length = 20)
	private String result;

	@Column(name = "pgn_text", nullable = false, columnDefinition = "text")
	private String pgnText;

	@Column(name = "import_hash", nullable = false, length = 64)
	private String importHash;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected GameEntity() {
	}

	public GameEntity(
			UUID id,
			AppUserEntity user,
			PlayerSide userSide,
			String whitePlayer,
			String blackPlayer,
			String result,
			String pgnText,
			String importHash,
			Instant createdAt) {
		this.id = id;
		this.user = user;
		this.userSide = userSide;
		this.whitePlayer = whitePlayer;
		this.blackPlayer = blackPlayer;
		this.result = result;
		this.pgnText = pgnText;
		this.importHash = importHash;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public AppUserEntity getUser() {
		return user;
	}

	public PlayerSide getUserSide() {
		return userSide;
	}

	public String getWhitePlayer() {
		return whitePlayer;
	}

	public String getBlackPlayer() {
		return blackPlayer;
	}

	public String getResult() {
		return result;
	}

	public String getPgnText() {
		return pgnText;
	}

	public String getImportHash() {
		return importHash;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}