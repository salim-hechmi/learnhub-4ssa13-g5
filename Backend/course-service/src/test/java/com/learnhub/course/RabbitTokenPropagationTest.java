package com.learnhub.course;

import com.learnhub.course.config.RabbitTokenPropagationConfig;
import com.learnhub.course.config.SecurityConfig;
import com.rabbitmq.client.impl.LongStringHelper;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Propagation du jeton dans RabbitMQ : émission (en-tête Authorization) et réception (SecurityContext restauré).
 * Reproduit le cas réel : à la réception, le client AMQP livre l'en-tête en LongString, pas en String.
 */
class RabbitTokenPropagationTest {

    private final RabbitTokenPropagationConfig config = new RabbitTokenPropagationConfig();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static Jwt jwt() {
        return Jwt.withTokenValue("jeton-instructeur").header("alg", "none").subject("uuid-1")
                .claim("preferred_username", "instructor1")
                .claim("realm_access", Map.of("roles", List.of("INSTRUCTOR")))
                .build();
    }

    @Test
    void emission_ajouteLeJetonDeLUtilisateurCourant() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt()));
        Message msg = new Message("{}".getBytes(), new MessageProperties());

        config.tokenPropagatingPostProcessor().postProcessMessage(msg);

        assertThat((String) msg.getMessageProperties().getHeader("Authorization")).isEqualTo("Bearer jeton-instructeur");
        assertThat((String) msg.getMessageProperties().getHeader("X-User-Id")).isEqualTo("uuid-1");
    }

    @Test
    void reception_restaureLUtilisateurPuisNettoieLeContexte() throws Throwable {
        JwtDecoder decoder = mock(JwtDecoder.class);
        when(decoder.decode(anyString())).thenReturn(jwt());
        @SuppressWarnings("unchecked")
        ObjectProvider<JwtDecoder> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(decoder);

        Method m = RabbitTokenPropagationConfig.class.getDeclaredMethod(
                "securityContextRestoringAdvice", ObjectProvider.class, org.springframework.core.convert.converter.Converter.class);
        m.setAccessible(true);
        MethodInterceptor advice = (MethodInterceptor) m.invoke(config, provider, new SecurityConfig().jwtAuthConverter());

        MessageProperties props = new MessageProperties();
        props.setHeader("Authorization", LongStringHelper.asLongString("Bearer jeton-instructeur"));
        Message msg = new Message("{}".getBytes(), props);

        AtomicReference<Authentication> seen = new AtomicReference<>();
        MethodInvocation invocation = mock(MethodInvocation.class);
        when(invocation.getArguments()).thenReturn(new Object[]{null, msg});
        when(invocation.proceed()).thenAnswer(i -> {
            seen.set(SecurityContextHolder.getContext().getAuthentication());
            return null;
        });

        advice.invoke(invocation);

        verify(decoder).decode("jeton-instructeur");
        assertThat(seen.get().getName()).isEqualTo("instructor1");
        assertThat(seen.get().getAuthorities()).extracting("authority").containsExactly("ROLE_INSTRUCTOR");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
