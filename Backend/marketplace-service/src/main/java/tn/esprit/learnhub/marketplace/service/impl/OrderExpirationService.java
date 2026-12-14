package tn.esprit.learnhub.marketplace.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.marketplace.dto.event.OrderExpiredEvent;
import tn.esprit.learnhub.marketplace.entity.Order;
import tn.esprit.learnhub.marketplace.entity.OrderItem;
import tn.esprit.learnhub.marketplace.enums.OrderStatus;
import tn.esprit.learnhub.marketplace.repository.OrderRepository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * FONCTION ASYNCHRONE n°2 — expiration automatique des commandes impayées.
 * <p>
 * Le prix d'une commande est un snapshot : il ne peut pas rester réservé indéfiniment.
 * order.created part dans une file à durée de vie (TTL) sans consommateur ; à l'échéance,
 * RabbitMQ le redirige (dead-letter) vers la file d'expiration, dont le consommateur appelle ce service.
 * Verrou pessimiste partagé avec le checkout : une commande payée à la dernière seconde n'est jamais expirée.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class OrderExpirationService {

    private final OrderRepository orderRepository;
    private final ApplicationEventPublisher eventPublisher;

    /** @return true si la commande vient d'expirer, false si elle a été payée, supprimée ou déjà traitée. */
    public boolean expireIfUnpaid(Long orderId) {
        Optional<Order> found = orderRepository.findByIdForUpdate(orderId);
        if (found.isEmpty()) {
            log.info("[expiration] commande #{} supprimée entre-temps : rien à faire", orderId);
            return false;
        }
        Order order = found.get();
        if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.FAILED) {
            log.info("[expiration] commande #{} {} : conservée", orderId, order.getStatus().label());
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        order.setStatus(OrderStatus.EXPIRED);
        order.setExpiredAt(now);
        eventPublisher.publishEvent(new OrderExpiredEvent(order.getId(), order.getStudentId(),
                order.getItems().stream().map(OrderItem::getCourseId).toList(), now));
        log.info("[expiration] commande #{} non payée à temps : EXPIRED", orderId);
        return true;
    }
}
