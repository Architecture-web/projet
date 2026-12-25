package com.skillquest.gamification.repository;

import java.util.Optional;
import java.util.UUID;

import com.skillquest.gamification.domain.QuizSession;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizSessionRepository extends JpaRepository<QuizSession, UUID> {

    Optional<QuizSession> findByUserIdAndQuizId(UUID userId, UUID quizId);
}
