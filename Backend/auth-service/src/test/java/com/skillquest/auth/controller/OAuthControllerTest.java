package com.skillquest.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.auth.service.OAuthExchangeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Connexion Google ou GitHub refusée : retour à l'accueil avec un code d'erreur, jamais une page JSON. */
class OAuthControllerTest {

    private final OAuthExchangeService exchange = mock(OAuthExchangeService.class);
    private final OAuthController controller = new OAuthController(exchange, new ObjectMapper());
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @ParameterizedTest
    @CsvSource({"FORBIDDEN,blocked", "CONFLICT,unverified", "UNAUTHORIZED,failed"})
    void refusedLoginReturnsToTheHomePage(HttpStatus status, String error) throws Exception {
        when(exchange.processGoogleCallback("code")).thenThrow(new ResponseStatusException(status, "détail"));
        controller.handleGoogleCallback("code", response);
        assertThat(response.getRedirectedUrl()).isEqualTo("/index.html?oauth_error=" + error);
    }

    @Test
    void cancelledLoginReturnsToTheHomePage() throws Exception {
        controller.handleGitHubCallback(null, response);
        assertThat(response.getRedirectedUrl()).isEqualTo("/index.html?oauth_error=cancelled");
    }
}
