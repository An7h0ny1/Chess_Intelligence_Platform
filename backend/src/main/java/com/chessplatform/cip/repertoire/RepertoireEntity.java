package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.identity.AppUserEntity;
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
@Table(name = "repertoire")
public class RepertoireEntity {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 150)
	private String name;

	@Column(columnDefinition = "text")
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(name = "player_side", nullable = false, length = 10)
	private PlayerSide playerSide;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "owner_user_id")
	private AppUserEntity ownerUser;

	@Column(name = "course_id")
	private UUID courseId;

	@Column(name = "content_version", nullable = false)
	private int contentVersion;

	@Column(name = "is_archived", nullable = false)
	private boolean archived;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected RepertoireEntity() {
	}

	public RepertoireEntity(
			UUID id,
			String name,
			String description,
			PlayerSide playerSide,
			AppUserEntity ownerUser,
			UUID courseId,
			int contentVersion,
			boolean archived,
			Instant createdAt) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.playerSide = playerSide;
		this.ownerUser = ownerUser;
		this.courseId = courseId;
		this.contentVersion = contentVersion;
		this.archived = archived;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public PlayerSide getPlayerSide() {
		return playerSide;
	}

	public AppUserEntity getOwnerUser() {
		return ownerUser;
	}

	public UUID getCourseId() {
		return courseId;
	}

	public int getContentVersion() {
		return contentVersion;
	}

	public boolean isArchived() {
		return archived;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void incrementContentVersion() {
		this.contentVersion = this.contentVersion + 1;
	}
}