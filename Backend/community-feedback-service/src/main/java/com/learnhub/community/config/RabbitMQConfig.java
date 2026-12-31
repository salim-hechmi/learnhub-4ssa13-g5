package com.learnhub.community.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ (Atelier Communication Asynchrone).
 * Déclare des files durables (durable = true) dont la définition survit au redémarrage du broker.
 */
@Configuration
public class RabbitMQConfig {

    /** File principale des événements Community & Feedback (avis, fils, réponses, badges). */
    public static final String COMMUNITY_QUEUE = "communityQueue";

    /** File compatible directement avec l'atelier RabbitMQ ESPRIT (Job -> notification). */
    public static final String JOB_QUEUE = "jobQueue";

    /** File écoutée pour attribuer automatiquement un badge à la réception d'un CertificateIssued. */
    public static final String CERTIFICATE_QUEUE = "certificateIssuedQueue";

    @Bean
    public Queue communityQueue() {
        return new Queue(COMMUNITY_QUEUE, true);
    }

    @Bean
    public Queue jobQueue() {
        return new Queue(JOB_QUEUE, true);
    }

    @Bean
    public Queue certificateIssuedQueue() {
        return new Queue(CERTIFICATE_QUEUE, true);
    }
}
