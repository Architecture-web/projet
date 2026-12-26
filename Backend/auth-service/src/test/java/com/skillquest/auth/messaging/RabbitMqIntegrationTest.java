package com.skillquest.auth.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.auth.client.GamificationClient;
import com.skillquest.auth.config.RabbitConfig;
import com.skillquest.auth.dto.RegisterRequest;
import com.skillquest.auth.event.TokenRevokedEvent;
import com.skillquest.auth.model.User;
import com.skillquest.auth.repository.UserRepository;
import com.skillquest.auth.service.AuthService;
import com.skillquest.auth.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Échanges avec un vrai broker. Utiliser un RabbitMQ réservé aux tests, sinon le service lancé en local
 * consommerait les mêmes messages : RABBITMQ_TEST_URI=amqp://guest:guest@localhost:5673 mvn test
 */
@SpringBootTest(properties = {
    "spring.rabbitmq.addresses=${RABBITMQ_TEST_URI}",
    "spring.rabbitmq.listener.simple.auto-startup=true",
    "spring.datasource.url=jdbc:h2:mem:auth-rabbit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "RABBITMQ_TEST_URI", matches = "amqp.*")
class RabbitMqIntegrationTest {

    @Autowired RabbitTemplate rabbit;
    @Autowired AmqpAdmin admin;
    @Autowired AuthService authService;
    @Autowired EventBusManager events;
    @Autowired UserRepository users;
    @Autowired ObjectMapper json;
    @MockBean EmailService emails;
    @MockBean GamificationClient gamification;

    @BeforeEach
    void emptyDeadLetters() {
        admin.purgeQueue(RabbitConfig.DEAD_LETTER_QUEUE);
    }

    @Test
    void signUpPublishesUserRegistered() throws Exception {
        String probe = listenTo(RabbitConfig.USER_REGISTERED_KEY);
        String email = register();

        JsonNode event = read(probe);
        assertThat(event.get("eventType").asText()).isEqualTo("USER_REGISTERED");
        assertThat(event.get("email").asText()).isEqualTo(email);
        assertThat(event.get("role").asText()).isEqualTo("ROLE_STUDENT");
        waitFor(() -> users.findByEmail(email).orElseThrow().getRegistrationPublished());
    }

    @Test
    void revokedTokensAreAnnounced() throws Exception {
        String probe = listenTo(RabbitConfig.TOKEN_REVOKED_KEY);
        assertThat(events.publishTokenRevoked(new TokenRevokedEvent("jti-1", Instant.parse("2030-01-01T00:00:00Z")))).isTrue();

        JsonNode event = read(probe);
        assertThat(event.get("jti").asText()).isEqualTo("jti-1");
        assertThat(event.get("expiresAt").asText()).isEqualTo("2030-01-01T00:00:00Z");
    }

    @Test
    void abuseReportsAreConsumedAndDuplicatesIgnored() {
        User user = users.findByEmail(register()).orElseThrow();
        report(user.getId(), "a");
        report(user.getId(), "a");
        report(user.getId(), "b");
        report(user.getId(), "c");
        waitFor(() -> users.findById(user.getId()).orElseThrow().getReportCount() == 3);
        assertThat(users.findById(user.getId()).orElseThrow().getIsActive()).isFalse();
    }

    @Test
    void unusableMessagesGoToTheDeadLetterQueue() {
        publish("{\"reason\":\"sans cible\"}");
        publish("pas du json");
        waitFor(() -> admin.getQueueInfo(RabbitConfig.DEAD_LETTER_QUEUE).getMessageCount() == 2);
    }

    private String register() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("r" + UUID.randomUUID() + "@esprit.tn");
        request.setPassword("MotDePasse1!");
        request.setFirstName("Lina");
        request.setLastName("Ben");
        authService.register(request);
        return request.getEmail();
    }

    private String listenTo(String routingKey) {
        Queue queue = new Queue("test." + UUID.randomUUID(), false, false, true);
        admin.declareQueue(queue);
        admin.declareBinding(new Binding(queue.getName(), Binding.DestinationType.QUEUE, RabbitConfig.EXCHANGE, routingKey, null));
        return queue.getName();
    }

    private JsonNode read(String queue) throws Exception {
        Message message = rabbit.receive(queue, 5000);
        assertThat(message).isNotNull();
        return json.readTree(message.getBody());
    }

    private void report(UUID target, String reporter) {
        publish("{\"targetUserId\":\"" + target + "\",\"reporterId\":\"" + reporter + "\",\"reason\":\"Spam\"}");
    }

    private void publish(String body) {
        rabbit.send(RabbitConfig.EXCHANGE, RabbitConfig.ABUSE_KEY, MessageBuilder
            .withBody(body.getBytes(StandardCharsets.UTF_8)).setContentType(MessageProperties.CONTENT_TYPE_JSON).build());
    }

    private static void waitFor(BooleanSupplier condition) {
        long end = System.currentTimeMillis() + 8000;
        while (!condition.getAsBoolean()) {
            assertThat(System.currentTimeMillis()).as("délai dépassé").isLessThan(end);
            try {
                Thread.sleep(50);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
