package tn.esprit.learnhub.gateway.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * Sécurité de l'API Gateway (application réactive WebFlux, d'où {@code @EnableWebFluxSecurity}).
 * <ul>
 *   <li>Toute route {@code /api/**} exige un jeton Keycloak valide : sans jeton, 401.</li>
 *   <li>Règles par rôle appliquées dès l'entrée (403 si le rôle manque). Les services les revérifient.</li>
 *   <li>Actuator, Swagger et la documentation OpenAPI restent publics.</li>
 * </ul>
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
        http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .authorizeExchange(ex -> ex
                        .pathMatchers(HttpMethod.OPTIONS).permitAll()
                        .pathMatchers("/actuator/**", "/fallback/**",
                                "/v3/api-docs/**", "/docs/**", "/swagger-ui/**", "/swagger-ui.html", "/webjars/**")
                        .permitAll()
                        // assessment-service : un recruteur vérifie un certificat sans compte
                        .pathMatchers(HttpMethod.GET, "/api/certificates/verify/*").permitAll()
                        // marketplace-service : back office réservé à l'administrateur
                        .pathMatchers(HttpMethod.GET, "/api/orders", "/api/orders/stats",
                                "/api/payments", "/api/invoices", "/api/library/students/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PATCH, "/api/orders/*/status").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.POST, "/api/orders/*/refund").hasRole("ADMIN")
                        // course-service : seuls le formateur et l'administrateur créent, modifient, publient
                        .pathMatchers(HttpMethod.POST, "/api/courses/**", "/api/categories/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .pathMatchers(HttpMethod.PUT, "/api/courses/**", "/api/categories/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .pathMatchers(HttpMethod.DELETE, "/api/courses/**", "/api/categories/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                        // live-session-service : l'étudiant s'inscrit et demande un mentorat,
                        // seuls le formateur et l'administrateur planifient, modifient ou suppriment une séance
                        .pathMatchers(HttpMethod.POST, "/api/live-sessions/*/inscriptions").authenticated()
                        .pathMatchers(HttpMethod.DELETE, "/api/live-sessions/*/inscriptions/*").authenticated()
                        .pathMatchers(HttpMethod.POST, "/api/live-sessions").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .pathMatchers(HttpMethod.PUT, "/api/live-sessions/*").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .pathMatchers(HttpMethod.PATCH, "/api/live-sessions/*/statut").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .pathMatchers(HttpMethod.DELETE, "/api/live-sessions/*").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .pathMatchers(HttpMethod.PATCH, "/api/mentorats/*/confirmer", "/api/mentorats/*/terminer")
                        .hasAnyRole("INSTRUCTOR", "ADMIN")
                        // rapport de ventes : formateur ou administrateur
                        .pathMatchers("/api/instructors/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter()))
                        .authenticationEntryPoint((exchange, e) -> json(exchange, HttpStatus.UNAUTHORIZED,
                                "Jeton Keycloak absent, expiré ou invalide (en-tête Authorization: Bearer ...)"))
                        .accessDeniedHandler((exchange, e) -> json(exchange, HttpStatus.FORBIDDEN,
                                "Rôle insuffisant pour cette opération")));
        return http.build();
    }

    /** Rôles Keycloak (realm_access.roles) -> autorités Spring ROLE_*, en version réactive. */
    @Bean
    ReactiveJwtAuthenticationConverterAdapter jwtAuthConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        converter.setPrincipalClaimName("preferred_username");
        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }

    private static Mono<Void> json(ServerWebExchange exchange, HttpStatus status, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        if (status == HttpStatus.UNAUTHORIZED) {
            response.getHeaders().set("WWW-Authenticate", "Bearer realm=\"learnhub\"");
        }
        // Même format que les erreurs des microservices : { timestamp, status, error, message, path }
        String body = "{\"timestamp\":\"%s\",\"status\":%d,\"error\":\"%s\",\"message\":\"%s\",\"path\":\"%s\"}".formatted(
                java.time.Instant.now(), status.value(), status.getReasonPhrase(), message, exchange.getRequest().getPath().value());
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
    }
}
