package com.skillquest.notification.repository;

import java.util.List;
import java.util.Optional;

import com.skillquest.notification.domain.UserNotification;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface NotificationRepository extends MongoRepository<UserNotification, String> {

    List<UserNotification> findTop50ByRecipientUserIdOrderByCreatedAtDesc(String recipientUserId);

    Optional<UserNotification> findByIdAndRecipientUserId(String id, String recipientUserId);

    boolean existsBySourceEventId(String sourceEventId);
}
