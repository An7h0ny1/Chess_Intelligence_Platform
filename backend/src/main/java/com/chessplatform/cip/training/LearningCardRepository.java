package com.chessplatform.cip.training;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LearningCardRepository extends JpaRepository<LearningCardEntity, UUID> {

	Optional<LearningCardEntity> findByUserIdAndExerciseId(UUID userId, UUID exerciseId);

	Optional<LearningCardEntity> findByUserIdAndExerciseRepertoireNodeId(UUID userId, UUID repertoireNodeId);

	@Query("""
			SELECT c FROM LearningCardEntity c
			JOIN FETCH c.exercise e
			JOIN FETCH e.repertoireNode n
			JOIN FETCH n.repertoire r
			WHERE c.user.id = :userId
			  AND e.archived = false
			  AND c.dueAt <= :now
			ORDER BY c.priorityBoost DESC, c.dueAt ASC
			""")
	List<LearningCardEntity> findDueQueue(@Param("userId") UUID userId, @Param("now") Instant now);

	long countByUserId(UUID userId);

	@Query("""
			SELECT c FROM LearningCardEntity c
			JOIN FETCH c.exercise e
			WHERE c.user.id = :userId
			  AND e.archived = false
			  AND c.dueAt > :now
			ORDER BY c.dueAt ASC
			""")
	List<LearningCardEntity> findUpcomingCards(@Param("userId") UUID userId, @Param("now") Instant now);
}