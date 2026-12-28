package com.skillquest.sandbox.repository;

import com.skillquest.sandbox.domain.CodeSubmission;
import com.skillquest.sandbox.domain.SubmissionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CodeSubmissionRepository extends JpaRepository<CodeSubmission, UUID> {

    List<CodeSubmission> findByUserIdOrderBySubmittedAtDesc(String userId);

    List<CodeSubmission> findByUserIdAndExerciseIdOrderBySubmittedAtDesc(String userId, String exerciseId);

    List<CodeSubmission> findByExerciseId(String exerciseId);

    /** Tentatives utilisees : les soumissions en ERROR (panne de Docker) ne comptent pas. */
    long countByUserIdAndExerciseIdAndStatusNot(String userId, String exerciseId, SubmissionStatus status);

    /** Derniere soumission : pour le delai minimum entre deux soumissions. */
    Optional<CodeSubmission> findFirstByUserIdAndExerciseIdOrderBySubmittedAtDesc(String userId, String exerciseId);
}
