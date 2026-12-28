package com.skillquest.mentorship.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.skillquest.mentorship.domain.AvailabilitySlot;
import com.skillquest.mentorship.domain.SlotStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AvailabilitySlotRepository extends JpaRepository<AvailabilitySlot, UUID> {

    /**
     * Verrou pessimiste (SELECT ... FOR UPDATE) empêchant la double réservation concurrente d'un créneau.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AvailabilitySlot s where s.id = :id")
    Optional<AvailabilitySlot> findByIdForUpdate(@Param("id") UUID id);

    List<AvailabilitySlot> findByMentorUserIdOrderByStartTimeAsc(String mentorUserId);

    List<AvailabilitySlot> findByMentorUserIdAndStatusOrderByStartTimeAsc(String mentorUserId, SlotStatus status);

    List<AvailabilitySlot> findByStatusOrderByStartTimeAsc(SlotStatus status);
}
