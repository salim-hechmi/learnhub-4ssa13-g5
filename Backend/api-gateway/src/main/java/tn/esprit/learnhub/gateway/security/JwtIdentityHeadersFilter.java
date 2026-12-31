package tn.esprit.learnhub.gateway.security;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Transmet l'identité du jeton Keycloak aux microservices sous forme d'en-têtes :
 * <ul>
 *   <li>{@code X-User-Id} : claim {@code learnhub_user_id} (sinon {@code sub})</li>
 *   <li>{@code X-User-Roles} : rôles du realm, ex. {@code STUDENT}</li>
 *   <li>{@code X-User-Email} : claim {@code email}</li>
 *   <li>{@code X-Student-Id} : claim {@code student_id} (identifiant numérique de learning-journey-service)</li>
 * </ul>
 * Les en-têtes envoyés par le client sont TOUJOURS supprimés : seul un jeton signé par Keycloak
 * détermine l'identité. Le jeton lui-même (Authorization: Bearer) est transmis tel quel.
 */
@Component
public class JwtIdentityHeadersFilter implements GlobalFilter, Ordered {

    static final List<String> IDENTITY_HEADERS = List.of("X-User-Id", "X-User-Roles", "X-User-Email", "X-Student-Id");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(principal -> withIdentity(exchange, ((JwtAuthenticationToken) principal).getToken()))
                .switchIfEmpty(Mono.fromSupplier(() -> withIdentity(exchange, null)))
                .flatMap(chain::filter);
    }

    private ServerWebExchange withIdentity(ServerWebExchange exchange, Jwt jwt) {
        // Copie modifiable des en-têtes (ceux de la requête entrante sont en lecture seule)
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(exchange.getRequest().getHeaders());
        IDENTITY_HEADERS.forEach(headers::remove);
        if (jwt != null) {
            String userId = jwt.getClaimAsString("learnhub_user_id");
            headers.set("X-User-Id", userId != null ? userId : jwt.getSubject());
            headers.set("X-User-Roles", String.join(",", KeycloakRoleConverter.realmRoles(jwt)));
            if (jwt.getClaimAsString("email") != null) {
                headers.set("X-User-Email", jwt.getClaimAsString("email"));
            }
            if (jwt.getClaimAsString("student_id") != null) {
                headers.set("X-Student-Id", jwt.getClaimAsString("student_id"));
            }
        }
        ServerHttpRequest request = new ServerHttpRequestDecorator(exchange.getRequest()) {
            @Override
            public HttpHeaders getHeaders() {
                return HttpHeaders.readOnlyHttpHeaders(headers);
            }
        };
        return exchange.mutate().request(request).build();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }
}
