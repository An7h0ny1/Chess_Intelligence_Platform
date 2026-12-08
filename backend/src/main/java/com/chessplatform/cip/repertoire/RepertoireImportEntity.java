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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "repertoire_import")
public class RepertoireImportEntity {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "repertoire_id", nullable = false)
	private RepertoireEntity repertoire;

	@Column(length = 255)
	private String filename;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ImportMode mode;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ImportStatus status;

	@Column(name = "nodes_created", nullable = false)
	private int nodesCreated;

	@Column(name = "edges_created", nullable = false)
	private int edgesCreated;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private List<String> warnings;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private List<String> errors;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected RepertoireImportEntity() {
	}

	public RepertoireImportEntity(
			UUID id,
			RepertoireEntity repertoire,
			String filename,
			ImportMode mode,
			ImportStatus status,
			int nodesCreated,
			int edgesCreated,
			List<String> warnings,
			List<String> errors,
			Instant createdAt) {
		this.id = id;
		this.repertoire = repertoire;
		this.filename = filename;
		this.mode = mode;
		this.status = status;
		this.nodesCreated = nodesCreated;
		this.edgesCreated = edgesCreated;
		this.warnings = warnings;
		this.errors = errors;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public RepertoireEntity getRepertoire() {
		return repertoire;
	}

	public String getFilename() {
		return filename;
	}

	public ImportMode getMode() {
		return mode;
	}

	public ImportStatus getStatus() {
		return status;
	}

	public int getNodesCreated() {
		return nodesCreated;
	}

	public int getEdgesCreated() {
		return edgesCreated;
	}

	public List<String> getWarnings() {
		return warnings;
	}

	public List<String> getErrors() {
		return errors;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}