package com.chessplatform.cip.repertoire;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PositionRepository extends JpaRepository<PositionEntity, UUID> {
	Optional<PositionEntity> findByPositionKey(String positionKey);
}