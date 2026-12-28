package com.skillquest.auth.service;

import com.skillquest.auth.dto.AuthResponse;
import com.skillquest.auth.dto.SocialAuthRequest;
import com.skillquest.auth.model.AuthProvider;
import com.skillquest.auth.model.RoleCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** GitHub et Google sont simulés : aucun appel réel, aucun identifiant nécessaire. */
class OAuthExchangeServiceTest {

    private static final String GITHUB_TOKEN = "https://github.com/login/oauth/access_token";
    private static final String GITHUB_USER = "https://api.github.com/user";
    private static final String GOOGLE_TOKEN = "https://oauth2.googleapis.com/token";
    private static final String GOOGLE_USER = "https://www.googleapis.com/oauth2/v3/userinfo";

    private final AuthService authService = mock(AuthService.class);
    private final AuthResponse session = mock(AuthResponse.class);
    private OAuthExchangeService service;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        service = new OAuthExchangeService(authService);
        ReflectionTestUtils.setField(service, "baseCallbackUrl", "http://localhost:8081/api/auth/oauth");
        for (String field : new String[] {"githubClientId", "githubClientSecret", "googleClientId", "googleClientSecret"}) {
            ReflectionTestUtils.setField(service, field, "test-" + field);
        }
        server = MockRestServiceServer.bindTo((RestTemplate) ReflectionTestUtils.getField(service, "restTemplate")).build();
        when(authService.socialLogin(any())).thenReturn(session);
    }

    private void expectToken(String url, String json) {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.POST))
            .andExpect(header("Accept", MediaType.APPLICATION_JSON_VALUE))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("code=the-code")))
            .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private void expectGet(String url, String json) {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.GET))
            .andExpect(header("Authorization", "Bearer abc"))
            .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private SocialAuthRequest loggedIn() {
        ArgumentCaptor<SocialAuthRequest> captor = ArgumentCaptor.forClass(SocialAuthRequest.class);
        verify(authService).socialLogin(captor.capture());
        server.verify();
        assertThat(captor.getValue().getRole()).isEqualTo(RoleCode.ROLE_STUDENT);
        return captor.getValue();
    }

    @Test
    void gitHubProfileOpensASession() {
        expectToken(GITHUB_TOKEN, "{\"access_token\":\"abc\"}");
        expectGet(GITHUB_USER, "{\"id\":42,\"login\":\"ada\",\"name\":\"Ada King Lovelace\",\"email\":\"ada@example.tn\",\"avatar_url\":\"http://a/b.png\"}");

        assertThat(service.processGitHubCallback("the-code")).isSameAs(session);

        SocialAuthRequest request = loggedIn();
        assertThat(request.getProvider()).isEqualTo(AuthProvider.GITHUB);
        assertThat(request.getProviderId()).isEqualTo("42");
        assertThat(request.getEmail()).isEqualTo("ada@example.tn");
        assertThat(request.getFirstName()).isEqualTo("Ada");
        assertThat(request.getLastName()).isEqualTo("King Lovelace");
    }

    @Test
    void gitHubPrivateEmailIsReadFromTheEmailsApi() {
        expectToken(GITHUB_TOKEN, "{\"access_token\":\"abc\"}");
        expectGet(GITHUB_USER, "{\"id\":42,\"login\":\"ada\"}");
        expectGet(GITHUB_USER + "/emails", "[{\"email\":\"old@example.tn\",\"primary\":false},{\"email\":\"ada@example.tn\",\"primary\":true,\"verified\":true}]");

        service.processGitHubCallback("the-code");

        SocialAuthRequest request = loggedIn();
        assertThat(request.getEmail()).isEqualTo("ada@example.tn");
        assertThat(request.getFirstName()).isEqualTo("ada");
        assertThat(request.getLastName()).isEqualTo("GitHub");
    }

    @Test
    void anUnverifiedGitHubEmailIsNeverUsed() {
        expectToken(GITHUB_TOKEN, "{\"access_token\":\"abc\"}");
        expectGet(GITHUB_USER, "{\"id\":42,\"login\":\"ada\"}");
        expectGet(GITHUB_USER + "/emails", "[{\"email\":\"victime@example.tn\",\"primary\":true,\"verified\":false}]");

        service.processGitHubCallback("the-code");

        assertThat(loggedIn().getEmail()).isEqualTo("ada@github.user");
    }

    @Test
    void gitHubWithoutAnyReadableEmailUsesTheLogin() {
        expectToken(GITHUB_TOKEN, "{\"access_token\":\"abc\"}");
        expectGet(GITHUB_USER, "{\"id\":42,\"login\":\"ada\"}");
        server.expect(requestTo(GITHUB_USER + "/emails")).andRespond(withServerError());

        service.processGitHubCallback("the-code");

        assertThat(loggedIn().getEmail()).isEqualTo("ada@github.user");
    }

    @Test
    void aRefusedCodeOpensNoSession() {
        expectToken(GITHUB_TOKEN, "{\"error\":\"bad_verification_code\"}");

        assertThatThrownBy(() -> service.processGitHubCallback("the-code"))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Impossible de récupérer le token GitHub");
        verify(authService, never()).socialLogin(any());
    }

    @Test
    void googleProfileOpensASession() {
        expectToken(GOOGLE_TOKEN, "{\"access_token\":\"abc\"}");
        expectGet(GOOGLE_USER, "{\"sub\":\"g-1\",\"email\":\"alan@example.tn\",\"email_verified\":true,\"given_name\":\"Alan\",\"family_name\":\"Turing\"}");

        assertThat(service.processGoogleCallback("the-code")).isSameAs(session);

        SocialAuthRequest request = loggedIn();
        assertThat(request.getProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(request.getProviderId()).isEqualTo("g-1");
        assertThat(request.getFirstName()).isEqualTo("Alan");
        assertThat(request.getLastName()).isEqualTo("Turing");
    }

    @Test
    void googleRefusesAnUnverifiedOrMissingEmail() {
        expectToken(GOOGLE_TOKEN, "{\"access_token\":\"abc\"}");
        expectGet(GOOGLE_USER, "{\"sub\":\"g-1\",\"email\":\"alan@example.tn\",\"email_verified\":false}");
        assertThatThrownBy(() -> service.processGoogleCallback("the-code")).hasMessageContaining("doit être vérifiée");

        server.reset();
        expectToken(GOOGLE_TOKEN, "{\"access_token\":\"abc\"}");
        expectGet(GOOGLE_USER, "{\"sub\":\"g-1\"}");
        assertThatThrownBy(() -> service.processGoogleCallback("the-code")).hasMessageContaining("Aucune adresse e-mail");

        verify(authService, never()).socialLogin(any());
    }

    @Test
    void anEmptyProfileIsRefused() {
        expectToken(GOOGLE_TOKEN, "{\"access_token\":\"abc\"}");
        expectGet(GOOGLE_USER, "");

        assertThatThrownBy(() -> service.processGoogleCallback("the-code")).hasMessageContaining("Profil Google inaccessible");
    }

    @Test
    void authorizeUrlsPointToTheProviderAndOurCallback() {
        assertThat(service.buildAuthorizeUrl("github")).startsWith("https://github.com/login/oauth/authorize?client_id=test-githubClientId")
            .contains("redirect_uri=http%3A%2F%2Flocalhost%3A8081%2Fapi%2Fauth%2Foauth%2Fgithub%2Fcallback");
        assertThat(service.buildAuthorizeUrl("GOOGLE")).startsWith("https://accounts.google.com/").contains("response_type=code");
        assertThatThrownBy(() -> service.buildAuthorizeUrl("myspace")).isInstanceOf(ResponseStatusException.class);

        ReflectionTestUtils.setField(service, "githubClientId", "");
        ReflectionTestUtils.setField(service, "googleClientId", "VOTRE_CLIENT_ID");
        assertThatThrownBy(() -> service.buildAuthorizeUrl("github")).hasMessageContaining("non configuré");
        assertThatThrownBy(() -> service.buildAuthorizeUrl("google")).hasMessageContaining("non configuré");
    }
}
