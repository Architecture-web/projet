package com.skillquest.sandbox.repository;

import com.skillquest.sandbox.domain.TestCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TestCaseRepository extends JpaRepository<TestCase, UUID> {

    List<TestCase> findByExerciseId(String exerciseId);

    List<TestCase> findByExerciseIdAndIsHidden(String exerciseId, Boolean isHidden);
}
