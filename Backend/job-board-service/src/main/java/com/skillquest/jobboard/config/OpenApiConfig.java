package com.skillquest.jobboard.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

import org.springframework.context.annotation.Configuration;

/**
 * Documentation Swagger : déclare l'authentification par JWT (bouton « Authorize »)
 * pour pouvoir tester depuis l'interface les routes protégées.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "SkillQuest - Job Board & Recruitment API", version = "1.0.0",
                description = "Offres d'emploi, recommandations selon les badges et candidatures"),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT",
        description = "JWT émis par auth-service (champ sub = identifiant, champ roles = rôles)")
public class OpenApiConfig {
}
