package com.learnhub.community.controller;

import com.learnhub.community.config.KeycloakJwtAuthenticationConverter;
import com.learnhub.community.config.CorsConfig;
import com.learnhub.community.config.SecurityConfig;
import com.learnhub.community.messaging.CommunityEventProducer;
import com.learnhub.community.model.CourseReview;
import com.learnhub.community.model.ModerationStatus;
import com.learnhub.community.repository.CourseReviewRepository;
import com.learnhub.community.service.EnrollmentVerificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CommunityFeedbackController.class)
@Import({SecurityConfig.class, CorsConfig.class})
@TestPropertySource(properties = {
        "security.enabled=true",
        "security.keycloak.client-id=community-service",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:8180/realms/LearnHub_Realm",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:8180/realms/LearnHub_Realm/protocol/openid-connect/certs"
})
class SecurityRoleAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CourseReviewRepository repository;

    @MockitoBean
    private EnrollmentVerificationService enrollmentVerificationService;

    @MockitoBean
    private CommunityEventProducer eventProducer;

    @Test
    void extractsKeycloakClientRoles() {
        Jwt token = Jwt.withTokenValue("mock")
                .header("alg", "none")
                .claim("preferred_username", "ahmed")
                .claim("resource_access", Map.of("community-service", Map.of("roles", List.of("admin", "user"))))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        KeycloakJwtAuthenticationConverter converter = new KeycloakJwtAuthenticationConverter("community-service");
        var auth = converter.convert(token);

        var authorities = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        assertTrue(authorities.contains("ROLE_ADMIN"));
        assertTrue(authorities.contains("ROLE_USER"));
    }

    @Test
    void forbidsModerationForUserRole() throws Exception {
        mockMvc.perform(patch("/api/reviews/rev_1/moderate?status=APPROVED")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsModerationForAdminRole() throws Exception {
        CourseReview review = new CourseReview();
        review.setId("rev_1");
        review.setCourseTitle("AWD");
        review.setModerationStatus(ModerationStatus.PENDING);

        when(repository.findById("rev_1")).thenReturn(Optional.of(review));
        when(repository.save(any(CourseReview.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(patch("/api/reviews/rev_1/moderate?status=APPROVED")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderationStatus").value("APPROVED"));
    }

    @Test
    void allowsCorsPreflightForFrontOfficeOriginOnly() throws Exception {
        mockMvc.perform(options("/api/reviews/rev_1/moderate")
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "PATCH")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"))
                .andExpect(header().string(
                        "Access-Control-Allow-Methods",
                        "GET,POST,PUT,PATCH,DELETE,OPTIONS"));
    }

    @Test
    void rejectsCorsPreflightFromOtherOrigin() throws Exception {
        mockMvc.perform(options("/api/reviews")
                        .header("Origin", "http://localhost:5500")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
