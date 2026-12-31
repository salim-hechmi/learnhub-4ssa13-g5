package com.learnhub.community.controller;

import com.learnhub.community.config.SecurityConfig;
import com.learnhub.community.repository.CourseReviewRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CourseReviewsByCourseController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "security.enabled=true",
        "security.keycloak.client-id=community-service",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:8180/realms/LearnHub_Realm",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:8180/realms/LearnHub_Realm/protocol/openid-connect/certs"
})
class CourseReviewsByCourseControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CourseReviewRepository repository;

    @Test
    void rejectsUnauthenticatedRequestWith401() throws Exception {
        mockMvc.perform(get("/api/courses/course-001/reviews"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listsReviewsUsingGatewayRouteWithValidJwt() throws Exception {
        when(repository.findByCourseId("course-001")).thenReturn(List.of());

        mockMvc.perform(get("/api/courses/course-001/reviews").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(repository).findByCourseId("course-001");
    }
}
