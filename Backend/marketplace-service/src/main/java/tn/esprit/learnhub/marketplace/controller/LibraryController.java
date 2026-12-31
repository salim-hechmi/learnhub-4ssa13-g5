package tn.esprit.learnhub.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.learnhub.marketplace.dto.response.StudentLibraryResponse;
import tn.esprit.learnhub.marketplace.service.impl.StudentLibraryService;
import tn.esprit.learnhub.marketplace.util.CurrentUser;

@Validated
@RestController
@RequestMapping("/api/library")
@RequiredArgsConstructor
@Tag(name = "5. Bibliothèque (sync course-service + learning-journey)",
        description = "Cours achetés × programme (course-service) × progression (learning-journey-service)")
public class LibraryController {

    private final StudentLibraryService libraryService;

    @GetMapping("/me")
    @Operation(summary = "[Sync → course-service + learning-journey] Bibliothèque de l'étudiant connecté",
            description = "Pour chaque cours payé : programme réel (leçons, durée) via course-service et progression via "
                    + "learning-journey-service. Signale les cours payés pas encore activés (EN_ATTENTE_ACTIVATION). "
                    + "Mode dégradé avec avertissement si un service est en panne.")
    public ResponseEntity<StudentLibraryResponse> myLibrary(CurrentUser user) {
        return ResponseEntity.ok(libraryService.library(user.id()));
    }

    @GetMapping("/students/{studentId}")
    @Operation(summary = "[ADMIN] Bibliothèque d'un étudiant donné (support)")
    public ResponseEntity<StudentLibraryResponse> libraryOf(@PathVariable @NotBlank String studentId, CurrentUser user) {
        AdminGuard.requireAdmin(user);
        return ResponseEntity.ok(libraryService.library(studentId));
    }
}
