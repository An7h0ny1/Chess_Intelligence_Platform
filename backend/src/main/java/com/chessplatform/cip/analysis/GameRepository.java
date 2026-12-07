package com.chessplatform.cip.analysis;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GameRepository extends JpaRepository<GameEntity, UUID> {
	Optional<GameEntity> findByUserIdAndImportHash(UUID userId, String importHash);
	Optional<GameEntity> findByIdAndUserId(UUID id, UUID userId);
	List<GameEntity> findAllByUserIdOrderByCreatedAtDesc(UUID userId);
}