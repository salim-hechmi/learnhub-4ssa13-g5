package com.learnhub.community.messaging;

import com.learnhub.community.config.RabbitMQConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/**
 * Producteur RabbitMQ (équivalent JobProducer de l'atelier RabbitMQ).
 * Publie des messages texte simples via l'exchange par défaut vers des queues durables.
 * Résilient : si le broker RabbitMQ n'est pas encore démarré, journalise un avertissement
 * sans bloquer la réponse REST métier.
 */
@Slf4j
@Service
public class CommunityEventProducer {

    private final RabbitTemplate rabbitTemplate;

    public CommunityEventProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public boolean envoyerNotification(String message) {
        return envoyerNotificationVersQueue(RabbitMQConfig.COMMUNITY_QUEUE, message);
    }

    public boolean envoyerCertificatEmis(String userId, String badgeCode) {
        String payload = userId + ":" + badgeCode;
        return envoyerNotificationVersQueue(RabbitMQConfig.CERTIFICATE_QUEUE, payload);
    }

    public boolean envoyerNotificationVersQueue(String queueName, String message) {
        try {
            rabbitTemplate.convertAndSend(queueName, message);
            System.out.println("Notification envoyée à RabbitMQ [" + queueName + "] : " + message);
            log.info("Notification envoyée à RabbitMQ [{}] : {}", queueName, message);
            return true;
        } catch (AmqpException ex) {
            log.warn("RabbitMQ indisponible — message non publié sur [{}] ({}) : {}",
                    queueName, ex.getMessage(), message);
            return false;
        }
    }
}
