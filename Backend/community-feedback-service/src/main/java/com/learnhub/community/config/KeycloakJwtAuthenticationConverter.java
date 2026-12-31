package com.learnhub.community.config;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import java.util.*;

/**
 * Convertisseur JWT Keycloak -> autorités Spring Security (Chapitre 8).
 * Extrait les rôles depuis :
 * - realm_access.roles (rôles de realm Keycloak)
 * - resource_access.<clientId>.roles (rôles du client Keycloak, ex: community-service -> admin, user)
 * Chaque rôle est exposé sous la forme ROLE_<NOM_EN_MAJUSCULES> (ex: ROLE_ADMIN, ROLE_USER).
 */
public class KeycloakJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final JwtGrantedAuthoritiesConverter defaultConverter = new JwtGrantedAuthoritiesConverter();
    private final String clientId;

    public KeycloakJwtAuthenticationConverter(String clientId) {
        this.clientId = clientId;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new HashSet<>(defaultConverter.convert(jwt));
        extractRoles(jwt.getClaimAsMap("realm_access")).forEach(r -> authorities.add(toAuthority(r)));

        Map<String, Object> resourceAccess = jwt.getClaimAsMap("resource_access");
        if (resourceAccess != null && clientId != null && !clientId.isBlank()) {
            Object clientObj = resourceAccess.get(clientId);
            if (clientObj instanceof Map<?, ?> clientMap) {
                extractRoles(clientMap).forEach(r -> authorities.add(toAuthority(r)));
            }
        }

        String principalName = jwt.getClaimAsString("preferred_username");
        if (principalName == null || principalName.isBlank()) {
            principalName = jwt.getSubject();
        }
        return new JwtAuthenticationToken(jwt, authorities, principalName);
    }

    private Collection<String> extractRoles(Map<?, ?> accessMap) {
        if (accessMap == null) {
            return List.of();
        }
        Object rolesObj = accessMap.get("roles");
        if (rolesObj instanceof Collection<?> roles) {
            List<String> result = new ArrayList<>();
            for (Object role : roles) {
                if (role != null) {
                    result.add(role.toString());
                }
            }
            return result;
        }
        return List.of();
    }

    private GrantedAuthority toAuthority(String role) {
        String normalized = role.toUpperCase(Locale.ROOT);
        if (!normalized.startsWith("ROLE_")) {
            normalized = "ROLE_" + normalized;
        }
        return new SimpleGrantedAuthority(normalized);
    }
}
