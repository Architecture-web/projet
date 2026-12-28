package com.skillquest.community.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code community.resource.shared})
 * lorsqu'une nouvelle fiche/ressource est partagée dans un groupe d'étude.
 */
public record GroupResourceSharedEvent(
        String eventId,
        String eventType,
        String resourceId,
        String groupId,
        String groupName,
        String authorId,
        String title,
        Instant timestamp) {

    public static GroupResourceSharedEvent create(String resourceId, String groupId,
                                                  String groupName, String authorId, String title) {
        return new GroupResourceSharedEvent(
                "evt_res_" + UUID.randomUUID().toString().substring(0, 8),
                "GROUP_RESOURCE_SHARED",
                resourceId,
                groupId,
                groupName,
                authorId,
                title,
                Instant.now());
    }
}
