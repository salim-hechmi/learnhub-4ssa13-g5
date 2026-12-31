package tn.esprit.learnhub.assessment.messaging;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.assessment.config.CorrelationIdFilter;
import tn.esprit.learnhub.assessment.domain.OutboxEvent;
import tn.esprit.learnhub.assessment.repository.OutboxRepository;

/**
 * Envoie vers RabbitMQ les événements enregistrés dans la table outbox_event.
 * Si RabbitMQ est arrêté, ils restent en base et partent au retour du broker.
 */
@Component
@ConditionalOnProperty(name = "learnhub.messaging.publisher-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository outbox;
    private final RabbitTemplate rabbit;
    private final MessagingProperties properties;

    public OutboxPublisher(OutboxRepository outbox, RabbitTemplate rabbit, MessagingProperties properties) {
        this.outbox = outbox;
        this.rabbit = rabbit;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${learnhub.messaging.publish-interval}")
    @Transactional
    public void publishPending() {
        for (OutboxEvent event : outbox.findByPublishedAtIsNullOrderByCreatedAt(Limit.of(50))) {
            try {
                sendAndWaitForConfirm(event);
                event.markPublished();
                log.info("[{}] {} publié sur RabbitMQ, eventId={}", event.getCorrelationId(), event.getType(), event.getId());
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                if (event.getLastError() == null) {
                    log.warn("Envoi impossible, {} reste en attente : {}", event.getId(), e.toString());
                }
                event.markFailed(e.toString());
                return;
            }
        }
    }

    /** On attend l'accusé du broker : un message n'est marqué publié que s'il est vraiment dans une file. */
    private void sendAndWaitForConfirm(OutboxEvent event) throws Exception {
        Message message = MessageBuilder.withBody(event.getPayload().getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json")
                .setContentEncoding("UTF-8")
                .setMessageId(event.getId())
                .setType(event.getType())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setHeader(CorrelationIdFilter.HEADER, event.getCorrelationId())
                .build();
        CorrelationData correlation = new CorrelationData(event.getId());
        rabbit.send(properties.exchange(), properties.routingKey(), message, correlation);
        if (!correlation.getFuture().get(5, TimeUnit.SECONDS).isAck()) {
            throw new IllegalStateException("Message refusé par RabbitMQ");
        }
        if (correlation.getReturned() != null) {
            throw new IllegalStateException("Aucune file reliée à " + properties.routingKey());
        }
    }
}
