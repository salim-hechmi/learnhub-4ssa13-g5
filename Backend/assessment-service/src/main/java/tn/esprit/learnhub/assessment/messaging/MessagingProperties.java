package tn.esprit.learnhub.assessment.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("learnhub.messaging")
public record MessagingProperties(String exchange, String routingKey, String communityQueue) { }
