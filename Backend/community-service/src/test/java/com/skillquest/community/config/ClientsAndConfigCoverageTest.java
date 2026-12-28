package com.skillquest.community.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.community.client.GamificationClient;
import com.skillquest.community.client.MentorshipClient;
import com.skillquest.community.config.CommunityProperties;
import com.skillquest.community.config.MongoDataInitializer;
import com.skillquest.community.config.RabbitConfig;
import com.skillquest.community.messaging.MentorVerifiedEvent;
import com.skillquest.community.messaging.MentorshipEventsListener;
import com.skillquest.community.messaging.MentorshipSessionCompletedEvent;
import com.skillquest.community.repository.ForumThreadRepository;
import com.skillquest.community.repository.SharedResourceRepository;
import com.skillquest.community.repository.StudyGroupRepository;
import com.skillquest.community.repository.ThreadCommentRepository;
import com.skillquest.community.service.StudyGroupService;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ClientsAndConfigCoverageTest {

    @Test
    void mentorshipAndGamificationClientsHandleSuccessAndFallback() {
        RestClient.Builder mBuilder = RestClient.builder().baseUrl("http://localhost:8089");
        MockRestServiceServer mServer = MockRestServiceServer.bindTo(mBuilder).build();
        MentorshipClient mClient = new MentorshipClient(mBuilder.build());

        mServer.expect(requestTo("http://localhost:8089/api/mentorship/mentors/u-1/status"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"userId":"u-1","isMentor":true,"verified":true,"averageRating":4.8,"completedSessionsCount":4,"specialties":["Spring"]}
                        """, MediaType.APPLICATION_JSON));
        mServer.expect(requestTo("http://localhost:8089/api/mentorship/mentors/u-2/status"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        var mOk = mClient.fetchMentorStatus("u-1");
        assertThat(mOk.verified()).isTrue();
        assertThat(mOk.averageRating()).isEqualTo(4.8);
        assertThat(mOk.syncedFromMentorshipService()).isTrue();
        assertThat(mClient.fetchMentorStatus("u-2").syncedFromMentorshipService()).isFalse();
        assertThat(mClient.fetchMentorStatus("").isMentor()).isFalse();
        mServer.verify();

        RestClient.Builder gBuilder = RestClient.builder().baseUrl("http://localhost:8084");
        MockRestServiceServer gServer = MockRestServiceServer.bindTo(gBuilder).build();
        GamificationClient gClient = new GamificationClient(gBuilder.build());

        gServer.expect(requestTo("http://localhost:8084/api/certifications/u-1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"totalXP":350,"verifiedBadges":[{"id":1},{"id":2}]}
                        """, MediaType.APPLICATION_JSON));
        gServer.expect(requestTo("http://localhost:8084/api/certifications/u-2"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        var gOk = gClient.fetchCertificationSummary("u-1");
        assertThat(gOk.totalXP()).isEqualTo(350);
        assertThat(gOk.verifiedBadgesCount()).isEqualTo(2);
        assertThat(gClient.fetchCertificationSummary("u-2").syncedFromGamification()).isFalse();
        assertThat(gClient.fetchCertificationSummary(null).totalXP()).isZero();
        gServer.verify();
    }

    @Test
    void mentorshipEventsListenerDelegatesAndRejectsInvalidMessages() {
        StudyGroupService service = mock(StudyGroupService.class);
        MentorshipEventsListener listener = new MentorshipEventsListener(service);

        when(service.onMentorVerified("evt-1", "u-1", "Anas")).thenReturn(1);
        listener.onMentorVerified(new MentorVerifiedEvent("evt-1", "MENTOR_VERIFIED", "u-1", "Anas", List.of("Spring"), 50, Instant.now()));
        verify(service).onMentorVerified("evt-1", "u-1", "Anas");

        assertThatThrownBy(() -> listener.onMentorVerified(null)).isInstanceOf(AmqpRejectAndDontRequeueException.class);

        when(service.onMentorshipSessionCompleted("evt-2", "grp-1", "u-1", "Anas", "RabbitMQ", "Résumé")).thenReturn(true);
        listener.onSessionCompleted(new MentorshipSessionCompletedEvent(
                "evt-2", "MENTORSHIP_SESSION_COMPLETED", "s-1", "u-1", "Anas", "u-2", "RabbitMQ", "grp-1", "thr-1", 5, "Résumé", Instant.now()));
        verify(service).onMentorshipSessionCompleted("evt-2", "grp-1", "u-1", "Anas", "RabbitMQ", "Résumé");

        assertThatThrownBy(() -> listener.onSessionCompleted(null)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void rabbitConfigAndMongoDataInitializerWork() {
        CommunityProperties props = new CommunityProperties(
                new CommunityProperties.ServiceEndpoint("http://localhost:8081", Duration.ofSeconds(2), Duration.ofSeconds(4)),
                new CommunityProperties.ServiceEndpoint("http://localhost:8084", Duration.ofSeconds(2), Duration.ofSeconds(4)),
                new CommunityProperties.ServiceEndpoint("http://localhost:8089", Duration.ofSeconds(2), Duration.ofSeconds(4)),
                new CommunityProperties.Cors(List.of("*")),
                new CommunityProperties.Security("secret", false, true),
                new CommunityProperties.Messaging(
                        "skillquest.events", "skillquest.events.dlx", "community.dead-letter.queue",
                        "community.user.reported", "community.comment.upvoted", "community.solution.accepted",
                        "community.resource.shared",
                        "community.badge-unlocked.queue", "gamification.badge.unlocked",
                        "community.mentor-verified.queue", "mentorship.mentor.verified",
                        "community.session-completed.queue", "mentorship.session.completed"));

        RabbitConfig cfg = new RabbitConfig();
        var ex = cfg.eventsExchange(props);
        var dlx = cfg.deadLetterExchange(props);
        var dlq = cfg.deadLetterQueue(props);
        assertThat(cfg.deadLetterBinding(dlq, dlx)).isNotNull();
        assertThat(cfg.badgeUnlockedBinding(cfg.badgeUnlockedQueue(props), ex, props)).isNotNull();
        assertThat(cfg.mentorVerifiedBinding(cfg.mentorVerifiedQueue(props), ex, props)).isNotNull();
        assertThat(cfg.sessionCompletedBinding(cfg.sessionCompletedQueue(props), ex, props)).isNotNull();
        assertThat(cfg.jsonMessageConverter(new ObjectMapper())).isNotNull();

        ForumThreadRepository tRepo = mock(ForumThreadRepository.class);
        ThreadCommentRepository cRepo = mock(ThreadCommentRepository.class);
        StudyGroupRepository gRepo = mock(StudyGroupRepository.class);
        SharedResourceRepository rRepo = mock(SharedResourceRepository.class);
        MongoDataInitializer init = new MongoDataInitializer(tRepo, cRepo, gRepo, rRepo);

        when(tRepo.count()).thenReturn(0L);
        when(gRepo.count()).thenReturn(0L);
        init.run();
        verify(tRepo, times(2)).save(any());
        verify(cRepo, times(3)).save(any());
        verify(gRepo, times(2)).save(any());
        verify(rRepo, times(2)).save(any());

        // Quand la base n'est pas vide -> aucun insert supplémentaire
        when(tRepo.count()).thenReturn(2L);
        init.run();
        verify(tRepo, times(2)).save(any());
        verify(rRepo, never()).deleteAll();
    }
}
