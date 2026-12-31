package tn.esprit.learnhub.gateway.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Keycloak place les rôles du realm dans le claim {@code realm_access.roles} ;
 * Spring Security attend des autorités préfixées {@code ROLE_}. STUDENT devient ROLE_STUDENT,
 * donc {@code hasRole("ADMIN")} fonctionne avec le rôle Keycloak ADMIN.
 */
public class KeycloakRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        return realmRoles(jwt).stream()
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
    }

    /** Rôles du realm tels que Keycloak les émet (ex. ["STUDENT"]). */
    @SuppressWarnings("unchecked")
    public static List<String> realmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaim("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return ((Collection<Object>) roles).stream().map(String::valueOf).toList();
    }
}
