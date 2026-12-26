package com.skillquest.auth.repository;

import com.skillquest.auth.model.AbuseReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AbuseReportRepository extends JpaRepository<AbuseReport, Long> {
    boolean existsByTargetUserIdAndReporterId(UUID targetUserId, String reporterId);
}
