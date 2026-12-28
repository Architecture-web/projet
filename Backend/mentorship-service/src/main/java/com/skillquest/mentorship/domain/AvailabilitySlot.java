package com.skillquest.mentorship.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "availability_slots")
public class AvailabilitySlot {

    @Id
    private UUID id;

    @Column(name = "mentor_profile_id", nullable = false)
    private UUID mentorProfileId;

    @Column(name = "mentor_user_id", nullable = false, length = 128)
    private String mentorUserId;

    @Column(nullable = false, length = 200)
    private String topic;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SlotStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AvailabilitySlot() {
    }

    public AvailabilitySlot(UUID mentorProfileId, String mentorUserId, String topic, Instant startTime, Instant endTime) {
        this.id = UUID.randomUUID();
        this.mentorProfileId = mentorProfileId;
        this.mentorUserId = mentorUserId;
        this.topic = topic;
        this.startTime = startTime;
        this.endTime = endTime;
        this.status = SlotStatus.OPEN;
        this.createdAt = Instant.now();
    }

    public void markBooked() {
        this.status = SlotStatus.BOOKED;
    }

    public void reopen() {
        this.status = SlotStatus.OPEN;
    }

    public void cancel() {
        this.status = SlotStatus.CANCELLED;
    }

    public void update(String topic, Instant startTime, Instant endTime, SlotStatus status) {
        if (topic != null && !topic.isBlank()) {
            this.topic = topic.trim();
        }
        if (startTime != null) {
            this.startTime = startTime;
        }
        if (endTime != null) {
            this.endTime = endTime;
        }
        if (status != null) {
            this.status = status;
        }
    }

    public UUID getId() { return id; }
    public UUID getMentorProfileId() { return mentorProfileId; }
    public String getMentorUserId() { return mentorUserId; }
    public String getTopic() { return topic; }
    public Instant getStartTime() { return startTime; }
    public Instant getEndTime() { return endTime; }
    public SlotStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
