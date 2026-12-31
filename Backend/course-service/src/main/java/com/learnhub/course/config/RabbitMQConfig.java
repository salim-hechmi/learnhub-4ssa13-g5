package com.learnhub.course.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ du course-service.
 * <p>
 * Déclare :
 * - Topic Exchange : learnhub.topic
 * - Queue : course.published.queue
 * - Binding : course.published -> learnhub.topic avec routing-key "course.published"
 * <p>
 * Consommation asynchrone (fonctionnalités métier) :
 * - course.payment-completed.queue  <- learnhub.marketplace.exchange / payment.completed (ventes)
 * - course.order-refunded.queue     <- learnhub.marketplace.exchange / order.refunded (remboursements)
 * - course.quality-audit.queue      <- learnhub.topic / course.published (audit qualité du contenu)
 * Chaque consommateur a SA propre queue : le même événement est livré à tous les abonnés
 * (la queue journey.payment-completed.queue du learning-journey-service n'est pas affectée).
 */
@Configuration
public class RabbitMQConfig {

    @Value("${rabbitmq.exchange.topic}")
    private String topicExchange;

    @Value("${rabbitmq.queue.course-published}")
    private String coursePublishedQueue;

    @Value("${rabbitmq.routing-key.course-published}")
    private String coursePublishedRoutingKey;

    // ---- Exchange ----
    @Bean
    public TopicExchange learnhubTopicExchange() {
        return new TopicExchange(topicExchange, true, false);
    }

    // ---- Queue ----
    @Bean
    public Queue coursePublishedQueue() {
        return QueueBuilder.durable(coursePublishedQueue).build();
    }

    // ---- Binding ----
    @Bean
    public Binding coursePublishedBinding(Queue coursePublishedQueue, TopicExchange learnhubTopicExchange) {
        return BindingBuilder
                .bind(coursePublishedQueue)
                .to(learnhubTopicExchange)
                .with(coursePublishedRoutingKey);
    }

    // ---- Consommation : événements du marketplace ----
    @Value("${rabbitmq.marketplace.exchange}")
    private String marketplaceExchange;

    @Value("${rabbitmq.queue.payment-completed}")
    private String paymentCompletedQueue;

    @Value("${rabbitmq.queue.order-refunded}")
    private String orderRefundedQueue;

    @Value("${rabbitmq.queue.quality-audit}")
    private String qualityAuditQueue;

    @Bean
    public TopicExchange marketplaceTopicExchange() {
        // Mêmes propriétés (durable, non auto-delete) que celles déclarées par marketplace-service
        return new TopicExchange(marketplaceExchange, true, false);
    }

    @Bean
    public Queue coursePaymentCompletedQueue() {
        return QueueBuilder.durable(paymentCompletedQueue).build();
    }

    @Bean
    public Binding coursePaymentCompletedBinding(Queue coursePaymentCompletedQueue, TopicExchange marketplaceTopicExchange) {
        return BindingBuilder.bind(coursePaymentCompletedQueue).to(marketplaceTopicExchange).with("payment.completed");
    }

    @Bean
    public Queue courseOrderRefundedQueue() {
        return QueueBuilder.durable(orderRefundedQueue).build();
    }

    @Bean
    public Binding courseOrderRefundedBinding(Queue courseOrderRefundedQueue, TopicExchange marketplaceTopicExchange) {
        return BindingBuilder.bind(courseOrderRefundedQueue).to(marketplaceTopicExchange).with("order.refunded");
    }

    @Bean
    public Queue courseQualityAuditQueue() {
        return QueueBuilder.durable(qualityAuditQueue).build();
    }

    @Bean
    public Binding courseQualityAuditBinding(Queue courseQualityAuditQueue, TopicExchange learnhubTopicExchange) {
        return BindingBuilder.bind(courseQualityAuditQueue).to(learnhubTopicExchange).with(coursePublishedRoutingKey);
    }

    // ---- Convertisseur JSON ----
    /**
     * Le type Java est INFÉRÉ du paramètre du @RabbitListener (et non lu dans l'en-tête __TypeId__ posé par
     * l'émetteur) : course-service n'a pas besoin des classes du marketplace sur son classpath.
     */
    @Bean
    public MessageConverter jacksonMessageConverter() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(mapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        typeMapper.setTrustedPackages("*");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessagePostProcessor tokenPropagatingPostProcessor) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jacksonMessageConverter());
        // Propagation du jeton Keycloak dans les messages (voir RabbitTokenPropagationConfig)
        template.addBeforePublishPostProcessors(tokenPropagatingPostProcessor);
        return template;
    }
}
