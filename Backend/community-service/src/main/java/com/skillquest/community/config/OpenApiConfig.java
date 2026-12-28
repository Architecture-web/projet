package com.skillquest.community.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation OpenAPI / Swagger UI (/swagger-ui.html).
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI communityOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SkillQuest - Community, Study Groups & Resource Sharing Service")
                        .version("1.0.0")
                        .description("""
                                Microservice 5 (Port 8086) - Responsable : Anas (Étudiant 6).
                                - Forum d'entraide Q&A avec commentaires imbriqués, votes et résolution.
                                - Groupes d'étude et partage de ressources entre apprenants.
                                - Signalement d'abus (publie UserReportedAbuseEvent sur RabbitMQ) et promotion de mentors certifiés (consomme BadgeUnlockedEvent).""")
                        .contact(new Contact().name("Community service - SkillQuest")))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("JWT émis par auth-service (POST /api/auth/login)")));
    }
}
