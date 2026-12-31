package tn.esprit.learnhub.assessment.messaging;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Même topologie que les autres services : exchange topic, file durable de Community et sa file d'échecs (DLQ). */
@Configuration
public class RabbitConfig {

    @Bean
    TopicExchange learnhubExchange(MessagingProperties p) {
        return new TopicExchange(p.exchange(), true, false);
    }

    /**
     * La file est déclarée ici pour qu'aucun événement ne soit perdu avant le premier démarrage de Community.
     * Si Community déclare déjà cette file, mettre learnhub.messaging.declare-community-queue=false.
     */
    @Bean
    @ConditionalOnProperty(name = "learnhub.messaging.declare-community-queue", havingValue = "true", matchIfMissing = true)
    Declarables communityQueues(MessagingProperties p, TopicExchange learnhubExchange) {
        String dlqKey = p.routingKey() + ".dlq";
        TopicExchange deadLetters = new TopicExchange(p.exchange() + ".dlx", true, false);
        Queue queue = QueueBuilder.durable(p.communityQueue())
                .deadLetterExchange(deadLetters.getName()).deadLetterRoutingKey(dlqKey).build();
        Queue deadLetterQueue = QueueBuilder.durable(p.communityQueue() + ".dlq").build();
        return new Declarables(deadLetters, queue, deadLetterQueue,
                BindingBuilder.bind(queue).to(learnhubExchange).with(p.routingKey()),
                BindingBuilder.bind(deadLetterQueue).to(deadLetters).with(dlqKey));
    }
}
