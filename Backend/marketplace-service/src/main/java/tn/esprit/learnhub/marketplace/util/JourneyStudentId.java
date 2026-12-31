package tn.esprit.learnhub.marketplace.util;

import java.util.Optional;

/**
 * learning-journey-service identifie l'étudiant par un id NUMÉRIQUE (Long), alors que le Marketplace
 * reçoit l'identité de la Gateway (X-User-Id, UUID Keycloak à terme). Tant que identity-service
 * n'expose pas la correspondance, seul un identifiant numérique peut être relié à learning-journey.
 */
public final class JourneyStudentId {

    public static final String NOT_NUMERIC_WARNING =
            "Identifiant étudiant non numérique : learning-journey-service n'accepte que des identifiants numériques, "
                    + "la progression est donc considérée comme absente.";

    private JourneyStudentId() {
    }

    public static Optional<Long> parse(String studentId) {
        if (studentId == null || !studentId.trim().matches("\\d{1,18}")) {
            return Optional.empty();
        }
        return Optional.of(Long.parseLong(studentId.trim()));
    }
}
