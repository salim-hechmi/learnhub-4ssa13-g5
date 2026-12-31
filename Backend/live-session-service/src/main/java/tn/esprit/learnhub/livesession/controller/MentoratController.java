package tn.esprit.learnhub.livesession.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.esprit.learnhub.livesession.entity.Mentorat;
import tn.esprit.learnhub.livesession.entity.StatutMentorat;
import tn.esprit.learnhub.livesession.service.MentoratService;

import java.util.List;

@RestController
@RequestMapping("/api/mentorats")
@Tag(name = "Mentorat", description = "Rendez-vous de mentorat individuels")
public class MentoratController {

    private final MentoratService service;

    public MentoratController(MentoratService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Lister les rendez-vous (filtres optionnels : etudiantId, mentor, statut)")
    public List<Mentorat> findAll(@RequestParam(required = false) Long etudiantId,
                                  @RequestParam(required = false) String mentor,
                                  @RequestParam(required = false) StatutMentorat statut) {
        return service.findAll(etudiantId, mentor, statut);
    }

    @GetMapping("/{id}")
    public Mentorat findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Demander un rendez-vous (refusé si le mentor est déjà pris)")
    public Mentorat demander(@Valid @RequestBody Mentorat mentorat) {
        return service.demander(mentorat);
    }

    @PutMapping("/{id}")
    public Mentorat update(@PathVariable Long id, @Valid @RequestBody Mentorat mentorat) {
        return service.update(id, mentorat);
    }

    @PatchMapping("/{id}/confirmer")
    public Mentorat confirmer(@PathVariable Long id) {
        return service.confirmer(id);
    }

    @PatchMapping("/{id}/terminer")
    @Operation(summary = "Clôturer le rendez-vous avec les notes du mentor")
    public Mentorat terminer(@PathVariable Long id, @RequestBody(required = false) String notes) {
        return service.terminer(id, notes);
    }

    @PatchMapping("/{id}/annuler")
    public Mentorat annuler(@PathVariable Long id) {
        return service.annuler(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
