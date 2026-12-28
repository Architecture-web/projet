package com.skillquest.mentorship.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.skillquest.mentorship.domain.MentorProfile;
import com.skillquest.mentorship.domain.MentorStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MentorProfileRepository extends JpaRepository<MentorProfile, UUID> {

    Optional<MentorProfile> findByUserId(String userId);

    boolean existsByUserId(String userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MentorProfile m where m.userId = :userId")
    Optional<MentorProfile> findByUserIdForUpdate(@Param("userId") String userId);

    List<MentorProfile> findByStatusOrderByAverageRatingDescCompletedSessionsCountDesc(MentorStatus status);

    List<MentorProfile> findAllByOrderByAverageRatingDescCommunityReputationScoreDesc();
}
