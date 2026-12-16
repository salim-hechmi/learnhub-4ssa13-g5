package tn.esprit.learnhub.marketplace.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.marketplace.dto.event.InvoiceIssuedEvent;
import tn.esprit.learnhub.marketplace.service.impl.InvoiceMailService;

/** Consommateur de invoice.issued : envoie la facture par e-mail (rejoué puis DLQ si le SMTP est en panne). */
@Slf4j
@Component
@RequiredArgsConstructor
public class InvoiceMailListener {

    private final InvoiceMailService invoiceMailService;

    @RabbitListener(queues = "${marketplace.rabbitmq.invoice-mail-queue}")
    public void onInvoiceIssued(InvoiceIssuedEvent event) {
        log.info("[RabbitMQ] reçu invoice.issued : facture {} -> {}", event.invoiceNumber(), event.billingEmail());
        invoiceMailService.sendInvoice(event.invoiceId());
    }
}
