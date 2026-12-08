package com.chessplatform.cip.training;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExerciseAcceptedMoveRepository extends JpaRepository<ExerciseAcceptedMoveEntity, UUID> {
}