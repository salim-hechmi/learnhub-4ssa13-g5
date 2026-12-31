package tn.esprit.learnhub.assessment.security;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Spring ne lit pas les rôles de Keycloak tout seul.
 * On accepte les rôles du realm (realm_access) et ceux des clients (resource_access).
 */
public class KeycloakRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        addRoles(authorities, jwt.getClaim("realm_access"));
        if (jwt.getClaim("resource_access") instanceof Map<?, ?> clients) {
            clients.values().forEach(client -> addRoles(authorities, client));
        }
        return authorities;
    }

    private static void addRoles(Set<GrantedAuthority> authorities, Object access) {
        if (access instanceof Map<?, ?> map && map.get("roles") instanceof Collection<?> roles) {
            roles.forEach(role -> {
                String name = role.toString().toUpperCase(Locale.ROOT);
                authorities.add(new SimpleGrantedAuthority(name.startsWith("ROLE_") ? name : "ROLE_" + name));
            });
        }
    }
}
