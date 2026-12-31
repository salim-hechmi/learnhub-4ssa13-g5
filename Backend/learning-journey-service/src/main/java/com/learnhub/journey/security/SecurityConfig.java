package com.learnhub.journey.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learnhub.journey.exception.ErrorResponse;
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
import java.time.LocalDateTime;

/**
 * Resource server OAuth2 : chaque requête /api/** doit porter un jeton Keycloak valide (sinon 401).
 * Les opérations de back-office exigent un rôle (sinon 403). La Gateway contrôle déjà le jeton ; le service
 * le contrôle aussi, car il reste joignable directement sur son port.
 * <p>
 * La règle « un étudiant n'agit que sur SES inscriptions » dépend des données : voir {@link StudentAccessGuard}.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${journey.security.enabled:true}")
    private boolean securityEnabled;

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper mapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())   // API sans cookie de session : le CSRF ne s'applique pas
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (!securityEnabled) {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/actuator/**").hasRole("ADMIN")
                        .requestMatchers("/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                                "/", "/index.html", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/enrollments").hasAnyRole("ADMIN", "INSTRUCTOR")
                        .requestMatchers(HttpMethod.PUT, "/api/enrollments/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/enrollments/*").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter()))
                        .authenticationEntryPoint((req, res, e) -> write(mapper, req, res, HttpStatus.UNAUTHORIZED,
                                "Jeton Keycloak absent, expiré ou invalide"))
                        .accessDeniedHandler((req, res, e) -> write(mapper, req, res, HttpStatus.FORBIDDEN,
                                "Rôle insuffisant pour cette opération")));
        return http.build();
    }

    /** realm_access.roles (Keycloak) -> ROLE_* (Spring). */
    @Bean
    JwtAuthenticationConverter jwtAuthConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        converter.setPrincipalClaimName("preferred_username");
        return converter;
    }

    private static void write(ObjectMapper mapper, HttpServletRequest req, HttpServletResponse res,
                              HttpStatus status, String message) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        mapper.writeValue(res.getOutputStream(), new ErrorResponse(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), message, req.getRequestURI()));
    }
}
