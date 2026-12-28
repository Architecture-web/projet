package com.skillquest.mentorship.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.mentorship.client.AuthClient;
import com.skillquest.mentorship.client.CommunityClient;
import com.skillquest.mentorship.config.MentorshipDataInitializer;
import com.skillquest.mentorship.config.MentorshipProperties;
import com.skillquest.mentorship.config.RabbitConfig;
import com.skillquest.mentorship.messaging.CommunityEventsListener;
import com.skillquest.mentorship.messaging.HelpfulCommentVotedEvent;
import com.skillquest.mentorship.messaging.MentorVerifiedEvent;
import com.skillquest.mentorship.messaging.MentorshipEventPublisher;
import com.skillquest.mentorship.messaging.SolutionAcceptedEvent;
import com.skillquest.mentorship.messaging.UserReportedAbuseEvent;
import com.skillquest.mentorship.repository.AvailabilitySlotRepository;
import com.skillquest.mentorship.repository.MentorProfileRepository;
import com.skillquest.mentorship.repository.MentorshipSessionRepository;
import com.skillquest.mentorship.service.MentorshipService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MentorshipCoverageTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private MentorProfileRepository mentorRepo;
    @Autowired private AvailabilitySlotRepository slotRepo;
    @Autowired private MentorshipSessionRepository sessionRepo;

    @BeforeEach
    void clean() {
        sessionRepo.deleteAll();
        slotRepo.deleteAll();
        mentorRepo.deleteAll();
    }

    @Test
    void clientsListenersPublisherRabbitConfigAndInitializerCoverage() {
        // CommunityClient
        RestClient.Builder cBuilder = RestClient.builder().baseUrl("http://localhost:8086");
        MockRestServiceServer cServer = MockRestServiceServer.bindTo(cBuilder).build();
        CommunityClient cClient = new CommunityClient(cBuilder.build());

        cServer.expect(requestTo("http://localhost:8086/api/community/users/u-1/stats"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"userId":"u-1","threadsCount":2,"commentsCount":4,"acceptedSolutionsCount":1,"totalUpvotes":10,"sharedResourcesCount":1,"abuseReportsAgainstCount":0,"reputationScore":45,"eligibleForMentorship":true}
                        """, MediaType.APPLICATION_JSON));
        cServer.expect(requestTo("http://localhost:8086/api/community/users/u-2/stats"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        assertThat(cClient.fetchUserStats("u-1").eligibleForMentorship()).isTrue();
        assertThat(cClient.fetchUserStats("u-2").syncedFromCommunityService()).isFalse();
        assertThat(cClient.fetchUserStats("").syncedFromCommunityService()).isFalse();
        cServer.verify();

        // AuthClient
        RestClient.Builder aBuilder = RestClient.builder().baseUrl("http://localhost:8081");
        MockRestServiceServer aServer = MockRestServiceServer.bindTo(aBuilder).build();
        AuthClient aClient = new AuthClient(aBuilder.build());

        aServer.expect(requestTo("http://localhost:8081/api/auth/users/u-1/summary"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":"u-1","fullName":"Sarah Benali","avatarUrl":"https://img/s.png"}
                        """, MediaType.APPLICATION_JSON));
        aServer.expect(requestTo("http://localhost:8081/api/auth/users/u-2/summary"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        assertThat(aClient.fetchUserSummary("u-1", null).enrichedFromAuthService()).isTrue();
        assertThat(aClient.fetchUserSummary("u-2", "Fallback").fullName()).isEqualTo("Fallback");
        assertThat(aClient.fetchUserSummary("", null).id()).isEqualTo("anonymous");
        aServer.verify();

        // RabbitConfig + Publisher (with RabbitTemplate & failure)
        MentorshipProperties props = new MentorshipProperties(
                new MentorshipProperties.ServiceEndpoint("http://localhost:8086", Duration.ofSeconds(2), Duration.ofSeconds(4)),
                new MentorshipProperties.ServiceEndpoint("http://localhost:8081", Duration.ofSeconds(2), Duration.ofSeconds(4)),
                new MentorshipProperties.Cors(List.of("*")),
                new MentorshipProperties.Security("secret", false, true),
                new MentorshipProperties.Messaging(
                        "skillquest.events", "skillquest.events.dlx", "mentorship.dead-letter.queue",
                        "mentorship.mentor.verified", "mentorship.session.booked", "mentorship.session.completed",
                        "mentorship.comment-upvoted.queue", "community.comment.upvoted",
                        "mentorship.solution-accepted.queue", "community.solution.accepted",
                        "mentorship.abuse-reported.queue", "community.user.reported"));

        RabbitConfig rCfg = new RabbitConfig();
        var ex = rCfg.eventsExchange(props);
        var dlx = rCfg.deadLetterExchange(props);
        assertThat(rCfg.deadLetterBinding(rCfg.deadLetterQueue(props), dlx)).isNotNull();
        assertThat(rCfg.commentUpvotedBinding(rCfg.commentUpvotedQueue(props), ex, props)).isNotNull();
        assertThat(rCfg.solutionAcceptedBinding(rCfg.solutionAcceptedQueue(props), ex, props)).isNotNull();
        assertThat(rCfg.abuseReportedBinding(rCfg.abuseReportedQueue(props), ex, props)).isNotNull();
        assertThat(rCfg.jsonMessageConverter(new ObjectMapper())).isNotNull();

        RabbitTemplate tpl = mock(RabbitTemplate.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<RabbitTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(tpl);
        MentorshipEventPublisher pub = new MentorshipEventPublisher(provider, props);
        MentorVerifiedEvent mEvt = MentorVerifiedEvent.create("u-1", "Anas", List.of("Spring"), 50);
        assertThat(pub.publishMentorVerified(mEvt)).isTrue();
        verify(tpl).convertAndSend(eq("skillquest.events"), eq("mentorship.mentor.verified"), eq(mEvt));

        doThrow(new AmqpConnectException(new RuntimeException("down")))
                .when(tpl).convertAndSend(any(String.class), any(String.class), any(Object.class));
        assertThat(pub.publishMentorVerified(mEvt)).isFalse();

        // CommunityEventsListener
        MentorshipService svc = mock(MentorshipService.class);
        CommunityEventsListener listener = new CommunityEventsListener(svc, pub);
        listener.onCommentUpvoted(new HelpfulCommentVotedEvent("e1", "HELPFUL_COMMENT_VOTED", "c1", "t1", "u1", "u2", 3, Instant.now()));
        listener.onSolutionAccepted(new SolutionAcceptedEvent("e2", "SOLUTION_ACCEPTED", "t1", "c1", "u1", "Titre", Instant.now()));
        listener.onAbuseReported(new UserReportedAbuseEvent("e3", "USER_REPORTED_ABUSE", "u1", "Spam", "u2", Instant.now()));
        verify(svc).onHelpfulCommentVoted("e1", "u1");
        verify(svc).onSolutionAccepted("e2", "u1");
        verify(svc).onUserReportedAbuse("e3", "u1", "Spam");
        assertThat(pub.getHistory()).isNotEmpty();

        assertThatThrownBy(() -> listener.onCommentUpvoted(null)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> listener.onSolutionAccepted(null)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> listener.onAbuseReported(null)).isInstanceOf(AmqpRejectAndDontRequeueException.class);

        // MentorshipDataInitializer
        MentorshipDataInitializer init = new MentorshipDataInitializer(mentorRepo, slotRepo);
        init.run();
        assertThat(mentorRepo.count()).isEqualTo(2);
        assertThat(slotRepo.count()).isEqualTo(3);
        init.run(); // idempotent si non vide
        assertThat(mentorRepo.count()).isEqualTo(2);
    }

    @Test
    void fullControllersAdminCrudAndExceptionHandlersCoverage() throws Exception {
        var adminJwt = jwt()
                .jwt(j -> j.subject("admin-1").claim("roles", Set.of("ROLE_ADMIN")))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        // 1. Admin crée un mentor -> list -> get -> verify -> suspend -> verify
        mockMvc.perform(post("/api/mentorship/admin/mentors").with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":"m-full-1","displayName":"Anas","bio":"Bio","specialties":["Spring","Java"],"status":"VERIFIED","available":true}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/mentorship/mentors").param("specialty", "Spring").param("availableOnly", "true"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/mentorship/mentors/m-full-1")).andExpect(status().isOk());
        mockMvc.perform(get("/api/mentorship/mentors/unknown")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/mentorship/admin/mentors").with(adminJwt)).andExpect(status().isOk());
        mockMvc.perform(patch("/api/mentorship/admin/mentors/m-full-1/suspend").with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mockMvc.perform(patch("/api/mentorship/admin/mentors/m-full-1/verify").with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        // 2. Slot CRUD + Booking + Cancel + Re-book + Complete + Admin Session Update/Delete
        Instant start = Instant.now().plus(3, ChronoUnit.HOURS);
        Instant end = start.plus(1, ChronoUnit.HOURS);

        // Date invalide -> 400
        mockMvc.perform(post("/api/mentorship/mentors/m-full-1/slots")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Bad\",\"startTime\":\"" + end + "\",\"endTime\":\"" + start + "\"}"))
                .andExpect(status().isBadRequest());

        String slotJson = mockMvc.perform(post("/api/mentorship/admin/mentors/m-full-1/slots").with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Coaching Spring\",\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String slotId = objectMapper.readTree(slotJson).get("id").asText();

        mockMvc.perform(get("/api/mentorship/slots").param("mentorUserId", "m-full-1").param("openOnly", "true"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/mentorship/admin/slots").with(adminJwt)).andExpect(status().isOk());
        mockMvc.perform(put("/api/mentorship/admin/slots/{id}", slotId).with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Coaching Spring MAJ\",\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\",\"status\":\"OPEN\"}"))
                .andExpect(status().isOk());

        // Réservation -> listing -> annulation (rouvre le créneau)
        String sess1Json = mockMvc.perform(post("/api/mentorship/slots/{id}/book", slotId)
                        .header("X-User-Id", "mentee-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menteeName\":\"Sarah\",\"studyGroupId\":\"grp-1\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String sess1Id = objectMapper.readTree(sess1Json).get("id").asText();

        mockMvc.perform(get("/api/mentorship/sessions").param("mentorUserId", "m-full-1")).andExpect(status().isOk());
        mockMvc.perform(get("/api/mentorship/sessions").param("menteeUserId", "mentee-1")).andExpect(status().isOk());
        mockMvc.perform(get("/api/mentorship/admin/sessions").with(adminJwt)).andExpect(status().isOk());
        mockMvc.perform(patch("/api/mentorship/sessions/{id}/cancel", sess1Id)).andExpect(status().isOk());

        // Suppression du créneau libre + suppression de la session annulée
        mockMvc.perform(put("/api/mentorship/admin/sessions/{id}", sess1Id).with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Session MAJ\",\"meetingLink\":\"https://meet/1\",\"status\":\"COMPLETED\",\"rating\":5,\"feedback\":\"Top\",\"summaryMarkdown\":\"Resume\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/mentorship/admin/sessions/{id}", sess1Id).with(adminJwt)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/mentorship/admin/slots/{id}", slotId).with(adminJwt)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/mentorship/events")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/mentorship/admin/mentors/m-full-1").with(adminJwt)).andExpect(status().isNoContent());
    }
}
