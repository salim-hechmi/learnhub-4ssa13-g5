package com.learnhub.community.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configuration OpenAPI / Swagger avec support Bearer JWT Keycloak (Atelier n°6 + Chapitre 8). */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI communityOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("LearnHub — Community & Feedback API")
                        .version("1.0.0")
                        .description("Microservice Spring Boot (MySQL, Eureka, API Gateway, OpenFeign + Resilience4j, RabbitMQ, Keycloak OAuth2/JWT)")
                        .contact(new Contact().name("Équipe LearnHub AWD")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Collez ici l'access token JWT délivré par Keycloak (realm LearnHub_Realm).")));
    }
}
