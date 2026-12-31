package com.learnhub.community.messaging;

import com.learnhub.community.config.RabbitMQConfig;
import com.learnhub.community.model.Badge;
import com.learnhub.community.model.UserBadge;
import com.learnhub.community.repository.BadgeRepository;
import com.learnhub.community.repository.UserBadgeRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Consommateur RabbitMQ relié directement aux entités Community & Feedback :
 * - communityQueue : événements avis, modération, fils de discussion, réponses et attributions de badges.
 * - certificateIssuedQueue : exploite Badge.triggerEvent ("CertificateIssued") pour créer
 *   automatiquement une association UserBadge avec source = "RABBITMQ" (idempotent).
 * - jobQueue : écouteur optionnel de compatibilité avec l'atelier ESPRIT RabbitMQ.
 */
@Slf4j
@Service
public class CommunityEventConsumer {

    private static final String CERTIFICATE_TRIGGER_EVENT = "CertificateIssued";
    private static final int MAX_HISTORY = 50;
    private final ConcurrentLinkedDeque<Map<String, String>> recentNotifications = new ConcurrentLinkedDeque<>();

    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;

    public CommunityEventConsumer(BadgeRepository badgeRepository,
                                  UserBadgeRepository userBadgeRepository) {
        this.badgeRepository = badgeRepository;
        this.userBadgeRepository = userBadgeRepository;
    }

    @RabbitListener(queues = RabbitMQConfig.COMMUNITY_QUEUE)
    public void recevoirNotificationCommunaute(String message) {
        afficherEtArchiver(RabbitMQConfig.COMMUNITY_QUEUE, message);
    }

    @RabbitListener(queues = RabbitMQConfig.JOB_QUEUE)
    public void recevoirNotificationJob(String message) {
        afficherEtArchiver(RabbitMQConfig.JOB_QUEUE, message);
    }

    /**
     * Format attendu :
     * - "userId:badgeCode" (ex: "usr_2:AWD_ARCHITECT") -> attribue le badge ciblé par code.
     * - "userId" (ex: "usr_2") -> attribue tous les badges dont Badge.triggerEvent = "CertificateIssued".
     */
    @RabbitListener(queues = RabbitMQConfig.CERTIFICATE_QUEUE)
    public void recevoirCertificatEmis(String payload) {
        String trimmed = payload == null ? "" : payload.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        String[] parts = trimmed.split(":", 2);
        String userId = parts[0].trim();
        if (userId.isEmpty()) {
            return;
        }

        if (parts.length > 1 && !parts[1].isBlank()) {
            String badgeCode = parts[1].trim();
            badgeRepository.findByCode(badgeCode).ifPresentOrElse(
                    badge -> attribuerBadgeSiAbsent(userId, badge),
                    () -> afficherEtArchiver(RabbitMQConfig.CERTIFICATE_QUEUE,
                            "Badge introuvable pour le code '" + badgeCode + "' (userId=" + userId + ")")
            );
            return;
        }

        List<Badge> matchingBadges = badgeRepository.findByTriggerEvent(CERTIFICATE_TRIGGER_EVENT);
        if (matchingBadges.isEmpty()) {
            afficherEtArchiver(RabbitMQConfig.CERTIFICATE_QUEUE,
                    "Aucun badge configuré avec triggerEvent='" + CERTIFICATE_TRIGGER_EVENT + "' (userId=" + userId + ")");
            return;
        }
        matchingBadges.forEach(badge -> attribuerBadgeSiAbsent(userId, badge));
    }

    private void attribuerBadgeSiAbsent(String userId, Badge badge) {
        boolean alreadyAwarded = userBadgeRepository.existsByUserIdAndBadgeId(userId, badge.getId());
        if (alreadyAwarded) {
            afficherEtArchiver(RabbitMQConfig.CERTIFICATE_QUEUE,
                    "Badge " + badge.getCode() + " déjà attribué à " + userId + " (idempotent)");
            return;
        }
        UserBadge ub = new UserBadge();
        ub.setUserId(userId);
        ub.setBadgeId(badge.getId());
        ub.setSource("RABBITMQ");
        userBadgeRepository.save(ub);
        afficherEtArchiver(RabbitMQConfig.CERTIFICATE_QUEUE,
                "Badge " + badge.getName() + " (" + badge.getCode() + ") attribué automatiquement à " + userId);
    }

    public List<Map<String, String>> getRecentNotifications() {
        List<Map<String, String>> list = new ArrayList<>(recentNotifications);
        Collections.reverse(list);
        return list;
    }

    private void afficherEtArchiver(String queue, String message) {
        System.out.println("===========================");
        System.out.println("   NOUVELLE NOTIFICATION   ");
        System.out.println("===========================");
        System.out.println("[" + queue + "] " + message);
        System.out.println("===========================");
        log.info("Notification consommée depuis [{}] : {}", queue, message);

        recentNotifications.addLast(Map.of(
                "timestamp", Instant.now().toString(),
                "queue", queue,
                "message", message
        ));
        while (recentNotifications.size() > MAX_HISTORY) {
            recentNotifications.pollFirst();
        }
    }
}
