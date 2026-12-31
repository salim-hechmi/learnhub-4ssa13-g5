package tn.esprit.learnhub.assessment.config;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.assessment.repository.OutboxRepository;

/**
 * Etat métier visible dans /actuator/health.
 * Il reste UP si Journey ou RabbitMQ est en panne : Assessment répond encore, Eureka doit le garder.
 */
@Component("assessment")
public class AssessmentHealthIndicator implements HealthIndicator {

    private final OutboxRepository outbox;
    private final Resilience4JCircuitBreakerFactory circuits;

    public AssessmentHealthIndicator(OutboxRepository outbox, Resilience4JCircuitBreakerFactory circuits) {
        this.outbox = outbox;
        this.circuits = circuits;
    }

    @Override
    public Health health() {
        Health.Builder health = Health.up().withDetail("evenementsEnAttente", outbox.countByPublishedAtIsNull());
        circuits.getCircuitBreakerRegistry().getAllCircuitBreakers()
                .forEach(c -> health.withDetail("circuitJourney", c.getState().name()));
        return health.build();
    }
}
