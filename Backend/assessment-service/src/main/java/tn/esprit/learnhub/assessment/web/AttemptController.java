package tn.esprit.learnhub.assessment.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.learnhub.assessment.dto.AttemptResponse;
import tn.esprit.learnhub.assessment.dto.StudentResults;
import tn.esprit.learnhub.assessment.security.CurrentUserProvider;
import tn.esprit.learnhub.assessment.service.AttemptService;

@RestController
@Tag(name = "Tentatives", description = "Historique et résultats des étudiants")
public class AttemptController {

    private final AttemptService attempts;
    private final CurrentUserProvider currentUser;

    public AttemptController(AttemptService attempts, CurrentUserProvider currentUser) {
        this.attempts = attempts;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/attempts/me")
    @Operation(summary = "Mes tentatives")
    public List<AttemptResponse> mine() {
        return attempts.mine(currentUser.get());
    }

    @GetMapping("/api/attempts/{id}")
    @Operation(summary = "Détail d'une tentative")
    public AttemptResponse get(@PathVariable("id") Long id) {
        return attempts.get(id, currentUser.get());
    }

    @GetMapping("/api/attempts/students/{studentId}/results")
    @Operation(summary = "Résumé des résultats d'un étudiant, utilisé par AI Coach")
    public StudentResults results(@PathVariable("studentId") String studentId) {
        return attempts.results(studentId, currentUser.get());
    }
}
