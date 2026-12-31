package tn.esprit.learnhub.assessment.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tn.esprit.learnhub.assessment.domain.OutboxEvent;
import tn.esprit.learnhub.assessment.repository.OutboxRepository;

class OutboxPublisherTest {

    private final OutboxRepository outbox = mock(OutboxRepository.class);
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final OutboxPublisher publisher = new OutboxPublisher(outbox, rabbit,
            new MessagingProperties("learnhub.events", "certificate.issued", "community.certificate-issued"));
    private final OutboxEvent event = new OutboxEvent("e1", "CertificateIssued", "{}", "corr", Instant.now());

    @BeforeEach
    void setUp() {
        when(outbox.findByPublishedAtIsNullOrderByCreatedAt(any())).thenReturn(List.of(event));
    }

    @Test
    void marquePublieApresAccuseDuBroker() {
        confirm(true);
        publisher.publishPending();
        assertThat(event.getPublishedAt()).isNotNull();
    }

    @Test
    void gardeLEvenementSiLeBrokerRefuse() {
        confirm(false);
        publisher.publishPending();
        assertThat(event.getPublishedAt()).isNull();
        assertThat(event.getLastError()).isNotNull();
    }

    @Test
    void gardeLEvenementSiRabbitEstArrete() {
        doThrow(new AmqpConnectException(new IOException("refus"))).when(rabbit)
                .send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        publisher.publishPending();
        assertThat(event.getPublishedAt()).isNull();
    }

    private void confirm(boolean ack) {
        doAnswer(call -> {
            CorrelationData data = call.getArgument(3);
            data.getFuture().complete(new CorrelationData.Confirm(ack, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
    }
}
