package com.learnhub.course;

import com.learnhub.course.config.SecurityConfig;
import com.learnhub.course.controller.CourseInsightController;
import com.learnhub.course.service.business.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Vérifie les règles d'accès Keycloak du course-service (sans Keycloak : jetons simulés).
 * Résultats attendus identiques au tableau du guide : 401 sans jeton, 403 rôle insuffisant, 200 sinon.
 */
@WebMvcTest(controllers = CourseInsightController.class)
@Import(SecurityConfig.class)
class SecurityRulesTest {

    @Autowired
    MockMvc mvc;

    @MockBean JwtDecoder jwtDecoder;
    @MockBean CourseAccessService accessService;
    @MockBean InstructorRevenueService revenueService;
    @MockBean CourseHealthService healthService;
    @MockBean StudentRecommendationService recommendationService;
    @MockBean CourseStatsService statsService;
    @MockBean CourseQualityService qualityService;

    @Test
    void sansJeton_401() throws Exception {
        mvc.perform(get("/api/courses/1/health-report")).andExpect(status().isUnauthorized());
    }

    @Test
    void etudiant_peutConsulterSesRecommandations_200() throws Exception {
        mvc.perform(get("/api/courses/recommendations/s1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk());
    }

    @Test
    void etudiant_rapportRevenusInstructeur_403() throws Exception {
        mvc.perform(get("/api/courses/instructor/instr-nawres/revenue-report")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void instructeur_rapportRevenus_200() throws Exception {
        mvc.perform(get("/api/courses/instructor/instr-nawres/revenue-report")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_INSTRUCTOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void analytics_reserveAdmin() throws Exception {
        mvc.perform(get("/api/courses/analytics/flagged")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_INSTRUCTOR"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/courses/analytics/flagged")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void rolesKeycloak_convertisEnRolesSpring() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none")
                .claim("preferred_username", "admin")
                .claim("realm_access", Map.of("roles", List.of("ADMIN", "STUDENT")))
                .build();
        var auth = new SecurityConfig().jwtAuthConverter().convert(jwt);
        assertThat(auth.getName()).isEqualTo("admin");
        assertThat(auth.getAuthorities()).extracting("authority")
                .containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_STUDENT");
    }
}
