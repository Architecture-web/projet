package com.skillquest.mentorship.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearer-jwt";

    @Bean
    OpenAPI mentorshipOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SkillQuest — Mentorship & Coaching Service API")
                        .version("1.0.0")
                        .description("Microservice de mentorat, créneaux de coaching et sessions d'entraide (PostgreSQL + REST Synchrone + RabbitMQ Asynchrone)"))
                .components(new Components().addSecuritySchemes(BEARER,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
