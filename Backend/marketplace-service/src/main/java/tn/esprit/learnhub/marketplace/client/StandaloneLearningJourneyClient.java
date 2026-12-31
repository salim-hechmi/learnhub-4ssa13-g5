package tn.esprit.learnhub.marketplace.client;

import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.marketplace.dto.response.EnrollmentSnapshot;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Progression simulée (profils "standalone" et "local"), pour tester sans learning-journey-service.
 * Étudiant 1 : cours 1 à 10 %, cours 2 à 60 %, cours 4 terminé. Les autres n'ont aucune inscription.
 */
@Primary
@Component
@Profile({"standalone", "local"})
public class StandaloneLearningJourneyClient implements LearningJourneyClient {

    private static final Map<Long, List<EnrollmentSnapshot>> ENROLLMENTS = Map.of(
            1L, List.of(
                    enrollment(101, 1, 1, 20, 10, "ACTIVE"),
                    enrollment(102, 1, 2, 15, 60, "ACTIVE"),
                    enrollment(103, 1, 4, 24, 100, "COMPLETED"))
    );

    private static EnrollmentSnapshot enrollment(long id, long student, long course, int lessons, int progress, String status) {
        LocalDateTime at = LocalDateTime.now().minusDays(3);
        return new EnrollmentSnapshot(id, student, course, null, lessons, progress, status, at, at);
    }

    @Override
    public List<EnrollmentSnapshot> getEnrollmentsOfStudent(Long studentId) {
        return ENROLLMENTS.getOrDefault(studentId, List.of());
    }
}
