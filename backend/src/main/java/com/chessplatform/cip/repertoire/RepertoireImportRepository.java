package com.chessplatform.cip.repertoire;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RepertoireImportRepository extends JpaRepository<RepertoireImportEntity, UUID> {
}