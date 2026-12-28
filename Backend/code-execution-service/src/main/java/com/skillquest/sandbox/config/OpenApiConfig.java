package com.skillquest.sandbox.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Documentation OpenAPI (Swagger UI : /swagger-ui.html). Bouton Authorize : coller le JWT de auth-service. */
@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info().title("SkillQuest - Code Execution & Sandbox Service").version("1.0.0").description("Execution du code des apprenants dans des conteneurs Docker ephemeres et evaluation par cas de test."))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("JWT emis par auth-service (POST /api/auth/login)")));
    }
}
