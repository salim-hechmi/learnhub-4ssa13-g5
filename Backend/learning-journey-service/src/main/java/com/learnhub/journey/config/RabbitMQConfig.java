package com.learnhub.journey.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.learnhub.journey.security.RabbitJwtPropagation;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ. Chaque file a sa file d'erreurs (.dlq).
 * <pre>
 * learnhub.marketplace.exchange -- payment.completed ----> journey.payment-completed.queue
 *                               -- order.refunded -------> journey.order-refunded.queue
 * learnhub.journey.exchange ------ enrollment.completed -> journey.completion-report.queue
 * </pre>
 */
@Configuration
public class RabbitMQConfig {

    public static final String MARKETPLACE_EXCHANGE = "learnhub.marketplace.exchange";
    public static final String JOURNEY_EXCHANGE = "learnhub.journey.exchange";

    public static final String PAYMENT_COMPLETED_QUEUE = "journey.payment-completed.queue";
    public static final String ORDER_REFUNDED_QUEUE = "journey.order-refunded.queue";
    public static final String COMPLETION_REPORT_QUEUE = "journey.completion-report.queue";

    public static final String PAYMENT_COMPLETED = "payment.completed";
    public static final String ORDER_REFUNDED = "order.refunded";
    public static final String ENROLLMENT_COMPLETED = "enrollment.completed";

    /**
     * Cette file est aussi déclarée par marketplace-service : les arguments doivent rester IDENTIQUES,
     * sinon RabbitMQ refuse la déclaration (PRECONDITION_FAILED).
     */
    @Bean
    public Declarables paymentCompletedTopology() {
        return consumer(MARKETPLACE_EXCHANGE, PAYMENT_COMPLETED, PAYMENT_COMPLETED_QUEUE);
    }

    @Bean
    public Declarables orderRefundedTopology() {
        return consumer(MARKETPLACE_EXCHANGE, ORDER_REFUNDED, ORDER_REFUNDED_QUEUE);
    }

    @Bean
    public Declarables completionReportTopology() {
        return consumer(JOURNEY_EXCHANGE, ENROLLMENT_COMPLETED, COMPLETION_REPORT_QUEUE);
    }

    private static Declarables consumer(String exchangeName, String routingKey, String queueName) {
        TopicExchange exchange = new TopicExchange(exchangeName, true, false);
        TopicExchange deadLetters = new TopicExchange(exchangeName + ".dlx", true, false);
        Queue queue = QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", exchangeName + ".dlx")
                .withArgument("x-dead-letter-routing-key", routingKey + ".dlq")
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(queueName + ".dlq").build();
        Binding binding = BindingBuilder.bind(queue).to(exchange).with(routingKey);
        Binding deadLetterBinding = BindingBuilder.bind(deadLetterQueue).to(deadLetters).with(routingKey + ".dlq");
        return new Declarables(exchange, deadLetters, queue, deadLetterQueue, binding, deadLetterBinding);
    }

    /** JSON ; le type Java est déduit du paramètre du @RabbitListener, pas de la classe de l'émetteur. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(mapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        template.addBeforePublishPostProcessors(RabbitJwtPropagation.bearerTokenHeader());
        return template;
    }
}
