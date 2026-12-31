package tn.esprit.learnhub.marketplace.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.marketplace.exception.ExternalServiceUnavailableException;

/**
 * Fallback du circuit breaker learning-journey : on ne devine jamais une progression
 * (elle décide d'un remboursement). Les appelants choisissent : mode dégradé (bibliothèque)
 * ou refus de décider (remboursement).
 */
@Slf4j
@Component
public class LearningJourneyClientFallbackFactory implements FallbackFactory<LearningJourneyClient> {

    @Override
    public LearningJourneyClient create(Throwable cause) {
        return studentId -> {
            log.warn("Fallback learning-journey-service pour l'étudiant {} : {}", studentId, cause.toString());
            throw new ExternalServiceUnavailableException(
                    "Le suivi de progression (learning-journey-service) est momentanément indisponible.");
        };
    }
}
