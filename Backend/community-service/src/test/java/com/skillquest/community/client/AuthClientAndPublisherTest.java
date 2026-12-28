package com.skillquest.community.client;

import java.time.Duration;
import java.util.List;

import com.skillquest.community.config.CommunityProperties;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.messaging.UserReportedAbuseEvent;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AuthClientAndPublisherTest {

    @Test
    void authClientParsesSummaryAndFallsBackWhenServiceFails() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8081");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AuthClient client = new AuthClient(builder.build());

        server.expect(requestTo("http://localhost:8081/api/auth/users/u-1/summary"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":"u-1","fullName":"Sarah Benali","roles":["ROLE_STUDENT"],"isActive":true,"avatarUrl":"https://img/s.png"}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:8081/api/auth/users/u-2/summary"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        var ok = client.fetchUserSummary("u-1", null);
        assertThat(ok.enrichedFromAuthService()).isTrue();
        assertThat(ok.fullName()).isEqualTo("Sarah Benali");

        var fallback = client.fetchUserSummary("u-2", "Anas");
        assertThat(fallback.enrichedFromAuthService()).isFalse();
        assertThat(fallback.fullName()).isEqualTo("Anas");
        server.verify();
    }

    @Test
    void publisherSendsToSkillquestExchangeAndHandlesDownBrokerGracefully() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<RabbitTemplate> provider = mock(ObjectProvider.class);
        org.mockito.Mockito.when(provider.getIfAvailable()).thenReturn(rabbitTemplate);
        ApplicationEventPublisher localBus = mock(ApplicationEventPublisher.class);

        CommunityProperties props = new CommunityProperties(
                new CommunityProperties.ServiceEndpoint("http://localhost:8081", Duration.ofSeconds(2), Duration.ofSeconds(4)),
                new CommunityProperties.ServiceEndpoint("http://localhost:8084", Duration.ofSeconds(2), Duration.ofSeconds(4)),
                new CommunityProperties.ServiceEndpoint("http://localhost:8088", Duration.ofSeconds(2), Duration.ofSeconds(4)),
                new CommunityProperties.Cors(List.of("*")),
                new CommunityProperties.Security("secret", false, true),
                new CommunityProperties.Messaging(
                        "skillquest.events", "skillquest.events.dlx", "community.dead-letter.queue",
                        "community.user.reported", "community.comment.upvoted", "community.solution.accepted",
                        "community.resource.shared",
                        "community.badge-unlocked.queue", "gamification.badge.unlocked",
                        "community.mentor-verified.queue", "mentorship.mentor.verified",
                        "community.session-completed.queue", "mentorship.session.completed"));

        CommunityEventPublisher publisher = new CommunityEventPublisher(provider, localBus, props);
        UserReportedAbuseEvent evt = UserReportedAbuseEvent.create("bad-1", "Spam", "rep-1");

        assertThat(publisher.publishAbuseReported(evt)).isTrue();
        verify(rabbitTemplate).convertAndSend(eq("skillquest.events"), eq("community.user.reported"), eq(evt));

        doThrow(new AmqpConnectException(new RuntimeException("down")))
                .when(rabbitTemplate).convertAndSend(any(String.class), any(String.class), any(Object.class));
        assertThat(publisher.publishAbuseReported(evt)).isFalse();
    }
}
