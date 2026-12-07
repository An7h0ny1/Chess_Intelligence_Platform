package com.chessplatform.cip.training;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TrainingExerciseRepository extends JpaRepository<TrainingExerciseEntity, UUID> {
	Optional<TrainingExerciseEntity> findByRepertoireNodeId(UUID repertoireNodeId);
}