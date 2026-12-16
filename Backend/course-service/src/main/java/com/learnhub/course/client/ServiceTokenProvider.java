package com.learnhub.course.client;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Instant;

/**
 * Jeton du COMPTE DE SERVICE de course-service (Keycloak, flux client_credentials, rôle ADMIN).
 * <p>
 * Deux types d'appels sortants :
 * <ul>
 *   <li>Données de l'utilisateur (ex. a-t-il acheté ce cours ?) : on propage SON jeton ({@code FeignAuthConfig}).</li>
 *   <li>Agrégats de back-office (toutes les commandes d'un cours, pour un rapport de revenus ou de santé) :
 *       l'utilisateur n'y a pas accès directement dans le marketplace. course-service vérifie d'abord ses droits
 *       (INSTRUCTOR / ADMIN, voir SecurityConfig), puis interroge le marketplace avec SON PROPRE jeton.</li>
 * </ul>
 * Le jeton est mis en cache jusqu'à 30 s avant son expiration. Sans secret configuré (lancement local sans
 * Keycloak), {@link #authorizationHeader()} renvoie null et l'appel part sans ce jeton.
 */
@Component
@Slf4j
public class ServiceTokenProvider {

    private final RestClient restClient = RestClient.create();

    @Value("${learnhub.service-account.token-uri:http://localhost:8180/realms/learnhub/protocol/openid-connect/token}")
    private String tokenUri;
    @Value("${learnhub.service-account.client-id:course-service}")
    private String clientId;
    @Value("${learnhub.service-account.client-secret:}")
    private String clientSecret;

    private String token;
    private Instant expiresAt = Instant.EPOCH;

    /** Valeur de l'en-tête Authorization ("Bearer ...") ou null si le compte de service n'est pas disponible. */
    public synchronized String authorizationHeader() {
        if (!StringUtils.hasText(clientSecret)) {
            return null;
        }
        if (token == null || Instant.now().isAfter(expiresAt)) {
            try {
                MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
                form.add("grant_type", "client_credentials");
                form.add("client_id", clientId);
                form.add("client_secret", clientSecret);
                JsonNode res = restClient.post().uri(tokenUri)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form).retrieve().body(JsonNode.class);
                token = res.get("access_token").asText();
                expiresAt = Instant.now().plusSeconds(Math.max(30, res.path("expires_in").asLong(300) - 30));
                log.debug("Jeton du compte de service {} obtenu", clientId);
            } catch (RuntimeException e) {
                log.warn("Jeton du compte de service {} indisponible : {}", clientId, e.getMessage());
                return null;
            }
        }
        return "Bearer " + token;
    }
}
