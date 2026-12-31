package tn.esprit.learnhub.assessment.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.learnhub.assessment.domain.QuizStatus;
import tn.esprit.learnhub.assessment.dto.AttemptRequest;
import tn.esprit.learnhub.assessment.dto.AttemptResponse;
import tn.esprit.learnhub.assessment.dto.PageResponse;
import tn.esprit.learnhub.assessment.dto.QuizEditionView;
import tn.esprit.learnhub.assessment.dto.QuizRequest;
import tn.esprit.learnhub.assessment.dto.QuizStats;
import tn.esprit.learnhub.assessment.dto.QuizSummary;
import tn.esprit.learnhub.assessment.dto.QuizView;
import tn.esprit.learnhub.assessment.dto.StatusRequest;
import tn.esprit.learnhub.assessment.security.CurrentUserProvider;
import tn.esprit.learnhub.assessment.service.AttemptService;
import tn.esprit.learnhub.assessment.service.QuizService;

@RestController
@RequestMapping("/api/quizzes")
@Tag(name = "Quiz", description = "Création, consultation et statistiques des quiz")
public class QuizController {

    private final QuizService quizzes;
    private final AttemptService attempts;
    private final CurrentUserProvider currentUser;

    public QuizController(QuizService quizzes, AttemptService attempts, CurrentUserProvider currentUser) {
        this.quizzes = quizzes;
        this.attempts = attempts;
        this.currentUser = currentUser;
    }

    @GetMapping
    @Operation(summary = "Lister les quiz", description = "Un étudiant ne voit que les quiz publiés.")
    public PageResponse<QuizSummary> search(@RequestParam(name = "courseId", required = false) Long courseId,
                                            @RequestParam(name = "status", required = false) QuizStatus status,
                                            @RequestParam(name = "page", defaultValue = "0") int page,
                                            @RequestParam(name = "size", defaultValue = "20") int size) {
        return quizzes.search(courseId, status, page, size, currentUser.get());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un quiz, sans les bonnes réponses")
    @ApiResponse(responseCode = "200", description = "Quiz trouve")
    @ApiResponse(responseCode = "404", description = "Quiz introuvable ou non publié", content = @Content)
    public QuizView get(@PathVariable("id") Long id) {
        return quizzes.get(id, currentUser.get());
    }

    @GetMapping("/{id}/edition")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Operation(summary = "Consulter un quiz avec les bonnes réponses (formateur)")
    public QuizEditionView edition(@PathVariable("id") Long id) {
        return quizzes.getForEdition(id, currentUser.get());
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Operation(summary = "Créer un quiz en brouillon (formateur)")
    @ApiResponse(responseCode = "201", description = "Quiz créé, URI dans l'en-tête Location")
    @ApiResponse(responseCode = "400", description = "Champs invalides", content = @Content)
    @ApiResponse(responseCode = "403", description = "Rôle insuffisant", content = @Content)
    public ResponseEntity<QuizEditionView> create(@Valid @RequestBody QuizRequest request) {
        QuizEditionView created = quizzes.create(request, currentUser.get());
        return ResponseEntity.created(URI.create("/api/quizzes/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Operation(summary = "Modifier un quiz sans tentative (formateur propriétaire)")
    @ApiResponse(responseCode = "200", description = "Quiz modifie")
    @ApiResponse(responseCode = "409", description = "Des tentatives existent déjà", content = @Content)
    public QuizEditionView update(@PathVariable("id") Long id, @Valid @RequestBody QuizRequest request) {
        return quizzes.update(id, request, currentUser.get());
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Operation(summary = "Publier ou archiver un quiz")
    public QuizSummary changeStatus(@PathVariable("id") Long id, @Valid @RequestBody StatusRequest request) {
        return quizzes.changeStatus(id, request.status(), currentUser.get());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un quiz sans tentative")
    public void delete(@PathVariable("id") Long id) {
        quizzes.delete(id, currentUser.get());
    }

    @GetMapping("/{id}/stats")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Operation(summary = "Statistiques : taux de réussite et questions les plus ratées")
    public QuizStats stats(@PathVariable("id") Long id) {
        return quizzes.stats(id, currentUser.get());
    }

    @GetMapping("/{id}/attempts")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Operation(summary = "Lister les tentatives d'un quiz (formateur)")
    public PageResponse<AttemptResponse> listAttempts(@PathVariable("id") Long id,
                                                      @RequestParam(name = "page", defaultValue = "0") int page,
                                                      @RequestParam(name = "size", defaultValue = "20") int size) {
        return quizzes.attempts(id, page, size, currentUser.get());
    }

    @PostMapping("/{id}/attempts")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Soumettre une tentative (étudiant inscrit)",
            description = "Vérifie l'inscription auprès de Journey, calcule le score et émet le certificat si le seuil est atteint.")
    @ApiResponse(responseCode = "201", description = "Tentative corrigée")
    @ApiResponse(responseCode = "403", description = "Étudiant non inscrit au cours", content = @Content)
    @ApiResponse(responseCode = "409", description = "Tentatives épuisées ou certificat déjà obtenu", content = @Content)
    @ApiResponse(responseCode = "503", description = "Journey indisponible", content = @Content)
    public ResponseEntity<AttemptResponse> submit(@PathVariable("id") Long id, @Valid @RequestBody AttemptRequest request) {
        AttemptResponse created = attempts.submit(id, request, currentUser.get());
        return ResponseEntity.created(URI.create("/api/attempts/" + created.id())).body(created);
    }
}
