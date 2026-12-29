package com.skillquest.gamification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.skillquest.gamification.client.AuthClient;
import com.skillquest.gamification.client.AuthClient.UserContact;
import com.skillquest.gamification.dto.QuizDtos.OptionUpsert;
import com.skillquest.gamification.dto.QuizDtos.QuestionUpsert;
import com.skillquest.gamification.dto.QuizDtos.QuizUpsert;
import com.skillquest.gamification.messaging.QuizReminderEvent;
import com.skillquest.gamification.support.IntegrationTestBase;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Rappel « il reste un jour » : envoyé une seule fois, 24 h avant l'ouverture, aux étudiants uniquement. */
class QuizReminderServiceTest extends IntegrationTestBase {

    @MockitoBean
    private AuthClient authClient;
    @Autowired
    private AdminService admin;
    @Autowired
    private GamificationService gamification;
    @Autowired
    private QuizReminderService reminders;

    @Test
    void studentsGetOneReminderWhenQuizOpensWithinADay() {
        UUID student = UUID.randomUUID();
        UUID recruiter = UUID.randomUUID();
        gamification.createProfile(student);
        gamification.createProfile(recruiter);
        when(authClient.fetchUser(student)).thenReturn(Optional.of(
                new UserContact(student, "Ada Lovelace", "ada@example.test", Set.of("ROLE_STUDENT"))));
        when(authClient.fetchUser(recruiter)).thenReturn(Optional.of(
                new UserContact(recruiter, "Rec", "rec@example.test", Set.of("ROLE_RECRUITER"))));
        Instant now = Instant.now();
        admin.createQuiz(quiz(now.plus(Duration.ofHours(10)), now.plus(Duration.ofHours(11))));

        assertThat(reminders.sendDueReminders(now)).isEqualTo(1);

        ArgumentCaptor<Object> sent = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq("skillquest.events"), eq("quiz.reminder.due"), sent.capture());
        QuizReminderEvent event = (QuizReminderEvent) sent.getValue();
        assertThat(event.recipients()).extracting(QuizReminderEvent.Recipient::email)
                .containsExactly("ada@example.test");

        // Deuxième passage : le rappel est déjà parti.
        assertThat(reminders.sendDueReminders(now.plusSeconds(300))).isZero();
        verify(rabbitTemplate, times(1)).convertAndSend(anyString(), anyString(), any(Object.class));
    }

    @Test
    void noReminderWhileTheQuizIsMoreThanADayAway() {
        Instant now = Instant.now();
        admin.createQuiz(quiz(now.plus(Duration.ofHours(30)), now.plus(Duration.ofHours(31))));

        assertThat(reminders.sendDueReminders(now)).isZero();
        verify(rabbitTemplate, never()).convertAndSend(anyString(), anyString(), any(Object.class));
    }

    private static QuizUpsert quiz(Instant opensAt, Instant closesAt) {
        return new QuizUpsert("c-reminder", "Quiz du jour J", null, 10, List.of(
                new QuestionUpsert("Q1 ?", List.of(new OptionUpsert("A", true), new OptionUpsert("B", false)))),
                opensAt, closesAt, null);
    }
}
