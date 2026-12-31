package tn.esprit.learnhub.assessment.client;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("learnhub.journey")
public record JourneyProperties(String serviceName, String checkPath, @DefaultValue Circuit circuit) {

    public record Circuit(@DefaultValue("6") int slidingWindowSize, @DefaultValue("3") int minimumCalls,
                          @DefaultValue("50") float failureRate, @DefaultValue("15s") Duration openDuration,
                          @DefaultValue("4s") Duration timeLimit) { }
}
