package com.skillquest.notification.web;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillquest.notification.email.EmailService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Contrôleur testé seul (MockMvc autonome) : pas de contexte Spring, donc pas de Mongo, Redis ni RabbitMQ. */
class DirectEmailControllerTest {

    private static final String VALID = """
            {"to": "ada@example.tn", "subject": "Activez votre compte", "body": "Code : 123456"}
            """;

    private EmailService emailService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        emailService = mock(EmailService.class);
        mvc = MockMvcBuilders.standaloneSetup(new DirectEmailController(emailService)).build();
    }

    @Test
    void acceptsAndSendsTheEmail() throws Exception {
        mvc.perform(post("/api/notifications/direct-email").contentType("application/json").content(VALID))
                .andExpect(status().isAccepted());

        verify(emailService).sendDirect("ada@example.tn", "Activez votre compte", "Code : 123456");
    }

    @Test
    void rejectsAnInvalidAddressWithoutSending() throws Exception {
        mvc.perform(post("/api/notifications/direct-email").contentType("application/json")
                        .content("{\"to\": \"pas-un-email\", \"subject\": \"S\", \"body\": \"B\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void answers503WhenTheMailServerIsDown() throws Exception {
        doThrow(new MailSendException("smtp down")).when(emailService).sendDirect(anyString(), anyString(), anyString());

        mvc.perform(post("/api/notifications/direct-email").contentType("application/json").content(VALID))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").exists());
    }
}
