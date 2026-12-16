package tn.esprit.learnhub.marketplace.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sécurité de marketplace-service (application servlet / Spring MVC).
 * <ul>
 *   <li>Chaque requête /api/** doit porter un jeton Keycloak valide (signature + émetteur) : sinon 401.</li>
 *   <li>Les opérations du back office exigent le rôle ADMIN : sinon 403.</li>
 *   <li>Actuator (healthcheck Docker, Eureka) et Swagger restent publics.</li>
 * </ul>
 * La Gateway fait déjà ce contrôle ; le service le refait (défense en profondeur), ce qui le protège
 * aussi d'un appel direct sur son port.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String[] PUBLIC = {"/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};

    @Value("${marketplace.security.enabled:true}")
    private boolean securityEnabled;

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper mapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (!securityEnabled) {
            // Tests d'intégration uniquement (marketplace.security.enabled=false)
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        http
                .authorizeHttpRequests(auth -> auth
                        // Actions Actuator (refresh du Config Server, niveau des logs) : réservées à l'administrateur
                        .requestMatchers(HttpMethod.POST, "/actuator/**").hasRole("ADMIN")
                        .requestMatchers(PUBLIC).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/orders", "/api/orders/stats", "/api/payments",
                                "/api/payments/*", "/api/invoices", "/api/invoices/number/**",
                                "/api/library/students/**", "/api/waitlist/courses/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/orders/*/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/refund").hasRole("ADMIN")
                        .requestMatchers("/api/instructors/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter()))
                        .authenticationEntryPoint((req, res, e) -> error(mapper, req, res, HttpStatus.UNAUTHORIZED,
                                "Jeton Keycloak absent, expiré ou invalide"))
                        .accessDeniedHandler((req, res, e) -> error(mapper, req, res, HttpStatus.FORBIDDEN,
                                "Rôle insuffisant pour cette opération")));
        return http.build();
    }

    /** Rôles du realm (realm_access.roles) -> autorités ROLE_* ; le nom de l'utilisateur = preferred_username. */
    @Bean
    JwtAuthenticationConverter jwtAuthConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        converter.setPrincipalClaimName("preferred_username");
        return converter;
    }

    private static void error(ObjectMapper mapper, HttpServletRequest req, HttpServletResponse res,
                              HttpStatus status, String message) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        body.put("path", req.getRequestURI());
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        if (status == HttpStatus.UNAUTHORIZED) {
            res.setHeader("WWW-Authenticate", "Bearer realm=\"learnhub\"");
        }
        mapper.writeValue(res.getOutputStream(), body);
    }
}
