package tn.esprit.learnhub.marketplace.security;

import feign.RequestInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.concurrent.Executors;

/**
 * Propagation du jeton dans les appels synchrones OpenFeign (course-service, learning-journey-service).
 * <p>
 * Le marketplace appelle les autres services AU NOM de l'utilisateur : la requête sortante reprend
 * son en-tête {@code Authorization: Bearer <jeton>}. Un service protégé répondrait sinon 401.
 * <p>
 * Piège : avec le circuit breaker Resilience4j, l'appel Feign s'exécute dans un AUTRE thread,
 * où le SecurityContext (ThreadLocal) est vide. Le pool du circuit breaker est donc enveloppé
 * dans un {@link DelegatingSecurityContextExecutorService}, qui recopie le contexte de sécurité
 * du thread appelant dans le thread qui exécute l'appel.
 */
@Slf4j
@Configuration
public class FeignAuthConfig {

    @Bean
    public RequestInterceptor bearerTokenInterceptor() {
        return template -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth) {
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAuth.getToken().getTokenValue());
                log.debug("[Feign] {} {} : jeton de {} propagé", template.method(), template.path(), jwtAuth.getName());
            }
        };
    }

    @Bean
    public Customizer<Resilience4JCircuitBreakerFactory> securityContextPropagation() {
        return factory -> factory.configureExecutorService(
                new DelegatingSecurityContextExecutorService(Executors.newCachedThreadPool()));
    }
}
