package tn.esprit.learnhub.marketplace.security;

import lombok.extern.slf4j.Slf4j;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Propagation du jeton dans les échanges asynchrones RabbitMQ.
 * <ul>
 *   <li>Publication : si la requête HTTP d'origine est authentifiée, son jeton est ajouté à l'en-tête AMQP
 *       {@code Authorization} du message (paiement, commande créée, facture émise...).</li>
 *   <li>Consommation : le jeton du message est revalidé (signature, émetteur, expiration) par le même
 *       {@link JwtDecoder} que les requêtes HTTP ; s'il est valide, le consommateur s'exécute avec
 *       l'identité de l'utilisateur. Un jeton expiré (message resté longtemps en file) n'empêche pas
 *       le traitement : il est exécuté comme tâche système, et c'est journalisé.</li>
 * </ul>
 */
@Slf4j
@Configuration
public class RabbitJwtPropagation {

    public static final String AUTH_HEADER = "Authorization";

    /** Ajouté au RabbitTemplate (voir RabbitMQConfig) : copie le jeton de l'utilisateur dans le message. */
    public static MessagePostProcessor bearerTokenHeader() {
        return message -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth) {
                message.getMessageProperties().setHeader(AUTH_HEADER, "Bearer " + jwtAuth.getToken().getTokenValue());
            }
            return message;
        };
    }

    /**
     * Remplace la fabrique de conteneurs par défaut de Spring Boot (même réglages : retry, DLQ...)
     * en ajoutant la lecture du jeton à la réception de chaque message.
     */
    @Bean(name = "rabbitListenerContainerFactory")
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory,
            ObjectProvider<JwtDecoder> jwtDecoder, KeycloakRoleConverter roleConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setAfterReceivePostProcessors(message -> authenticate(message, jwtDecoder.getIfAvailable(), roleConverter));
        return factory;
    }

    @Bean
    public KeycloakRoleConverter keycloakRoleConverter() {
        return new KeycloakRoleConverter();
    }

    /**
     * Un JWT dépasse 1 024 caractères : le client RabbitMQ le livre alors en LongString
     * (ou en flux d'octets), pas en String. On le relit dans tous les cas.
     */
    private static String headerAsString(Object header) {
        if (header == null) {
            return null;
        }
        if (header instanceof DataInputStream in) {
            try {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return null;
            }
        }
        if (header instanceof byte[] bytes) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return header.toString(); // String ou com.rabbitmq.client.LongString (toString = contenu UTF-8)
    }

    private Message authenticate(Message message, JwtDecoder decoder, KeycloakRoleConverter roleConverter) {
        SecurityContextHolder.clearContext();
        String value = headerAsString(message.getMessageProperties().getHeader(AUTH_HEADER));
        String queue = message.getMessageProperties().getConsumerQueue();
        if (value == null || !value.startsWith("Bearer ") || decoder == null) {
            return message;
        }
        try {
            Jwt jwt = decoder.decode(value.substring(7));
            JwtAuthenticationToken auth = new JwtAuthenticationToken(jwt, roleConverter.convert(jwt),
                    jwt.getClaimAsString("preferred_username"));
            SecurityContextHolder.getContext().setAuthentication(auth);
            log.info("[RabbitMQ] {} : jeton propagé et validé, utilisateur {} {}", queue, auth.getName(),
                    KeycloakRoleConverter.realmRoles(jwt));
        } catch (JwtException ex) {
            log.warn("[RabbitMQ] {} : jeton propagé refusé ({}), traitement en tâche système", queue, ex.getMessage());
        }
        return message;
    }
}
