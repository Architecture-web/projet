package com.skillquest.auth.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.auth.client.GamificationClient;
import com.skillquest.auth.event.TokenRevokedEvent;
import com.skillquest.auth.event.UserReportedAbuseEvent;
import com.skillquest.auth.messaging.EventBusManager;
import com.skillquest.auth.model.User;
import com.skillquest.auth.repository.RefreshTokenRepository;
import com.skillquest.auth.repository.UserRepository;
import com.skillquest.auth.service.AccountSyncService;
import com.skillquest.auth.service.AuthService;
import com.skillquest.auth.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Parcours complets de l'API sur une base H2 ; e-mails, gamification-service et RabbitMQ sont simulés. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiTest {

    private static final String PASSWORD = "MotDePasse1!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired AuthService authService;
    @Autowired AccountSyncService sync;
    @MockBean EmailService emails;
    @MockBean GamificationClient gamification;
    @MockBean EventBusManager events;

    private String email;

    @BeforeEach
    void setUp() {
        email = "u" + UUID.randomUUID().toString().substring(0, 8) + "@esprit.tn";
        when(gamification.createPlayerProfile(any())).thenReturn(true);
        when(events.publishUserRegistered(any())).thenReturn(true);
    }

    @Test
    void signUpVerifyLogin() throws Exception {
        assertThat(register(email, "Lina").getStatus()).isEqualTo(201);
        assertThat(login(email, PASSWORD).getStatus()).isEqualTo(403);
        assertThat(login(email, "faux-mot-de-passe").getStatus()).isEqualTo(401);
        assertThat(confirm(email, lastCode()).getStatus()).isEqualTo(200);
        assertThat(login(email, PASSWORD).getStatus()).isEqualTo(200);
    }

    @Test
    void administratorRoleCannotBeChosen() throws Exception {
        assertThat(send(post("/api/auth/register"), registration(email, "Lina", "ROLE_ADMIN")).getStatus()).isEqualTo(403);
        assertThat(users.existsByEmail(email)).isFalse();
    }

    @Test
    void invalidInputGivesReadableMessagesWithoutTechnicalDetails() throws Exception {
        MockHttpServletResponse tooLong = register(email, "x".repeat(300));
        assertThat(tooLong.getStatus()).isEqualTo(400);
        assertThat(message(tooLong)).isEqualTo("Le prénom ne peut pas dépasser 80 caractères");
        MockHttpServletResponse broken = send(post("/api/auth/login"), "{oups");
        assertThat(broken.getStatus()).isEqualTo(400);
        assertThat(broken.getContentAsString()).doesNotContain("jackson", "SQL");
    }

    @Test
    void simultaneousSignUpsCreateOneAccountAndSendOneCode() throws Exception {
        List<Integer> statuses = inParallel(5, () -> register(email, "Lina").getStatus());
        assertThat(statuses).containsOnlyOnce(201).filteredOn(s -> s != 201).containsOnly(409);
        verify(emails).sendVerificationEmail(eq(email), anyString());
    }

    @Test
    void aRefreshTokenWorksOnceEvenWhenUsedSimultaneously() throws Exception {
        String refreshToken = session(email).get("refreshToken").asText();
        List<Integer> statuses = inParallel(5, () -> refresh(refreshToken));
        assertThat(statuses).containsOnlyOnce(200);
    }

    @Test
    void refreshTokensAreStoredHashed() throws Exception {
        String refreshToken = session(email).get("refreshToken").asText();
        assertThat(refreshTokens.findByToken(refreshToken)).isEmpty();
        assertThat(refresh(refreshToken)).isEqualTo(200);
    }

    @Test
    void logoutEndsTheSessionAndTellsTheOtherServices() throws Exception {
        JsonNode session = session(email);
        String access = session.get("accessToken").asText();
        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + access)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("refreshToken", session.get("refreshToken").asText()))));

        assertThat(refresh(session.get("refreshToken").asText())).isEqualTo(403);
        assertThat(summary(session.get("userId").asText(), "Authorization", "Bearer " + access).getStatus()).isEqualTo(401);
        ArgumentCaptor<TokenRevokedEvent> event = ArgumentCaptor.forClass(TokenRevokedEvent.class);
        verify(events, timeout(3000)).publishTokenRevoked(event.capture());
        assertThat(event.getValue().jti()).isNotBlank();
    }

    @Test
    void summaryNeedsAnIdentityAndHidesTheEmailFromOtherStudents() throws Exception {
        JsonNode owner = session(email);
        JsonNode other = session("autre-" + email);
        String id = owner.get("userId").asText();

        assertThat(summary(id, "X-Test", "rien").getStatus()).isEqualTo(401);
        assertThat(summary(id, "X-Internal-Key", "mauvaise-cle").getStatus()).isEqualTo(401);
        assertThat(summary(id, "X-Internal-Key", "skillquest-dev-internal-key").getContentAsString()).contains(email);
        assertThat(summary(id, "Authorization", "Bearer " + owner.get("accessToken").asText()).getContentAsString()).contains(email);
        MockHttpServletResponse seenByOther = summary(id, "Authorization", "Bearer " + other.get("accessToken").asText());
        assertThat(seenByOther.getStatus()).isEqualTo(200);
        assertThat(seenByOther.getContentAsString()).doesNotContain(email);
    }

    @Test
    void onlyKnownSitesMayCallTheApi() throws Exception {
        assertThat(preflight("http://localhost:8081")).isEqualTo("http://localhost:8081");
        assertThat(preflight("https://pirate.example")).isNull();
    }

    @Test
    void answersDoNotRevealWhetherAnAccountExists() throws Exception {
        session(email);
        assertThat(message(forgot(email))).isEqualTo(message(forgot("inconnu-" + email)));
        MockHttpServletResponse known = confirm(email, "000000");
        MockHttpServletResponse unknown = confirm("inconnu-" + email, "000000");
        assertThat(known.getStatus()).isEqualTo(400).isEqualTo(unknown.getStatus());
        assertThat(message(known)).isEqualTo(message(unknown));
    }

    @Test
    void aLockedAccountDoesNotBlockOthersOnTheSameNetwork() throws Exception {
        session(email);
        session("autre-" + email);
        for (int i = 0; i < 5; i++) {
            assertThat(login(email, "faux-mot-de-passe").getStatus()).isEqualTo(401);
        }
        assertThat(login(email, PASSWORD).getStatus()).isEqualTo(429);
        assertThat(login("autre-" + email, PASSWORD).getStatus()).isEqualTo(200);
    }

    @Test
    void resetCodeIsTiedToTheAccountAndClosesOldSessions() throws Exception {
        JsonNode session = session(email);
        forgot(email);
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emails).sendPasswordResetEmail(eq(email), code.capture());

        assertThat(reset("autre-" + email, code.getValue())).isEqualTo(400);
        assertThat(reset(email, code.getValue())).isEqualTo(200);
        assertThat(reset(email, code.getValue())).isEqualTo(400);
        assertThat(refresh(session.get("refreshToken").asText())).isEqualTo(403);
        assertThat(login(email, "NouveauMdp1!").getStatus()).isEqualTo(200);
    }

    @Test
    void resetCodesCannotBeGuessed() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(reset(email, "00000" + i)).isEqualTo(400);
        }
        assertThat(reset(email, "000009")).isEqualTo(429);
    }

    @Test
    void whatFailedDuringAnOutageIsRetried() throws Exception {
        when(gamification.createPlayerProfile(any())).thenReturn(false);
        when(events.publishUserRegistered(any())).thenReturn(false);
        assertThat(register(email, "Lina").getStatus()).isEqualTo(201);
        verify(events, timeout(3000)).publishUserRegistered(any());
        User user = users.findByEmail(email).orElseThrow();
        assertThat(user.getProfileSynced()).isFalse();
        assertThat(user.getRegistrationPublished()).isFalse();

        when(gamification.createPlayerProfile(any())).thenReturn(true);
        when(events.publishUserRegistered(any())).thenReturn(true);
        sync.retryPending();

        user = users.findByEmail(email).orElseThrow();
        assertThat(user.getProfileSynced()).isTrue();
        assertThat(user.getRegistrationPublished()).isTrue();
    }

    @Test
    void threeDifferentReportersSuspendAnAccountButOneCannot() throws Exception {
        UUID target = UUID.fromString(session(email).get("userId").asText());
        for (int i = 0; i < 4; i++) {
            authService.handleUserReportedAbuse(report(target, "meme-personne"));
        }
        assertThat(login(email, PASSWORD).getStatus()).isEqualTo(200);
        authService.handleUserReportedAbuse(report(target, "deuxieme"));
        authService.handleUserReportedAbuse(report(target, "troisieme"));
        assertThat(login(email, PASSWORD).getStatus()).isEqualTo(403);
    }

    // ---- aides ----

    private static UserReportedAbuseEvent report(UUID target, String reporter) {
        UserReportedAbuseEvent event = new UserReportedAbuseEvent();
        event.setTargetUserId(target);
        event.setReporterId(reporter);
        event.setReason("Spam");
        return event;
    }

    private JsonNode session(String address) throws Exception {
        register(address, "Lina");
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emails, atLeastOnce()).sendVerificationEmail(eq(address), code.capture());
        return json.readTree(confirm(address, code.getValue()).getContentAsString());
    }

    private String lastCode() {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emails).sendVerificationEmail(eq(email), code.capture());
        return code.getValue();
    }

    private Map<String, String> registration(String address, String firstName, String role) {
        return Map.of("email", address, "password", PASSWORD, "firstName", firstName, "lastName", "Ben", "role", role);
    }

    private MockHttpServletResponse register(String address, String firstName) throws Exception {
        return send(post("/api/auth/register"), registration(address, firstName, "ROLE_STUDENT"));
    }

    private MockHttpServletResponse confirm(String address, String code) throws Exception {
        return send(post("/api/auth/verify-email"), Map.of("email", address, "code", code));
    }

    private MockHttpServletResponse login(String address, String password) throws Exception {
        return send(post("/api/auth/login"), Map.of("email", address, "password", password));
    }

    private MockHttpServletResponse forgot(String address) throws Exception {
        return send(post("/api/auth/forgot-password"), Map.of("email", address));
    }

    private int reset(String address, String code) throws Exception {
        return send(post("/api/auth/reset-password"),
            Map.of("email", address, "token", code, "newPassword", "NouveauMdp1!")).getStatus();
    }

    private int refresh(String token) throws Exception {
        return send(post("/api/auth/refresh"), Map.of("refreshToken", token)).getStatus();
    }

    private MockHttpServletResponse summary(String id, String header, String value) throws Exception {
        return mvc.perform(get("/api/auth/users/" + id + "/summary").header(header, value)).andReturn().getResponse();
    }

    private String preflight(String origin) throws Exception {
        return mvc.perform(options("/api/auth/login").header("Origin", origin)
            .header("Access-Control-Request-Method", "POST")).andReturn().getResponse().getHeader("Access-Control-Allow-Origin");
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        String content = body instanceof String text ? text : json.writeValueAsString(body);
        MockHttpServletResponse response = mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(content))
            .andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }

    /** ResponseStatusException : le message est dans l'erreur ; sinon dans le corps JSON. */
    private String message(MockHttpServletResponse response) throws Exception {
        return response.getErrorMessage() != null ? response.getErrorMessage()
            : json.readTree(response.getContentAsString()).get("message").asText();
    }

    private static <T> List<T> inParallel(int count, Callable<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            List<T> results = new ArrayList<>();
            for (Future<T> future : pool.invokeAll(java.util.Collections.nCopies(count, task))) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdown();
        }
    }
}
