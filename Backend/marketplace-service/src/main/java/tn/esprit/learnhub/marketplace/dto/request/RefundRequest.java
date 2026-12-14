package tn.esprit.learnhub.marketplace.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Demande de remboursement de l'étudiant (motif facultatif)")
public record RefundRequest(
        @Schema(example = "Le contenu ne correspond pas à mon niveau")
        @Size(max = 255, message = "Le motif ne doit pas dépasser 255 caractères")
        String reason
) {
}
