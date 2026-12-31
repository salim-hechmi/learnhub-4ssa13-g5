package tn.esprit.learnhub.assessment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.Year;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.assessment.config.CorrelationIdFilter;
import tn.esprit.learnhub.assessment.domain.Attempt;
import tn.esprit.learnhub.assessment.domain.Certificate;
import tn.esprit.learnhub.assessment.domain.OutboxEvent;
import tn.esprit.learnhub.assessment.dto.CertificateIssuedEvent;
import tn.esprit.learnhub.assessment.repository.CertificateRepository;
import tn.esprit.learnhub.assessment.repository.OutboxRepository;

@Component
public class CertificateIssuer {

    /** Sans 0, O, 1, I : le code reste lisible sur papier. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CertificateRepository certificates;
    private final CertificateSigner signer;
    private final OutboxRepository outbox;
    private final ObjectMapper mapper;

    public CertificateIssuer(CertificateRepository certificates, CertificateSigner signer, OutboxRepository outbox, ObjectMapper mapper) {
        this.certificates = certificates;
        this.signer = signer;
        this.outbox = outbox;
        this.mapper = mapper;
    }

    /** Appelée dans la transaction de AttemptRecorder. */
    public void issue(Attempt attempt) {
        Instant now = Instant.ofEpochSecond(Instant.now().getEpochSecond());
        Certificate certificate = new Certificate(newCode(), attempt, now);
        certificate.sign(signer.sign(certificate));
        attempt.award(certificate);
        certificates.save(certificate);

        CertificateIssuedEvent event = CertificateIssuedEvent.of(certificate);
        outbox.save(new OutboxEvent(event.eventId(), event.eventType(), toJson(event), MDC.get(CorrelationIdFilter.MDC_KEY), Instant.now()));
    }

    private static String newCode() {
        StringBuilder code = new StringBuilder("LH-CERT-" + Year.now() + "-");
        for (int i = 0; i < 8; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    private String toJson(CertificateIssuedEvent event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Événement non convertible en JSON", e);
        }
    }
}
