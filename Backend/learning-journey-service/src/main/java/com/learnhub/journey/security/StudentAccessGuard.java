package com.learnhub.journey.security;

import com.learnhub.journey.entity.Enrollment;
import com.learnhub.journey.exception.ForbiddenException;
import com.learnhub.journey.service.EnrollmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Un étudiant n'accède qu'à ses propres inscriptions : son numéro vient du claim {@code student_id} du jeton
 * signé par Keycloak, jamais d'une valeur choisie par le client. L'administrateur accède à toutes.
 */
@Component
@RequiredArgsConstructor
public class StudentAccessGuard {

    private final EnrollmentService enrollments;

    /**
     * Étudiant concerné par la requête.
     *
     * @param requested numéro demandé (en-tête X-Student-Id ou corps), null si absent
     */
    public Long resolveStudent(Long requested) {
        JwtAuthenticationToken jwt = currentJwt();
        if (jwt == null || isAdmin(jwt)) {   // sans jeton : uniquement si la sécurité est désactivée (tests)
            Long id = requested != null ? requested : studentIdOf(jwt);
            if (id == null) {
                throw new IllegalArgumentException("Étudiant non précisé (en-tête X-Student-Id)");
            }
            return id;
        }
        Long own = studentIdOf(jwt);
        if (own == null) {
            throw new ForbiddenException("Ce compte n'est pas un compte étudiant");
        }
        if (requested != null && !requested.equals(own)) {
            throw new ForbiddenException("Vous ne pouvez agir que sur votre propre parcours");
        }
        return own;
    }

    public void requireOwner(Long enrollmentId) {
        Enrollment e = enrollments.findById(enrollmentId);
        resolveStudent(e.getStudentId());
    }

    /** Vrai pour un administrateur, ou quand la sécurité est désactivée (tests). */
    public boolean isAdmin() {
        JwtAuthenticationToken jwt = currentJwt();
        return jwt == null || isAdmin(jwt);
    }

    private static JwtAuthenticationToken currentJwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof JwtAuthenticationToken jwt ? jwt : null;
    }

    private static boolean isAdmin(JwtAuthenticationToken jwt) {
        return jwt.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private static Long studentIdOf(JwtAuthenticationToken jwt) {
        Object claim = jwt == null ? null : jwt.getToken().getClaims().get("student_id");
        return claim == null ? null : Long.valueOf(claim.toString());
    }
}
