package com.skillquest.notification.domain;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Historique persistant d'une alerte adressée à un utilisateur (lue / non lue). */
@Document(collection = "notifications")
public class UserNotification {

    @Id
    private String id;

    @Indexed
    private String recipientUserId;

    /** Identifiant de l'événement RabbitMQ à l'origine de l'alerte : évite de traiter deux fois le même événement. */
    @Indexed(unique = true)
    private String sourceEventId;

    private String type;
    private String title;
    private String message;
    private boolean read;
    private Instant createdAt;

    protected UserNotification() {
    }

    public UserNotification(UUID recipientUserId, String sourceEventId, String type, String title, String message,
                            Instant createdAt) {
        this.recipientUserId = recipientUserId.toString();
        this.sourceEventId = sourceEventId;
        this.type = type;
        this.title = title;
        this.message = message;
        this.read = false;
        this.createdAt = createdAt;
    }

    public void markRead() {
        this.read = true;
    }

    public String getId() {
        return id;
    }

    public String getRecipientUserId() {
        return recipientUserId;
    }

    public String getSourceEventId() {
        return sourceEventId;
    }

    public String getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public boolean isRead() {
        return read;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
