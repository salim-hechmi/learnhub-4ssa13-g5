package tn.esprit.learnhub.marketplace.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.marketplace.client.CourseClient;
import tn.esprit.learnhub.marketplace.dto.response.CoursePricingResponse;
import tn.esprit.learnhub.marketplace.dto.response.PriceRevalidationResponse;
import tn.esprit.learnhub.marketplace.entity.Order;
import tn.esprit.learnhub.marketplace.entity.OrderItem;
import tn.esprit.learnhub.marketplace.exception.ConflictException;
import tn.esprit.learnhub.marketplace.exception.ResourceNotFoundException;
import tn.esprit.learnhub.marketplace.repository.OrderRepository;
import tn.esprit.learnhub.marketplace.util.CurrentUser;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * FONCTION SYNCHRONE n°1 (1 microservice : course-service) — « garde-prix » avant paiement.
 * <p>
 * Le prix d'une commande est un SNAPSHOT pris à sa création. Si le formateur change le prix
 * ou dépublie le cours entre-temps, le Marketplace doit le détecter AVANT d'encaisser :
 * chaque ligne est revérifiée sur course-service (prix réel + statut), le snapshot et le total
 * sont mis à jour, et la commande est déclarée payable ou non.
 * Utilisé par l'endpoint de contrôle ET automatiquement par le checkout.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PriceRevalidationService {

    private final OrderRepository orderRepository;
    private final CourseClient courseClient;

    @Transactional
    public PriceRevalidationResponse revalidate(Long orderId, CurrentUser user) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Commande introuvable : id=" + orderId));
        AccessGuard.checkOwnerOrAdmin(order, user);
        if (!order.isPayable()) {
            throw new ConflictException("La commande #" + orderId + " est " + order.getStatus().label()
                    + " : seuls les prix d'une commande en attente ou échouée sont revérifiés");
        }
        return revalidate(order);
    }

    /**
     * Revérifie chaque ligne sur course-service et met à jour le snapshot de la commande (sans flush).
     * Volontairement NON transactionnelle : elle s'exécute dans la transaction de l'appelant (checkout),
     * et une panne de course-service ne doit pas marquer cette transaction « rollback-only ».
     */
    public PriceRevalidationResponse revalidate(Order order) {
        BigDecimal previousTotal = order.getTotalAmount();
        List<PriceRevalidationResponse.Line> lines = new ArrayList<>();
        boolean priceChanged = false;
        boolean payable = true;

        List<OrderItem> items = order.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getCourseId))
                .toList();
        for (OrderItem item : items) {
            BigDecimal snapshot = item.getUnitPrice();
            CoursePricingResponse pricing;
            try {
                pricing = courseClient.getCoursePricing(item.getCourseId());
            } catch (ResourceNotFoundException removed) {
                payable = false;
                lines.add(new PriceRevalidationResponse.Line(item.getCourseId(), item.getCourseTitle(), snapshot,
                        null, null, "SUPPRIME", false, "Cours supprimé du catalogue : retirez-le de la commande"));
                continue;
            }

            BigDecimal current = pricing.price();
            boolean changed = current != null && current.compareTo(snapshot) != 0;
            boolean purchasable = pricing.isPurchasable() && current != null;
            if (changed) {
                priceChanged = true;
                item.setUnitPrice(current);
                item.setCourseTitle(pricing.title());
            }
            if (!purchasable) {
                payable = false;
            }
            String verdict = !purchasable ? "Cours « " + pricing.status() + " » : plus achetable, retirez-le de la commande"
                    : changed ? (current.compareTo(snapshot) > 0 ? "Prix augmenté" : "Prix baissé") + " par le formateur"
                    : "Prix inchangé";
            lines.add(new PriceRevalidationResponse.Line(item.getCourseId(), pricing.title(), snapshot, current,
                    current == null ? null : current.subtract(snapshot), pricing.status(), purchasable, verdict));
        }

        order.recalculateTotal();
        BigDecimal difference = order.getTotalAmount().subtract(previousTotal);
        String message;
        if (!payable) {
            message = "Commande non payable : au moins un cours n'est plus disponible dans le catalogue.";
        } else if (priceChanged) {
            message = "Le prix a changé depuis la création de la commande : nouveau total "
                    + order.getTotalAmount() + " " + order.getCurrency() + " (" + signed(difference) + " "
                    + order.getCurrency() + "). Relancez le paiement pour confirmer.";
        } else {
            message = "Prix à jour : la commande peut être payée.";
        }
        if (priceChanged || !payable) {
            log.info("Commande #{} revérifiée : total {} -> {}, payable={}", order.getId(), previousTotal,
                    order.getTotalAmount(), payable);
        }
        return new PriceRevalidationResponse(order.getId(), order.getStatus(), previousTotal, order.getTotalAmount(),
                difference, order.getCurrency(), priceChanged, payable, message, lines, LocalDateTime.now());
    }

    private static String signed(BigDecimal value) {
        return value.signum() > 0 ? "+" + value.toPlainString() : value.toPlainString();
    }
}
