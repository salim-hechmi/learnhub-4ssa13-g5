package tn.esprit.learnhub.marketplace.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Topologie RabbitMQ des 3 fonctionnalités ASYNCHRONES du Marketplace.
 *
 * <pre>
 *  (1) Liste d'attente — événement de course-service (Nawres) :
 *      learnhub.topic ──course.published──► marketplace.course-published.queue ──► CoursePublishedListener
 *
 *  (2) Expiration des commandes impayées (TTL + dead-letter) :
 *      learnhub.marketplace.exchange ──order.created──► marketplace.order-expiration.delay-{N}s.queue (AUCUN consommateur,
 *            TTL de la file = délai de paiement) ── expiré ──► (dead-letter, order.expiration.due)
 *            ──► marketplace.order-expiration.queue ──► OrderExpirationListener ──► order.expired
 *
 *  (3) Facture par e-mail :
 *      learnhub.marketplace.exchange ──invoice.issued──► marketplace.invoice-mail.queue ──► InvoiceMailListener ──► SMTP
 *
 *  Chaque file consommée a sa file de lettres mortes (*.dlq) : après 3 échecs, le message y est conservé.
 * </pre>
 */
@Configuration
public class AsyncMessagingConfig {

    @Value("${marketplace.rabbitmq.exchange}")
    private String marketplaceExchange;

    @Value("${marketplace.rabbitmq.course-exchange}")
    private String courseExchange;

    @Value("${marketplace.rabbitmq.course-published-routing-key}")
    private String coursePublishedKey;

    @Value("${marketplace.rabbitmq.course-published-queue}")
    private String coursePublishedQueue;

    @Value("${marketplace.rabbitmq.order-created-routing-key}")
    private String orderCreatedKey;

    @Value("${marketplace.rabbitmq.order-expiration-delay-queue-prefix}")
    private String expirationDelayQueuePrefix;

    @Value("${marketplace.order-expiration.delay:15m}")
    private Duration orderExpirationDelay;

    @Value("${marketplace.rabbitmq.order-expiration-due-routing-key}")
    private String expirationDueKey;

    @Value("${marketplace.rabbitmq.order-expiration-queue}")
    private String expirationQueue;

    @Value("${marketplace.rabbitmq.invoice-issued-routing-key}")
    private String invoiceIssuedKey;

    @Value("${marketplace.rabbitmq.invoice-mail-queue}")
    private String invoiceMailQueue;

    @Bean
    public Declarables marketplaceAsyncTopology() {
        TopicExchange marketplace = new TopicExchange(marketplaceExchange, true, false);
        TopicExchange deadLetters = new TopicExchange(marketplaceExchange + ".dlx", true, false);
        // Même déclaration que course-service (durable, non auto-supprimé) : partagée sans conflit
        TopicExchange learnhubTopic = new TopicExchange(courseExchange, true, false);

        List<Declarable> all = new ArrayList<>(List.of(marketplace, deadLetters, learnhubTopic));

        // (1) course.published -> liste d'attente
        all.addAll(consumedQueue(coursePublishedQueue, learnhubTopic, coursePublishedKey, deadLetters));

        // (2) file temporisée, sans consommateur : à expiration -> order.expiration.due.
        //     Le TTL est porté par la FILE (et non par chaque message) : RabbitMQ n'expire un message qu'en tête
        //     de file, donc des délais différents dans une même file se bloqueraient (un message de 15 min
        //     retiendrait ceux de 2 min derrière lui). Une file par délai, nommée avec ce délai, évite aussi un
        //     conflit de déclaration quand le délai change (2 min en démo, 15 min sinon).
        Queue delay = QueueBuilder.durable(expirationDelayQueuePrefix + "-" + orderExpirationDelay.toSeconds() + "s.queue")
                .ttl(Math.toIntExact(orderExpirationDelay.toMillis()))
                .withArgument("x-dead-letter-exchange", marketplaceExchange)
                .withArgument("x-dead-letter-routing-key", expirationDueKey)
                .build();
        all.add(delay);
        all.add(BindingBuilder.bind(delay).to(marketplace).with(orderCreatedKey));
        all.addAll(consumedQueue(expirationQueue, marketplace, expirationDueKey, deadLetters));

        // (3) invoice.issued -> e-mail
        all.addAll(consumedQueue(invoiceMailQueue, marketplace, invoiceIssuedKey, deadLetters));

        return new Declarables(all);
    }

    /** File consommée + sa DLQ : un message rejeté (après les tentatives) est routé vers {queue}.dlq. */
    private List<Declarable> consumedQueue(String name, TopicExchange source, String routingKey, TopicExchange dlx) {
        String dlqKey = name + ".dlq";
        Queue queue = QueueBuilder.durable(name)
                .withArgument("x-dead-letter-exchange", dlx.getName())
                .withArgument("x-dead-letter-routing-key", dlqKey)
                .build();
        Queue dlq = QueueBuilder.durable(dlqKey).build();
        Binding binding = BindingBuilder.bind(queue).to(source).with(routingKey);
        Binding dlqBinding = BindingBuilder.bind(dlq).to(dlx).with(dlqKey);
        return List.of(queue, dlq, binding, dlqBinding);
    }
}
