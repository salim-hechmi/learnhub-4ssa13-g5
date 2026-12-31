package tn.esprit.learnhub.assessment.security;

import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class CurrentUserProvider {

    private final String studentIdClaim;

    /** Étudiant : claim student_id, le même numéro que dans learning-journey-service. */
    public CurrentUserProvider(@Value("${learnhub.security.student-id-claim}") String studentIdClaim) {
        this.studentIdClaim = studentIdClaim;
    }

    public CurrentUser get() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth)) {
            throw new AccessDeniedException("Jeton absent");
        }
        Jwt jwt = auth.getToken();
        String id = firstClaim(jwt, studentIdClaim, "learnhub_user_id", "sub");
        String name = jwt.getClaimAsString("name");
        Set<String> roles = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
        return new CurrentUser(id, name != null ? name : jwt.getClaimAsString("preferred_username"),
                roles.contains("ROLE_INSTRUCTOR"), roles.contains("ROLE_ADMIN"), "Bearer " + jwt.getTokenValue());
    }

    /** Formateur et administrateur n'ont pas de student_id : on prend learnhub_user_id, puis sub. */
    private static String firstClaim(Jwt jwt, String... names) {
        for (String name : names) {
            if (jwt.getClaimAsString(name) != null) {
                return jwt.getClaimAsString(name);
            }
        }
        throw new AccessDeniedException("Aucun identifiant dans le jeton");
    }
}
