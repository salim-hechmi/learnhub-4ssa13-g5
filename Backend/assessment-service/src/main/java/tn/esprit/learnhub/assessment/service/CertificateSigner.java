package tn.esprit.learnhub.assessment.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.assessment.domain.Certificate;

/** Signature HMAC : sans la clé secrète, personne ne peut fabriquer ou modifier un diplôme valide. */
@Component
public class CertificateSigner {

    private static final String ALGORITHM = "HmacSHA256";
    private final SecretKeySpec key;

    public CertificateSigner(@Value("${learnhub.certificate.secret}") String secret) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    public String sign(Certificate certificate) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(certificate.signedContent().getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Signature impossible", e);
        }
    }

    public boolean isAuthentic(Certificate certificate) {
        return MessageDigest.isEqual(sign(certificate).getBytes(StandardCharsets.UTF_8),
                certificate.getSignature().getBytes(StandardCharsets.UTF_8));
    }
}
