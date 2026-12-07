package com.chessplatform.cip.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "app_user")
public class AppUserEntity {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 100)
	private String username;

	@Column(name = "is_demo", nullable = false)
	private boolean demo;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected AppUserEntity() {
	}

	public AppUserEntity(UUID id, String username, boolean demo, Instant createdAt) {
		this.id = id;
		this.username = username;
		this.demo = demo;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public String getUsername() {
		return username;
	}

	public boolean isDemo() {
		return demo;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}