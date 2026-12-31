package tn.esprit.learnhub.assessment.client;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CircuitBreakerSettings {

    /**
     * FERMÉ : les appels passent. OUVERT : échec immédiat. SEMI-OUVERT : quelques appels d'essai.
     * Les réponses 4xx de Journey (404 = non inscrit) ne sont pas des pannes et ne comptent pas.
     */
    @Bean
    Customizer<Resilience4JCircuitBreakerFactory> journeyCircuit(JourneyProperties properties) {
        JourneyProperties.Circuit c = properties.circuit();
        return factory -> factory.configureDefault(id -> new Resilience4JConfigBuilder(id)
                .circuitBreakerConfig(CircuitBreakerConfig.custom()
                        .slidingWindowSize(c.slidingWindowSize())
                        .minimumNumberOfCalls(c.minimumCalls())
                        .failureRateThreshold(c.failureRate())
                        .waitDurationInOpenState(c.openDuration())
                        .permittedNumberOfCallsInHalfOpenState(2)
                        .ignoreExceptions(FeignException.FeignClientException.class)
                        .build())
                // Plus long que le timeout Feign de 2 s : la valeur par défaut (1 s) couperait l'appel trop tôt
                .timeLimiterConfig(TimeLimiterConfig.custom().timeoutDuration(c.timeLimit()).build())
                .build());
    }
}
