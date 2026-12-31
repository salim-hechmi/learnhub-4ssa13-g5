package com.learnhub.community.config;

import com.learnhub.community.exception.ExternalServiceException;
import com.learnhub.community.exception.NotFoundException;
import feign.RequestInterceptor;
import feign.Retryer;
import feign.codec.ErrorDecoder;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

/**
 * Configuration OpenFeign (Cours Communication Synchrone + Chapitre 8 Sécurité) :
 * - Propagation de l'en-tête X-Correlation-Id via RequestInterceptor
 * - Propagation automatique du jeton JWT Keycloak (Authorization: Bearer ...) vers les microservices appelés
 * - Retryer avec backoff exponentiel (uniquement pour les appels GET idempotents)
 * - ErrorDecoder traduisant 404 et 5xx en exceptions métier claires
 */
@Configuration
public class FeignConfig {

    public static final String CORRELATION_HEADER = "X-Correlation-Id";
    public static final String MDC_CID_KEY = "cid";

    @Bean
    public RequestInterceptor correlationAndJwtInterceptor() {
        return template -> {
            String cid = MDC.get(MDC_CID_KEY);
            if (cid == null || cid.isBlank()) {
                cid = UUID.randomUUID().toString();
            }
            template.header(CORRELATION_HEADER, cid);

            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuth) {
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAuth.getToken().getTokenValue());
            }
        };
    }

    @Bean
    public Retryer feignRetryer() {
        // 3 tentatives au total, 100 ms initial puis x1.5, max 1 s (appels GET idempotents)
        return new Retryer.Default(100, 1000, 3);
    }

    @Bean
    public ErrorDecoder feignErrorDecoder() {
        ErrorDecoder defaultDecoder = new ErrorDecoder.Default();
        return (methodKey, response) -> {
            int status = response.status();
            if (status == 404) {
                return new NotFoundException("Ressource distante introuvable via " + methodKey);
            }
            if (status >= 500) {
                return new ExternalServiceException(methodKey, status,
                        "Erreur serveur distante (" + status + ") sur " + methodKey);
            }
            return defaultDecoder.decode(methodKey, response);
        };
    }
}
