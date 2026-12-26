package com.skillquest.auth.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Un signalement reçu de community-service. Une même personne ne compte qu'une fois par cible. */
@Entity
@Table(name = "abuse_reports", uniqueConstraints = @UniqueConstraint(columnNames = {"target_user_id", "reporter_id"}))
public class AbuseReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "target_user_id", nullable = false)
    private UUID targetUserId;

    @Column(name = "reporter_id", nullable = false, length = 64)
    private String reporterId;

    @Column(length = 500)
    private String reason;

    @Column(nullable = false)
    private Instant receivedAt = Instant.now();

    protected AbuseReport() {}

    public AbuseReport(UUID targetUserId, String reporterId, String reason) {
        this.targetUserId = targetUserId;
        this.reporterId = reporterId;
        this.reason = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
    }
}
