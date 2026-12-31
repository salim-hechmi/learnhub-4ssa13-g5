package com.learnhub.course.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Propagation du jeton dans les appels SYNCHRONES (OpenFeign).
 * <p>
 * Quand course-service appelle marketplace / community / learning-journey, la requête sortante emporte
 * le jeton JWT de l'utilisateur courant : l'identité traverse toute la chaîne
 * (Gateway -> course-service -> marketplace-service ...), sinon le service appelé répondrait 401.
 * <p>
 * Fonctionne aussi dans les consommateurs RabbitMQ : {@link RabbitTokenPropagationConfig} y restaure
 * le contexte de sécurité à partir du jeton transporté dans le message.
 */
@Configuration
public class FeignAuthConfig {

    @Bean
    public RequestInterceptor bearerTokenInterceptor() {
        return template -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth && !template.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAuth.getToken().getTokenValue());
            }
        };
    }
}
