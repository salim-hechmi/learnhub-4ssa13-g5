package tn.esprit.learnhub.marketplace.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.marketplace.dto.response.CourseCurriculumResponse;
import tn.esprit.learnhub.marketplace.dto.response.CoursePricingResponse;
import tn.esprit.learnhub.marketplace.dto.response.CourseSummaryResponse;
import tn.esprit.learnhub.marketplace.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Catalogue simulé, actif avec les profils "standalone" (Postman, sans Eureka) et "local"
 * (enregistré dans Eureka, mais sans dépendre de course-service tant qu'il n'est pas prêt).
 * Sans profil, c'est le vrai client Feign vers course-service qui est utilisé.
 */
@Slf4j
@Primary
@Component
@Profile({"standalone", "local"})
public class StandaloneCourseClient implements CourseClient {

    static final String INSTRUCTOR_WEB = "instructor-0001";
    static final String INSTRUCTOR_DATA = "instructor-0002";

    private record SimCourse(CoursePricingResponse pricing, String instructorId, String category, int lessons, int minutes) {
    }

    private static final Map<Long, SimCourse> CATALOG = Map.of(
            1L, sim(1, "Développement web : HTML, CSS et JavaScript", "59.00", "PUBLISHED", INSTRUCTOR_WEB, "Développement", 20, 600),
            2L, sim(2, "Python pour débutants", "45.00", "PUBLISHED", INSTRUCTOR_DATA, "Programmation", 15, 420),
            3L, sim(3, "Bases de données et SQL", "39.00", "PUBLISHED", INSTRUCTOR_DATA, "Données", 12, 360),
            4L, sim(4, "React : créer des interfaces modernes", "69.00", "PUBLISHED", INSTRUCTOR_WEB, "Développement", 24, 720),
            5L, sim(5, "Excel pour la gestion de données", "35.00", "PUBLISHED", INSTRUCTOR_DATA, "Bureautique", 10, 240),
            6L, sim(6, "Anglais professionnel (niveau B2)", "55.00", "PUBLISHED", "instructor-0003", "Langues", 18, 540),
            7L, sim(7, "Introduction au Machine Learning", "89.00", "DRAFT", INSTRUCTOR_DATA, "Intelligence artificielle", 30, 900)
    );

    private static SimCourse sim(long id, String title, String price, String status, String instructor,
                                 String category, int lessons, int minutes) {
        return new SimCourse(new CoursePricingResponse(id, title, new BigDecimal(price), status),
                instructor, category, lessons, minutes);
    }

    @Override
    public CoursePricingResponse getCoursePricing(Long courseId) {
        log.debug("[standalone] pricing simulé pour courseId={}", courseId);
        return find(courseId).pricing();
    }

    @Override
    public List<CourseSummaryResponse> getCoursesByInstructor(String instructorId) {
        return CATALOG.values().stream()
                .filter(c -> c.instructorId().equals(instructorId))
                .map(c -> new CourseSummaryResponse(c.pricing().id(), c.pricing().title(), c.pricing().price(),
                        c.pricing().status(), c.instructorId(), c.category()))
                .sorted((a, b) -> a.id().compareTo(b.id()))
                .toList();
    }

    @Override
    public CourseCurriculumResponse getCurriculum(Long courseId) {
        SimCourse c = find(courseId);
        return new CourseCurriculumResponse(courseId, c.pricing().title(), c.lessons(), c.minutes());
    }

    private static SimCourse find(Long courseId) {
        SimCourse course = CATALOG.get(courseId);
        if (course == null) {
            throw new ResourceNotFoundException("Introuvable dans le catalogue (course-service) : cours id=" + courseId);
        }
        return course;
    }
}
