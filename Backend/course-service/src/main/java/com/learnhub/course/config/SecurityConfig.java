package com.learnhub.course.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Sécurité du course-service : Resource Server OAuth2 qui valide les jetons JWT émis par Keycloak.
 * <p>
 * Rôles du realm "learnhub" : STUDENT, INSTRUCTOR, ADMIN (convertis en ROLE_STUDENT, ROLE_INSTRUCTOR, ROLE_ADMIN).
 * <ul>
 *   <li>Public : Actuator, Swagger, consultation du catalogue (GET cours / catégories) et le prix d'un cours
 *       (appelé en interne par marketplace-service).</li>
 *   <li>INSTRUCTOR ou ADMIN : création / modification / publication de cours, chapitres et leçons,
 *       rapport de revenus d'un instructeur.</li>
 *   <li>ADMIN : toute suppression (DELETE), gestion des catégories, analytics (bestsellers, cours signalés).</li>
 *   <li>Tout le reste (accès au contenu, recommandations, rapport de santé...) : utilisateur authentifié.</li>
 * </ul>
 * Désactivable pour un lancement local sans Keycloak : {@code learnhub.security.enabled=false}.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] PUBLIC_DOCS = {
            "/actuator/**", "/api-docs/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"
    };

    @Value("${learnhub.security.enabled:true}")
    private boolean securityEnabled;

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (!securityEnabled) {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        http.authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_DOCS).permitAll()
                        // Catalogue public
                        .requestMatchers(HttpMethod.GET, "/api/courses", "/api/courses/*",
                                "/api/courses/*/pricing", "/api/categories", "/api/categories/*").permitAll()
                        // Administration
                        .requestMatchers(HttpMethod.DELETE, "/api/**").hasRole("ADMIN")
                        .requestMatchers("/api/courses/analytics/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/categories/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/categories/**").hasRole("ADMIN")
                        // Espace instructeur
                        .requestMatchers("/api/courses/instructor/*/revenue-report").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/courses/**", "/api/chapters/**", "/api/lessons/**")
                        .hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/courses/**", "/api/chapters/**", "/api/lessons/**")
                        .hasAnyRole("INSTRUCTOR", "ADMIN")
                        // Tout le reste : jeton valide exigé
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter())));
        return http.build();
    }

    /**
     * Keycloak place les rôles du realm dans le claim {@code realm_access.roles} ;
     * Spring attend des autorités préfixées par {@code ROLE_} (ADMIN -> ROLE_ADMIN).
     */
    @Bean
    public Converter<Jwt, AbstractAuthenticationToken> jwtAuthConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfig::extractRealmRoles);
        // Le "nom" de l'utilisateur authentifié = preferred_username (lisible dans les logs)
        converter.setPrincipalClaimName("preferred_username");
        return converter;
    }

    @SuppressWarnings("unchecked")
    static Collection<GrantedAuthority> extractRealmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaim("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?>)) {
            return List.of();
        }
        return ((Collection<String>) realmAccess.get("roles")).stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .collect(Collectors.toList());
    }
}
