package tn.esprit.learnhub.assessment.security;

import tn.esprit.learnhub.assessment.domain.Quiz;

/** Utilisateur connecté, lu dans le jeton Keycloak et jamais dans le corps de la requête. */
public record CurrentUser(String id, String name, boolean instructor, boolean admin, String bearerToken) {

    public boolean canManage(Quiz quiz) {
        return admin || (instructor && id.equals(quiz.getCreatedBy()));
    }

    public boolean isStaff() {
        return instructor || admin;
    }
}
