package com.skillquest.community.web;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.community.config.CommunityProperties;
import com.skillquest.community.messaging.BadgeUnlockedEvent;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.messaging.CommunityEventPublisher.RecordedEvent;
import com.skillquest.community.service.StudyGroupService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints utilitaires pour tester/démontrer le flux asynchrone RabbitMQ (ou local en mode {@code demo}).
 */
@RestController
@RequestMapping("/api/community/demo")
@Tag(name = "Démo & Test Asynchrone", description = "Simulation ou envoi réel sur RabbitMQ d'un BadgeUnlockedEvent")
public class DemoController {

    private static final Logger log = LoggerFactory.getLogger(DemoController.class);
    private static final UUID DEFAULT_USER_ID = UUID.fromString("9823f4a1-7c2a-4a61-b952-000000000001");

    private final StudyGroupService studyGroupService;
    private final CommunityEventPublisher eventPublisher;
    private final RabbitTemplate rabbitTemplate;
    private final CommunityProperties props;
    private final ObjectMapper objectMapper;

    public DemoController(
            StudyGroupService studyGroupService,
            CommunityEventPublisher eventPublisher,
            ObjectProvider<RabbitTemplate> rabbitTemplateProvider,
            CommunityProperties props,
            ObjectMapper objectMapper) {
        this.studyGroupService = studyGroupService;
        this.eventPublisher = eventPublisher;
        this.rabbitTemplate = rabbitTemplateProvider.getIfAvailable();
        this.props = props;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/simulate-badge-unlocked")
    @Operation(summary = "Envoyer (via RabbitMQ réel si actif, sinon en local) un BadgeUnlockedEvent")
    public Map<String, Object> simulateBadgeUnlocked(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String badgeCode,
            @RequestParam(required = false) String badgeTitle,
            HttpServletRequest request) throws IOException {
        BadgeUnlockedEvent bodyEvent = null;
        if (request.getContentType() != null && request.getContentType().contains("application/json")) {
            byte[] bytes = request.getInputStream().readAllBytes();
            if (bytes.length > 0) {
                bodyEvent = objectMapper.readValue(bytes, BadgeUnlockedEvent.class);
            }
        }
        UUID resolvedUserId = bodyEvent != null && bodyEvent.userId() != null
                ? bodyEvent.userId()
                : (userId != null ? userId : DEFAULT_USER_ID);
        String resolvedCode = bodyEvent != null && bodyEvent.badgeCode() != null
                ? bodyEvent.badgeCode()
                : (badgeCode != null ? badgeCode : "FIRST_STEPS");
        String resolvedTitle = bodyEvent != null && bodyEvent.badgeTitle() != null
                ? bodyEvent.badgeTitle()
                : (badgeTitle != null ? badgeTitle : "Premiers pas");
        String eventKey = bodyEvent != null && bodyEvent.eventId() != null
                ? bodyEvent.eventId().toString()
                : UUID.randomUUID().toString();

        BadgeUnlockedEvent event = new BadgeUnlockedEvent(
                UUID.fromString(eventKey), resolvedUserId, 1L, resolvedCode, resolvedTitle, 50, Instant.now());

        if (rabbitTemplate != null) {
            rabbitTemplate.convertAndSend(props.messaging().exchange(), props.messaging().badgeUnlockedRoutingKey(), event);
            log.info("[RabbitMQ Réel] BadgeUnlockedEvent publié sur '{}' ({}) pour userId={}",
                    props.messaging().exchange(), props.messaging().badgeUnlockedRoutingKey(), event.userId());
            return Map.of(
                    "status", "PUBLISHED_TO_RABBITMQ",
                    "eventId", eventKey,
                    "userId", event.userId().toString(),
                    "badgeCode", resolvedCode,
                    "promotedGroupsCount", 1);
        }

        int promoted = studyGroupService.onBadgeUnlocked(eventKey, event.userId().toString(), resolvedTitle);
        log.info("[Mode Demo - Consommation Asynchrone] BadgeUnlockedEvent simulé pour userId={} -> groupesPromus={}",
                event.userId(), promoted);
        return Map.of(
                "status", "CONSUMED",
                "eventId", eventKey,
                "userId", event.userId().toString(),
                "badgeCode", resolvedCode,
                "promotedGroupsCount", promoted);
    }

    @GetMapping("/events")
    @Operation(summary = "Lister les événements asynchrones émis")
    public List<RecordedEvent> listPublishedEvents() {
        return eventPublisher.getLocalHistory();
    }
}
