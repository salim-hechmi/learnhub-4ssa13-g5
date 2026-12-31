package tn.esprit.learnhub.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import tn.esprit.learnhub.marketplace.dto.request.JoinWaitlistRequest;
import tn.esprit.learnhub.marketplace.dto.response.WaitlistEntryResponse;
import tn.esprit.learnhub.marketplace.service.impl.WaitlistService;
import tn.esprit.learnhub.marketplace.util.CurrentUser;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/waitlist")
@RequiredArgsConstructor
@Tag(name = "6. Liste d'attente (async RabbitMQ course.published)",
        description = "Précommande d'un cours DRAFT, convertie en commande quand course-service publie le cours")
public class WaitlistController {

    private final WaitlistService waitlistService;

    @PostMapping
    @Operation(summary = "S'inscrire en liste d'attente sur un cours pas encore publié",
            description = "Vérifie le cours sur course-service (il doit être DRAFT). À sa publication, course-service émet "
                    + "course.published sur RabbitMQ et le Marketplace crée automatiquement la commande PENDING au prix réel.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Inscrit (WAITING)"),
            @ApiResponse(responseCode = "409", description = "Cours déjà publié, déjà acheté ou déjà en attente")
    })
    public ResponseEntity<WaitlistEntryResponse> join(@Valid @RequestBody JoinWaitlistRequest request, CurrentUser user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(waitlistService.join(request, user));
    }

    @GetMapping("/my")
    @Operation(summary = "Mes inscriptions en liste d'attente (avec la commande créée une fois le cours publié)")
    public ResponseEntity<List<WaitlistEntryResponse>> mine(CurrentUser user) {
        return ResponseEntity.ok(waitlistService.mine(user));
    }

    @GetMapping("/courses/{courseId}")
    @Operation(summary = "[ADMIN] Étudiants en attente sur un cours")
    public ResponseEntity<List<WaitlistEntryResponse>> byCourse(@PathVariable @Positive Long courseId, CurrentUser user) {
        AdminGuard.requireAdmin(user);
        return ResponseEntity.ok(waitlistService.byCourse(courseId));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Quitter la liste d'attente")
    public ResponseEntity<WaitlistEntryResponse> cancel(@PathVariable @Positive Long id, CurrentUser user) {
        return ResponseEntity.ok(waitlistService.cancel(id, user));
    }
}
