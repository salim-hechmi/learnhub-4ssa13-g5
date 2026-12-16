package tn.esprit.learnhub.marketplace.service.impl;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import tn.esprit.learnhub.marketplace.entity.Invoice;
import tn.esprit.learnhub.marketplace.entity.Order;
import tn.esprit.learnhub.marketplace.entity.OrderItem;
import tn.esprit.learnhub.marketplace.enums.InvoiceEmailStatus;
import tn.esprit.learnhub.marketplace.repository.InvoiceRepository;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;

/**
 * FONCTION ASYNCHRONE n°3 — envoi de la facture par e-mail, découplé du paiement.
 * <p>
 * Le checkout répond immédiatement ; l'e-mail est envoyé par le consommateur de invoice.issued.
 * Si le serveur SMTP est en panne, l'exception fait rejouer le message (3 tentatives) puis
 * il part dans la file de lettres mortes (DLQ) : aucune facture n'est perdue et le paiement n'est
 * jamais annulé. Idempotent : une facture déjà envoyée n'est pas renvoyée.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class InvoiceMailService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final InvoiceRepository invoiceRepository;
    private final JavaMailSender mailSender;

    @Value("${marketplace.mail.from:factures@learnhub.tn}")
    private String from;

    /** @return true si l'e-mail est parti, false si rien à envoyer (déjà envoyé, pas d'adresse, facture absente). */
    public boolean sendInvoice(Long invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId).orElse(null);
        if (invoice == null) {
            log.warn("[invoice.issued] facture {} introuvable : message ignoré", invoiceId);
            return false;
        }
        if (invoice.getEmailStatus() == InvoiceEmailStatus.SENT) {
            log.info("[invoice.issued] facture {} déjà envoyée : doublon ignoré", invoice.getInvoiceNumber());
            return false;
        }
        if (invoice.getBillingEmail() == null || invoice.getBillingEmail().isBlank()) {
            invoice.setEmailStatus(InvoiceEmailStatus.NO_EMAIL);
            return false;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from);
            helper.setTo(invoice.getBillingEmail());
            helper.setSubject("LearnHub — votre facture " + invoice.getInvoiceNumber());
            helper.setText(render(invoice), true);
            mailSender.send(message);
        } catch (MessagingException ex) {
            throw new MailSendException("Construction de l'e-mail impossible : " + ex.getMessage(), ex);
        }

        invoice.setEmailStatus(InvoiceEmailStatus.SENT);
        invoice.setEmailedAt(LocalDateTime.now());
        log.info("[invoice.issued] facture {} envoyée à {}", invoice.getInvoiceNumber(), invoice.getBillingEmail());
        return true;
    }

    private String render(Invoice invoice) {
        Order order = invoice.getOrder();
        StringBuilder rows = new StringBuilder();
        order.getItems().stream().sorted(Comparator.comparing(OrderItem::getCourseId)).forEach(item -> rows
                .append("<tr><td style='padding:6px 12px'>").append(HtmlUtils.htmlEscape(item.getCourseTitle()))
                .append("</td><td style='padding:6px 12px;text-align:right'>").append(item.getUnitPrice())
                .append(' ').append(order.getCurrency()).append("</td></tr>"));
        return """
                <div style='font-family:Arial,sans-serif;color:#222'>
                  <h2 style='color:#4338ca'>LearnHub — Facture %s</h2>
                  <p>Bonjour,<br>merci pour votre achat. Voici le récapitulatif de la commande n° %d,
                  payée le %s.</p>
                  <table style='border-collapse:collapse;border:1px solid #ddd'>
                    <tr style='background:#eef2ff'><th style='padding:6px 12px;text-align:left'>Cours</th>
                        <th style='padding:6px 12px;text-align:right'>Prix</th></tr>
                    %s
                    <tr style='font-weight:bold;border-top:2px solid #4338ca'><td style='padding:6px 12px'>Total payé</td>
                        <td style='padding:6px 12px;text-align:right'>%s %s</td></tr>
                  </table>
                  <p>Vos cours sont accessibles dans votre bibliothèque LearnHub.</p>
                  <p style='color:#888;font-size:12px'>E-mail envoyé automatiquement par marketplace-service (RabbitMQ).</p>
                </div>
                """.formatted(invoice.getInvoiceNumber(), order.getId(),
                order.getPaidAt() != null ? order.getPaidAt().format(DATE) : "-", rows,
                order.getTotalAmount(), order.getCurrency());
    }
}
