package tn.esprit.learnhub.assessment.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI assessmentOpenApi() {
        return new OpenAPI()
                .info(new Info().title("LearnHub - Assessment API").version("1.0.0")
                        .description("Quiz, tentatives, scores et certificats. Port 8084, base learnhub_assessment_db."))
                // URL relative : le bouton Try it out passe par la Gateway quand la page vient de la Gateway
                .addServersItem(new Server().url("/").description("Hôte courant"))
                .addSecurityItem(new SecurityRequirement().addList("keycloak"))
                .components(new Components().addSecuritySchemes("keycloak",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
