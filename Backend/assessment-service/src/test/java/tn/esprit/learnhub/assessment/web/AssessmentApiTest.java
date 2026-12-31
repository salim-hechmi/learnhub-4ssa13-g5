package tn.esprit.learnhub.assessment.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tn.esprit.learnhub.assessment.client.EnrollmentStatus;
import tn.esprit.learnhub.assessment.client.JourneyClient;
import tn.esprit.learnhub.assessment.exception.JourneyUnavailableException;
import tn.esprit.learnhub.assessment.repository.OutboxRepository;

/** Parcours complet par HTTP, avec H2 et un Journey simule. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssessmentApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired OutboxRepository outbox;
    @Autowired JdbcTemplate jdbc;
    @MockBean JourneyClient journey;

    @BeforeEach
    void setUp() {
        enrolled(true);
    }

    @Test
    void sansJeton401EtMauvaisRole403() throws Exception {
        mvc.perform(get("/api/quizzes")).andExpect(status().isUnauthorized());
        mvc.perform(json(post("/api/quizzes"), quizBody(1)).with(student("e1"))).andExpect(status().isForbidden());
    }

    @Test
    void creationInvalide400() throws Exception {
        mvc.perform(json(post("/api/quizzes"), "{\"title\":\"\"}").with(instructor("f1")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.title").exists());
    }

    @Test
    void lEtudiantNeVoitNiLeBrouillonNiLesBonnesReponses() throws Exception {
        long id = createQuiz(3, false);
        mvc.perform(get("/api/quizzes/" + id).with(student("e1"))).andExpect(status().isNotFound());
        publish(id);
        String body = mvc.perform(get("/api/quizzes/" + id).with(student("e1"))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("correct");
        mvc.perform(get("/api/quizzes/" + id + "/edition").with(student("e1"))).andExpect(status().isForbidden());
    }

    @Test
    void reussiteEmetUnCertificatVerifiableEtUnEvenement() throws Exception {
        long id = createQuiz(3, true);
        long before = outbox.countByPublishedAtIsNull();
        JsonNode attempt = read(submit(id, "gagnant", true).andExpect(status().isCreated())
                .andExpect(header().exists("Location")).andExpect(jsonPath("$.score").value(100)));
        String code = attempt.at("/certificate/code").asText();
        long certificateId = attempt.at("/certificate/id").asLong();

        assertThat(outbox.countByPublishedAtIsNull()).isEqualTo(before + 1);
        mvc.perform(get("/api/certificates/verify/" + code)).andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(true));
        mvc.perform(get("/api/certificates/" + certificateId).with(student("autre"))).andExpect(status().isNotFound());
        byte[] pdf = mvc.perform(get("/api/certificates/" + certificateId + "/pdf").with(student("gagnant")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");

        submit(id, "gagnant", true).andExpect(status().isConflict());

        // Fraude : on modifie le score directement en base
        jdbc.update("update certificate set score = 42 where id = ?", certificateId);
        mvc.perform(get("/api/certificates/verify/" + code)).andExpect(jsonPath("$.valid").value(false));
    }

    @Test
    void echecPuisTentativesEpuisees() throws Exception {
        long id = createQuiz(1, true);
        submit(id, "e2", false).andExpect(status().isCreated())
                .andExpect(jsonPath("$.passed").value(false))
                .andExpect(jsonPath("$.certificate").doesNotExist())
                .andExpect(jsonPath("$.topicsToReview[0]").value("Eureka"));
        submit(id, "e2", true).andExpect(status().isConflict());
        mvc.perform(get("/api/quizzes/" + id + "/stats").with(instructor("f1")))
                .andExpect(jsonPath("$.attempts").value(1)).andExpect(jsonPath("$.passRate").value(0.0));
        mvc.perform(get("/api/attempts/students/e2/results").with(student("e2"))).andExpect(jsonPath("$.quizzes[0].topicsToReview[0]").value("Eureka"));
        mvc.perform(get("/api/attempts/students/e2/results").with(student("e1"))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/quizzes/" + id).with(instructor("f1"))).andExpect(status().isConflict());
    }

    @Test
    void nonInscrit403EtPanneJourney503SansRienEnregistrer() throws Exception {
        long id = createQuiz(3, true);
        enrolled(false);
        submit(id, "e3", true).andExpect(status().isForbidden());
        when(journey.check(any(), any(), any(), any())).thenThrow(new JourneyUnavailableException());
        submit(id, "e3", true).andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "10"));
        mvc.perform(get("/api/attempts/me").with(student("e3"))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void unFormateurNeModifiePasLeQuizDUnAutre() throws Exception {
        long id = createQuiz(3, false);
        mvc.perform(json(put("/api/quizzes/" + id), quizBody(2)).with(instructor("f2"))).andExpect(status().isForbidden());
        mvc.perform(json(put("/api/quizzes/" + id), quizBody(2)).with(instructor("f1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.maxAttempts").value(2)).andExpect(jsonPath("$.questions[0].id").isNumber());
        mvc.perform(delete("/api/quizzes/" + id).with(instructor("f1"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/quizzes/" + id).with(instructor("f1"))).andExpect(status().isNotFound());
    }

    // ---------- outils ----------

    private void enrolled(boolean value) {
        when(journey.check(any(), any(), any(), any())).thenReturn(new EnrollmentStatus(value));
    }

    private long createQuiz(int maxAttempts, boolean published) throws Exception {
        long id = read(mvc.perform(json(post("/api/quizzes"), quizBody(maxAttempts)).with(instructor("f1")))
                .andExpect(status().isCreated())).get("id").asLong();
        if (published) {
            publish(id);
        }
        return id;
    }

    private void publish(long id) throws Exception {
        mvc.perform(json(patch("/api/quizzes/" + id + "/status"), "{\"status\":\"PUBLISHED\"}").with(instructor("f1")))
                .andExpect(status().isOk());
    }

    private ResultActions submit(long quizId, String studentId, boolean right) throws Exception {
        JsonNode question = read(mvc.perform(get("/api/quizzes/" + quizId + "/edition").with(instructor("f1")))).at("/questions/0");
        long choice = question.at("/choices/" + (right ? 0 : 1) + "/id").asLong();
        String body = "{\"answers\":[{\"questionId\":%d,\"choiceIds\":[%d]}]}".formatted(question.get("id").asLong(), choice);
        return mvc.perform(json(post("/api/quizzes/" + quizId + "/attempts"), body).with(student(studentId)));
    }

    private JsonNode read(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private static String quizBody(int maxAttempts) {
        return """
                {"courseId":1,"title":"Eureka","passScore":80,"maxAttempts":%d,"timeLimitMinutes":5,"questions":[
                  {"text":"Port par defaut ?","points":1,"topic":"Eureka","choices":[
                    {"text":"8761","correct":true},{"text":"3306","correct":false}]}]}
                """.formatted(maxAttempts);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static RequestPostProcessor student(String id) {
        return user(id, "ROLE_STUDENT");
    }

    private static RequestPostProcessor instructor(String id) {
        return user(id, "ROLE_INSTRUCTOR");
    }

    private static RequestPostProcessor user(String id, String role) {
        return jwt().jwt(j -> j.subject(id).claim("name", "Nom " + id)).authorities(new SimpleGrantedAuthority(role));
    }
}
