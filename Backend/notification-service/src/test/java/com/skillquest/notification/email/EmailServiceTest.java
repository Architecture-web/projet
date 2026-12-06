package com.skillquest.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.skillquest.notification.messaging.QuizReminderEvent;
import com.skillquest.notification.messaging.QuizReminderEvent.Recipient;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class EmailServiceTest {

    private static final Instant OPENS = Instant.parse("2026-12-07T18:39:08Z");

    @Test
    void sendsOneReminderPerStudentWithTheOpeningTimeInTunisTime() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailService emails = new EmailService(mailSender, "no-reply@skillquest.local", 0);

        int sent = emails.sendQuizReminder(event(
                new Recipient(UUID.randomUUID(), "ada@example.tn", "Ada Lovelace"),
                new Recipient(UUID.randomUUID(), "alan@example.tn", "Alan Turing")));

        assertThat(sent).isEqualTo(2);
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, org.mockito.Mockito.times(2)).send(captor.capture());
        SimpleMailMessage first = captor.getAllValues().get(0);
        assertThat(first.getTo()).containsExactly("ada@example.tn");
        assertThat(first.getSubject()).isEqualTo("Il reste un jour pour le quiz « Quiz Spring Boot »");
        assertThat(first.getText()).contains("Bonjour Ada Lovelace").contains("07/12/2026 à 19:39");
    }

    @Test
    void aFailureForOneStudentDoesNotStopTheOthers() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(SimpleMailMessage.class));
        EmailService emails = new EmailService(mailSender, "no-reply@skillquest.local", 0);

        int sent = emails.sendQuizReminder(event(
                new Recipient(UUID.randomUUID(), "ada@example.tn", "Ada"),
                new Recipient(UUID.randomUUID(), "alan@example.tn", "Alan")));

        assertThat(sent).isZero();
        // une tentative + une nouvelle tentative par destinataire
        verify(mailSender, org.mockito.Mockito.times(4)).send(any(SimpleMailMessage.class));
    }

    @Test
    void retriesOnceWhenMailtrapRefusesAsTooFast() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        doThrow(new MailSendException("550 Too many emails per second"))
                .doNothing()
                .when(mailSender).send(any(SimpleMailMessage.class));
        EmailService emails = new EmailService(mailSender, "no-reply@skillquest.local", 0);

        int sent = emails.sendQuizReminder(event(new Recipient(UUID.randomUUID(), "ada@example.tn", "Ada")));

        assertThat(sent).isEqualTo(1);
        verify(mailSender, org.mockito.Mockito.times(2)).send(any(SimpleMailMessage.class));
    }

    private static QuizReminderEvent event(Recipient... recipients) {
        return new QuizReminderEvent(UUID.randomUUID(), "Quiz Spring Boot", "1", OPENS, List.of(recipients));
    }
}
