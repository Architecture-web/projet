package com.skillquest.auth.controller;

import com.skillquest.auth.dto.SocialAuthRequest;
import com.skillquest.auth.event.UserReportedAbuseEvent;
import com.skillquest.auth.messaging.AbuseReportListener;
import com.skillquest.auth.service.AuthService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/** Ces deux routes agissent sur n'importe quel compte sans preuve d'identité : fermées par défaut. */
class AuthControllerDemoEndpointsTest {

    private final AuthService authService = mock(AuthService.class);
    private final AbuseReportListener listener = mock(AbuseReportListener.class);
    private final AuthController controller = new AuthController(authService, listener, false);

    @Test
    void demoEndpointsAreClosedByDefault() {
        assertThatThrownBy(() -> controller.socialAuth(new SocialAuthRequest())).hasMessageContaining("403");
        assertThatThrownBy(() -> controller.simulateAbuseReport(new UserReportedAbuseEvent())).hasMessageContaining("403");
        verifyNoInteractions(authService, listener);
    }
}
