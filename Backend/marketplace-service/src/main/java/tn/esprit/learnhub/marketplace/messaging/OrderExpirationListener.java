package tn.esprit.learnhub.marketplace.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.marketplace.dto.event.OrderCreatedEvent;
import tn.esprit.learnhub.marketplace.service.impl.OrderExpirationService;

/**
 * Consommateur de la file d'expiration : reçoit order.created une fois sa durée de vie écoulée
 * (redirigé par RabbitMQ depuis la file temporisée) et expire la commande si elle n'est toujours pas payée.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExpirationListener {

    private final OrderExpirationService orderExpirationService;

    @RabbitListener(queues = "${marketplace.rabbitmq.order-expiration-queue}")
    public void onExpirationDue(OrderCreatedEvent event) {
        log.info("[RabbitMQ] délai de paiement écoulé pour la commande #{}", event.orderId());
        orderExpirationService.expireIfUnpaid(event.orderId());
    }
}
