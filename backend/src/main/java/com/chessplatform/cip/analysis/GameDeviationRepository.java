package com.chessplatform.cip.analysis;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GameDeviationRepository extends JpaRepository<GameDeviationEntity, UUID> {
	Optional<GameDeviationEntity> findByGameId(UUID gameId);
	long countByGameUserIdAndRepertoireNodeId(UUID userId, UUID repertoireNodeId);
}