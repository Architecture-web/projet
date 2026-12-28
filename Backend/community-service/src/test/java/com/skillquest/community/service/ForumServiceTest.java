package com.skillquest.community.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.skillquest.community.client.AuthClient;
import com.skillquest.community.client.AuthClient.AuthUserSummary;
import com.skillquest.community.client.MentorshipClient;
import com.skillquest.community.client.MentorshipClient.MentorStatusSummary;
import com.skillquest.community.domain.ForumThread;
import com.skillquest.community.domain.TargetType;
import com.skillquest.community.domain.ThreadComment;
import com.skillquest.community.dto.CommunityDtos.CreateCommentRequest;
import com.skillquest.community.dto.CommunityDtos.CreateThreadRequest;
import com.skillquest.community.dto.CommunityDtos.ThreadDetailsDto;
import com.skillquest.community.dto.CommunityDtos.ThreadSummaryDto;
import com.skillquest.community.dto.CommunityDtos.VoteResponse;
import com.skillquest.community.exception.BadRequestException;
import com.skillquest.community.messaging.CommunityEventPublisher;
import com.skillquest.community.repository.CommunityStores.ForumThreadStore;
import com.skillquest.community.repository.CommunityStores.ThreadCommentStore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ForumServiceTest {

    @Mock
    private ForumThreadStore threadRepository;
    @Mock
    private ThreadCommentStore commentRepository;
    @Mock
    private AuthClient authClient;
    @Mock
    private MentorshipClient mentorshipClient;
    @Mock
    private CommunityEventPublisher eventPublisher;

    @InjectMocks
    private ForumService forumService;

    @Test
    void createAndReadThreadEnrichesAuthorSynchronouslyFromAuthService() {
        when(authClient.fetchUserSummary(eq("usr-1"), any()))
                .thenReturn(new AuthUserSummary("usr-1", "Sarah Benali", "https://avatar/sarah.png", Set.of("ROLE_STUDENT"), true, true));
        when(mentorshipClient.fetchMentorStatus("usr-1"))
                .thenReturn(new MentorStatusSummary(true, true, 4.9, 5, true));
        when(threadRepository.save(any(ForumThread.class))).thenAnswer(inv -> {
            ForumThread t = inv.getArgument(0);
            t.setId("thr-1");
            return t;
        });

        ThreadSummaryDto created = forumService.createThread("usr-1", new CreateThreadRequest(
                TargetType.COURSE, "crs-1", "usr-1", null, "Question Spring", "Comment configurer AMQP ?", List.of("Spring")));

        assertThat(created.id()).isEqualTo("thr-1");
        assertThat(created.authorName()).isEqualTo("Sarah Benali");
        assertThat(created.enrichedFromAuthService()).isTrue();
        assertThat(created.authorMentorVerified()).isTrue();
        assertThat(created.enrichedFromMentorshipService()).isTrue();

        ForumThread stored = new ForumThread(TargetType.COURSE, "crs-1", "usr-1", "Sarah Benali", "Question Spring", "Contenu", List.of());
        stored.setId("thr-1");
        when(threadRepository.findById("thr-1")).thenReturn(Optional.of(stored));
        when(commentRepository.findByThreadIdOrderByCreatedAtAsc("thr-1")).thenReturn(List.of());

        ThreadDetailsDto details = forumService.getThreadDetails("thr-1");
        assertThat(details.thread().authorName()).isEqualTo("Sarah Benali");
        assertThat(details.thread().enrichedFromAuthService()).isTrue();
    }

    @Test
    void addCommentAndUpvotePublishesHelpfulCommentEvent() {
        ForumThread thread = new ForumThread(TargetType.GENERAL, null, "usr-1", "Sarah", "Titre", "Texte", List.of());
        thread.setId("thr-1");
        when(threadRepository.findById("thr-1")).thenReturn(Optional.of(thread));
        when(authClient.fetchUserSummary("usr-2", null))
                .thenReturn(new AuthUserSummary("usr-2", "Anas", null, Set.of(), true, true));
        when(commentRepository.save(any(ThreadComment.class))).thenAnswer(inv -> {
            ThreadComment c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId("cmt-1");
            }
            return c;
        });

        var commentDto = forumService.addComment("thr-1", "usr-2", new CreateCommentRequest(null, "usr-2", null, "Voici la solution"));
        assertThat(commentDto.id()).isEqualTo("cmt-1");
        assertThat(thread.getRepliesCount()).isEqualTo(1);

        ThreadComment comment = new ThreadComment("thr-1", null, "usr-2", "Anas", "Voici la solution");
        comment.setId("cmt-1");
        when(commentRepository.findById("cmt-1")).thenReturn(Optional.of(comment));
        when(eventPublisher.publishCommentUpvoted(any())).thenReturn(true);

        VoteResponse vote = forumService.voteComment("cmt-1", "usr-1", 1);
        assertThat(vote.newScore()).isEqualTo(1);
        assertThat(vote.eventPublished()).isTrue();
        verify(eventPublisher).publishCommentUpvoted(any());
    }

    @Test
    void rejectInvalidVoteValue() {
        assertThatThrownBy(() -> forumService.voteComment("cmt-1", "usr-1", 5))
                .isInstanceOf(BadRequestException.class);
    }
}
