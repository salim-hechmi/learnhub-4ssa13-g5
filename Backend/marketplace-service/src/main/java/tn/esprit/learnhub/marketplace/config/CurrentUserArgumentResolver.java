package tn.esprit.learnhub.marketplace.config;

import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tn.esprit.learnhub.marketplace.security.KeycloakRoleConverter;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import tn.esprit.learnhub.marketplace.exception.UnauthenticatedException;
import tn.esprit.learnhub.marketplace.util.CurrentUser;

/**
 * Injecte automatiquement {@link CurrentUser} dans les contrôleurs.
 * <ol>
 *   <li>Jeton Keycloak validé par Spring Security (cas normal) : identité lue dans ses claims
 *       learnhub_user_id (sinon sub), realm_access.roles et email. Impossible à falsifier.</li>
 *   <li>Sinon (tests d'intégration, sécurité désactivée) : en-têtes X-User-Id / X-User-Roles / X-User-Email.</li>
 * </ol>
 */
@Component
public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return CurrentUser.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest request, WebDataBinderFactory binderFactory) {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth) {
            Jwt jwt = auth.getToken();
            String userId = jwt.getClaimAsString("learnhub_user_id");
            return CurrentUser.of(userId != null ? userId : jwt.getSubject(),
                    String.join(",", KeycloakRoleConverter.realmRoles(jwt)),
                    jwt.getClaimAsString("email"));
        }
        String id = request.getHeader(CurrentUser.HEADER_ID);
        if (!StringUtils.hasText(id)) {
            throw new UnauthenticatedException(
                    "Identité absente : en-tête " + CurrentUser.HEADER_ID + " manquant (appel hors API Gateway ?)");
        }
        return CurrentUser.of(id.trim(),
                request.getHeader(CurrentUser.HEADER_ROLES),
                request.getHeader(CurrentUser.HEADER_EMAIL));
    }
}
