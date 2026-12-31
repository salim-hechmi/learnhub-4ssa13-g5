package tn.esprit.learnhub.assessment.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.learnhub.assessment.dto.CertificateResponse;
import tn.esprit.learnhub.assessment.dto.VerificationResponse;
import tn.esprit.learnhub.assessment.security.CurrentUserProvider;
import tn.esprit.learnhub.assessment.service.CertificateService;

@RestController
@RequestMapping("/api/certificates")
@Tag(name = "Certificats", description = "Consultation, PDF et vérification publique")
public class CertificateController {

    private final CertificateService certificates;
    private final CurrentUserProvider currentUser;

    public CertificateController(CertificateService certificates, CurrentUserProvider currentUser) {
        this.certificates = certificates;
        this.currentUser = currentUser;
    }

    @GetMapping("/me")
    @Operation(summary = "Mes certificats")
    public List<CertificateResponse> mine() {
        return certificates.mine(currentUser.get());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un certificat")
    public CertificateResponse get(@PathVariable("id") Long id) {
        return certificates.get(id, currentUser.get());
    }

    @GetMapping(value = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Télécharger le certificat en PDF")
    public ResponseEntity<byte[]> download(@PathVariable("id") Long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("certificat-" + id + ".pdf").build().toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(certificates.download(id, currentUser.get()));
    }

    @GetMapping("/verify/{code}")
    @SecurityRequirements
    @Operation(summary = "Vérifier l'authenticité d'un certificat, sans connexion")
    public VerificationResponse verify(@PathVariable("code") String code) {
        return certificates.verify(code);
    }
}
