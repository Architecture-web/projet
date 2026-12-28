package com.skillquest.sandbox.repository;

import com.skillquest.sandbox.domain.ExecutionResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ExecutionResultRepository extends JpaRepository<ExecutionResult, UUID> {

    List<ExecutionResult> findBySubmissionId(UUID submissionId);
}
