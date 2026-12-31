package com.learnhub.journey.messaging;

import com.learnhub.journey.config.RabbitMQConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envoie l'événement à RabbitMQ APRÈS le commit : si la transaction est annulée,
 * aucun message n'annonce une fin de cours qui n'existe pas en base.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JourneyEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCompleted(EnrollmentCompletedEvent event) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.JOURNEY_EXCHANGE, RabbitMQConfig.ENROLLMENT_COMPLETED, event);
            log.info("-> enrollment.completed : {}", event);
        } catch (AmqpException e) {
            // La leçon est déjà enregistrée : on ne fait pas échouer la requête de l'étudiant
            log.error("enrollment.completed non publié ({}) : {}", event, e.getMessage());
        }
    }
}
