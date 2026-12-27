package com.skillquest.notification.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillquest.notification.email.EmailService;
import com.skillquest.notification.web.DirectEmailController;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** L'envoi direct d'e-mails est réservé aux microservices qui connaissent la clé partagée. */
@WebMvcTest(DirectEmailController.class)
@ContextConfiguration(classes = {DirectEmailController.class, SecurityConfig.class})
@Import(SecurityConfig.class)
class SecurityConfigTest {

    @Autowired MockMvc mvc;
    @MockitoBean EmailService emails;

    private static MockHttpServletRequestBuilder directEmail() {
        return post("/api/notifications/direct-email").contentType("application/json")
                .content("{\"to\": \"ada@example.tn\", \"subject\": \"S\", \"body\": \"B\"}");
    }

    @Test
    void aServiceWithTheSharedKeyCanSend() throws Exception {
        mvc.perform(directEmail().header("X-Internal-Key", "skillquest-dev-internal-key")).andExpect(status().isAccepted());
        verify(emails).sendDirect("ada@example.tn", "S", "B");
    }

    @Test
    void everyoneElseIsRefused() throws Exception {
        mvc.perform(directEmail()).andExpect(status().isUnauthorized());
        mvc.perform(directEmail().header("X-Internal-Key", "wrong")).andExpect(status().isUnauthorized());
        mvc.perform(directEmail().with(jwt())).andExpect(status().isForbidden());
        verify(emails, never()).sendDirect(any(), any(), any());
    }
}
