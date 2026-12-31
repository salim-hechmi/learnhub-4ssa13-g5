package tn.esprit.learnhub.livesession.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.esprit.learnhub.livesession.entity.Inscription;
import tn.esprit.learnhub.livesession.entity.LiveSession;
import tn.esprit.learnhub.livesession.entity.StatutSession;
import tn.esprit.learnhub.livesession.service.LiveSessionService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/live-sessions")
@Tag(name = "Live Sessions", description = "Séances de cours en direct et inscriptions")
public class LiveSessionController {

    private final LiveSessionService service;
    private final String instanceName;

    public LiveSessionController(LiveSessionService service,
                                 @Value("${eureka.instance.instance-id:live-session-local}") String instanceName) {
        this.service = service;
        this.instanceName = instanceName;
    }

    public record InscriptionRequest(@NotNull Long etudiantId, String etudiantNom) {
    }

    @GetMapping
    @Operation(summary = "Lister les séances (filtres optionnels : statut, formateur)")
    public List<LiveSession> findAll(@RequestParam(required = false) StatutSession statut,
                                     @RequestParam(required = false) String formateur) {
        return service.findAll(statut, formateur);
    }

    @GetMapping("/a-venir")
    @Operation(summary = "Séances planifiées à venir, triées par date")
    public List<LiveSession> upcoming() {
        return service.findUpcoming();
    }

    @GetMapping("/{id}")
    public LiveSession findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Planifier une nouvelle séance")
    public LiveSession create(@Valid @RequestBody LiveSession session) {
        return service.create(session);
    }

    @PutMapping("/{id}")
    public LiveSession update(@PathVariable Long id, @Valid @RequestBody LiveSession session) {
        return service.update(id, session);
    }

    @PatchMapping("/{id}/statut")
    @Operation(summary = "Changer le statut : PLANIFIEE, EN_COURS, TERMINEE, ANNULEE")
    public LiveSession changeStatut(@PathVariable Long id, @RequestParam StatutSession statut) {
        return service.changeStatut(id, statut);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ---------- Inscriptions ----------

    @GetMapping("/{id}/inscriptions")
    public List<Inscription> inscriptions(@PathVariable Long id) {
        return service.findInscriptions(id);
    }

    @PostMapping("/{id}/inscriptions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inscrire un étudiant (refusé si complet ou déjà inscrit)")
    public Inscription inscrire(@PathVariable Long id, @Valid @RequestBody InscriptionRequest request) {
        return service.inscrire(id, request.etudiantId(), request.etudiantNom());
    }

    @DeleteMapping("/{id}/inscriptions/{inscriptionId}")
    public ResponseEntity<Void> desinscrire(@PathVariable Long id, @PathVariable Long inscriptionId) {
        service.desinscrire(id, inscriptionId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/etudiants/{etudiantId}/inscriptions")
    @Operation(summary = "Toutes les inscriptions d'un étudiant")
    public List<Inscription> inscriptionsEtudiant(@PathVariable Long etudiantId) {
        return service.findInscriptionsEtudiant(etudiantId);
    }

    /** Indique quelle instance a répondu : sert à démontrer le load balancing via la Gateway. */
    @GetMapping("/instance")
    public Map<String, String> instance() {
        return Map.of("service", "live-session-service", "instance", instanceName);
    }
}
