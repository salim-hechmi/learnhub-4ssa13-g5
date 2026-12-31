package tn.esprit.learnhub.assessment.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** Réponse publique : l'identifiant technique de l'étudiant n'est pas exposé. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record VerificationResponse(boolean valid, String message, String code, String studentName, String quizTitle,
                                   Integer score, Instant issuedAt) { }
