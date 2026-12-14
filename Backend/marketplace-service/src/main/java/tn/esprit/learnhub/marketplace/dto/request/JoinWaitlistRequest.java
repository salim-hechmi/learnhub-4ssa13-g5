package tn.esprit.learnhub.marketplace.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Schema(description = "Inscription en liste d'attente sur un cours pas encore publié (DRAFT)")
public record JoinWaitlistRequest(
        @Schema(example = "7")
        @NotNull(message = "courseId est obligatoire")
        @Positive(message = "courseId doit être positif")
        Long courseId,

        @Schema(description = "Réservé ADMIN : inscrire un étudiant donné. Ignoré pour un STUDENT.")
        String studentId
) {
}
