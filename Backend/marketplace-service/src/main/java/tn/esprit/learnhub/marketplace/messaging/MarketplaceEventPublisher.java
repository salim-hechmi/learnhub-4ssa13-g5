package tn.esprit.learnhub.marketplace.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tn.esprit.learnhub.marketplace.dto.event.InvoiceIssuedEvent;
import tn.esprit.learnhub.marketplace.dto.event.OrderCreatedEvent;
import tn.esprit.learnhub.marketplace.dto.event.OrderExpiredEvent;
import tn.esprit.learnhub.marketplace.dto.event.OrderRefundedEvent;
import tn.esprit.learnhub.marketplace.dto.event.PaymentCompletedEvent;


/**
 * Pont "événement de domaine -> RabbitMQ".
 * <p>
 * Grâce à {@link TransactionalEventListener} (AFTER_COMMIT), un événement n'est publié
 * QUE si les données correspondantes sont réellement enregistrées en base :
 * jamais d'inscription, d'e-mail ou d'expiration déclenché pour une opération annulée par un rollback.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MarketplaceEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @Value("${marketplace.rabbitmq.exchange}")
    private String exchange;

    @Value("${marketplace.rabbitmq.payment-completed-routing-key}")
    private String paymentCompletedRoutingKey;

    @Value("${marketplace.rabbitmq.order-refunded-routing-key}")
    private String orderRefundedRoutingKey;

    @Value("${marketplace.rabbitmq.order-created-routing-key}")
    private String orderCreatedRoutingKey;

    @Value("${marketplace.rabbitmq.order-expired-routing-key}")
    private String orderExpiredRoutingKey;

    @Value("${marketplace.rabbitmq.invoice-issued-routing-key}")
    private String invoiceIssuedRoutingKey;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderPaid(OrderPaidDomainEvent event) {
        // Un message PaymentCompleted par cours acheté (contrat { studentId, courseId, orderId, paidAt })
        for (Long courseId : event.courseIds()) {
            PaymentCompletedEvent message =
                    new PaymentCompletedEvent(event.studentId(), courseId, event.orderId(), event.paidAt());
            send(paymentCompletedRoutingKey, message);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderRefunded(OrderRefundedEvent event) {
        send(orderRefundedRoutingKey, event);
    }

    /** Démarre le compte à rebours d'expiration : la file temporisée (TTL = délai de paiement) retient le message. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderCreated(OrderCreatedEvent event) {
        send(orderCreatedRoutingKey, event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderExpired(OrderExpiredEvent event) {
        send(orderExpiredRoutingKey, event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInvoiceIssued(InvoiceIssuedEvent event) {
        send(invoiceIssuedRoutingKey, event);
    }

    private void send(String routingKey, Object payload) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, payload);
            log.info("[RabbitMQ] {} -> {} : {}", exchange, routingKey, payload);
        } catch (AmqpException ex) {
            // L'opération est déjà validée en base : on journalise sans casser la réponse HTTP.
            log.error("[RabbitMQ] Publication impossible ({}): {} — payload={}", routingKey, ex.getMessage(), payload);
        }
    }
}
