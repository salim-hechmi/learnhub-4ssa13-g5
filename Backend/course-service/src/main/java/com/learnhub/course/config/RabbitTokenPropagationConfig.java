package com.learnhub.course.config;

import lombok.extern.slf4j.Slf4j;
import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Propagation du jeton dans les échanges ASYNCHRONES (RabbitMQ).
 * <ol>
 *   <li><b>Émission</b> : {@link #tokenPropagatingPostProcessor()} ajoute au message l'en-tête
 *       {@code Authorization: Bearer <jwt>} (et {@code X-User-Id}) de l'utilisateur qui a déclenché l'événement
 *       (ex. l'instructeur qui publie son cours).</li>
 *   <li><b>Réception</b> : l'advice {@link #securityContextRestoringAdvice} vérifie ce jeton avec le
 *       {@link JwtDecoder} (signature + issuer Keycloak) et place l'utilisateur dans le SecurityContext du thread
 *       consommateur, le temps du traitement. Les appels Feign faits par le consommateur emportent alors
 *       le même jeton ({@link FeignAuthConfig}).</li>
 * </ol>
 * Un message sans jeton (ex. événement du marketplace) ou avec un jeton expiré est quand même traité,
 * en tant que "système" : l'asynchrone ne doit pas perdre d'événement métier à cause d'une expiration.
 */
@Configuration
@Slf4j
public class RabbitTokenPropagationConfig {

    public static final String USER_ID_HEADER = "X-User-Id";

    /** Ajouté à chaque message envoyé par le RabbitTemplate (voir RabbitMQConfig). */
    @Bean
    public MessagePostProcessor tokenPropagatingPostProcessor() {
        return message -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth) {
                message.getMessageProperties().setHeader(HttpHeaders.AUTHORIZATION,
                        "Bearer " + jwtAuth.getToken().getTokenValue());
                message.getMessageProperties().setHeader(USER_ID_HEADER, jwtAuth.getToken().getSubject());
            }
            return message;
        };
    }

    /**
     * Fabrique des @RabbitListener : configuration Spring Boot standard (convertisseur JSON, retry 3 tentatives)
     * + advice de restauration du contexte de sécurité, placé AVANT le retry.
     */
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            ConnectionFactory connectionFactory,
            MessageConverter jacksonMessageConverter,
            ObjectProvider<JwtDecoder> jwtDecoder,
            Converter<Jwt, AbstractAuthenticationToken> jwtAuthConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setMessageConverter(jacksonMessageConverter);

        List<Advice> chain = new ArrayList<>();
        chain.add(securityContextRestoringAdvice(jwtDecoder, jwtAuthConverter));
        if (factory.getAdviceChain() != null) {
            chain.addAll(Arrays.asList(factory.getAdviceChain()));
        }
        factory.setAdviceChain(chain.toArray(new Advice[0]));
        return factory;
    }

    MethodInterceptor securityContextRestoringAdvice(ObjectProvider<JwtDecoder> jwtDecoder,
                                                     Converter<Jwt, AbstractAuthenticationToken> jwtAuthConverter) {
        return invocation -> {
            Message message = Arrays.stream(invocation.getArguments())
                    .filter(Message.class::isInstance).map(Message.class::cast)
                    .findFirst().orElse(null);
            // À la réception, le client AMQP livre les en-têtes texte en LongString (et non String) : toString()
            Object rawHeader = message == null ? null : message.getMessageProperties().getHeader(HttpHeaders.AUTHORIZATION);
            String bearer = rawHeader == null ? null : rawHeader.toString();
            JwtDecoder decoder = jwtDecoder.getIfAvailable();
            if (bearer == null || !bearer.startsWith("Bearer ") || decoder == null) {
                return invocation.proceed();
            }
            SecurityContext previous = SecurityContextHolder.getContext();
            try {
                Jwt jwt = decoder.decode(bearer.substring(7));
                SecurityContext ctx = SecurityContextHolder.createEmptyContext();
                ctx.setAuthentication(jwtAuthConverter.convert(jwt));
                SecurityContextHolder.setContext(ctx);
                log.info("Message RabbitMQ traité pour le compte de '{}' (jeton propagé)",
                        jwt.getClaimAsString("preferred_username"));
            } catch (JwtException e) {
                log.warn("Jeton du message RabbitMQ invalide/expiré ({}) : traitement en tant que système", e.getMessage());
            }
            try {
                return invocation.proceed();
            } finally {
                SecurityContextHolder.setContext(previous);
            }
        };
    }
}
