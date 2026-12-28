package com.skillquest.mentorship.repository;

import java.util.List;
import java.util.UUID;

import com.skillquest.mentorship.domain.MentorshipSession;
import com.skillquest.mentorship.domain.SessionStatus;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MentorshipSessionRepository extends JpaRepository<MentorshipSession, UUID> {

    List<MentorshipSession> findByMentorUserIdOrderByScheduledAtDesc(String mentorUserId);

    List<MentorshipSession> findByMenteeUserIdOrderByScheduledAtDesc(String menteeUserId);

    List<MentorshipSession> findByStatusOrderByScheduledAtDesc(SessionStatus status);

    List<MentorshipSession> findAllByOrderByScheduledAtDesc();
}
