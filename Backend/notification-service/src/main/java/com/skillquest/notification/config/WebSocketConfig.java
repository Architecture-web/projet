package com.skillquest.notification.config;

import com.skillquest.notification.realtime.JwtHandshakeInterceptor;
import com.skillquest.notification.realtime.NotificationWebSocketHandler;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final NotificationWebSocketHandler handler;
    private final JwtDecoder jwtDecoder;

    public WebSocketConfig(NotificationWebSocketHandler handler, JwtDecoder jwtDecoder) {
        this.handler = handler;
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/notifications")
                .addInterceptors(new JwtHandshakeInterceptor(jwtDecoder))
                .setAllowedOriginPatterns("*");
    }
}
