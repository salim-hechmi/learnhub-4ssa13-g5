package tn.esprit.learnhub.assessment.service;

import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.assessment.domain.Certificate;
import tn.esprit.learnhub.assessment.dto.CertificateResponse;
import tn.esprit.learnhub.assessment.dto.VerificationResponse;
import tn.esprit.learnhub.assessment.exception.BusinessException;
import tn.esprit.learnhub.assessment.repository.CertificateRepository;
import tn.esprit.learnhub.assessment.security.CurrentUser;

@Service
@Transactional(readOnly = true)
public class CertificateService {

    private final CertificateRepository certificates;
    private final CertificateSigner signer;
    private final CertificatePdfGenerator pdf;

    public CertificateService(CertificateRepository certificates, CertificateSigner signer, CertificatePdfGenerator pdf) {
        this.certificates = certificates;
        this.signer = signer;
        this.pdf = pdf;
    }

    public List<CertificateResponse> mine(CurrentUser user) {
        return certificates.findByStudentIdOrderByIssuedAtDesc(user.id()).stream().map(CertificateResponse::of).toList();
    }

    public CertificateResponse get(Long id, CurrentUser user) {
        return CertificateResponse.of(findVisible(id, user));
    }

    public byte[] download(Long id, CurrentUser user) {
        Certificate certificate = findVisible(id, user);
        if (!signer.isAuthentic(certificate)) {
            throw BusinessException.conflict("La signature de ce certificat est invalide. Contactez l'administration.");
        }
        return pdf.generate(certificate);
    }

    /** Vérification publique : un recruteur peut contrôler un diplôme sans compte. */
    public VerificationResponse verify(String code) {
        return certificates.findByCode(code.trim().toUpperCase(Locale.ROOT))
                .map(c -> signer.isAuthentic(c)
                        ? new VerificationResponse(true, "Certificat authentique", c.getCode(), c.getStudentName(), c.getQuizTitle(), c.getScore(), c.getIssuedAt())
                        : new VerificationResponse(false, "Signature invalide : les données ont été modifiées", c.getCode(), null, null, null, null))
                .orElseThrow(() -> BusinessException.notFound("Aucun certificat avec ce code."));
    }

    /** 404 et non 403 pour le certificat d'un autre : on ne confirme pas qu'il existe. */
    private Certificate findVisible(Long id, CurrentUser user) {
        return certificates.findById(id)
                .filter(c -> user.isStaff() || c.getStudentId().equals(user.id()))
                .orElseThrow(() -> BusinessException.notFound("Aucun certificat avec l'identifiant " + id + "."));
    }
}
