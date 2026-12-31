package com.learnhub.journey.controller;

import com.learnhub.journey.dto.*;
import com.learnhub.journey.entity.Enrollment;
import com.learnhub.journey.security.StudentAccessGuard;
import com.learnhub.journey.service.CourseAccessService;
import com.learnhub.journey.service.EnrollmentService;
import com.learnhub.journey.service.StudyPlanningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/enrollments")
@RequiredArgsConstructor
@Tag(name = "Inscriptions et progression", description = "Learning Journey (Mohamed Aziz Ben Mami)")
public class EnrollmentController {

    private final EnrollmentService service;
    private final CourseAccessService access;
    private final StudyPlanningService planning;
    private final StudentAccessGuard guard;

    // ---------- CRUD ----------

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une inscription (saisie manuelle)",
            description = "Un étudiant doit avoir acheté le cours, ou le cours doit être gratuit. Le statut initial est toujours ACTIVE.")
    public EnrollmentResponse create(@Valid @RequestBody EnrollmentRequest request) {
        guard.resolveStudent(request.studentId());
        if (!guard.isAdmin()) {
            access.requireRightToEnroll(request.studentId(), request.courseId());
        }
        return EnrollmentResponse.from(service.create(request));
    }

    @GetMapping
    @Operation(summary = "[ADMIN, INSTRUCTOR] Lister les inscriptions, filtre optionnel par statut")
    public List<EnrollmentResponse> all(@RequestParam(required = false) Enrollment.Status status) {
        return service.findAll(status).stream().map(EnrollmentResponse::from).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une inscription")
    public EnrollmentResponse one(@PathVariable Long id) {
        guard.requireOwner(id);
        return EnrollmentResponse.from(service.findById(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "[ADMIN] Modifier une inscription")
    public EnrollmentResponse update(@PathVariable Long id, @Valid @RequestBody EnrollmentRequest request) {
        return EnrollmentResponse.from(service.update(id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "[ADMIN] Supprimer une inscription et sa progression")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    // ---------- Progression ----------

    @GetMapping("/me")
    @Operation(summary = "Mes inscriptions",
            description = "L'étudiant vient du jeton. X-Student-Id est posé par la Gateway ou par un autre microservice.")
    public List<EnrollmentResponse> mine(@RequestHeader(value = "X-Student-Id", required = false) Long studentId) {
        return service.findByStudent(guard.resolveStudent(studentId)).stream().map(EnrollmentResponse::from).toList();
    }

    @GetMapping("/{id}/progress")
    @Operation(summary = "Progression d'une inscription")
    public ProgressResponse progress(@PathVariable Long id) {
        guard.requireOwner(id);
        return service.progress(id);
    }

    @PutMapping("/{id}/lessons/{lessonId}/complete")
    @Operation(summary = "Valider une leçon", description = "À 100 %, publie enrollment.completed (bilan asynchrone).")
    @ApiResponse(responseCode = "409", description = "Leçon déjà validée, ou accès suspendu après remboursement")
    public EnrollmentResponse complete(@PathVariable Long id, @PathVariable Long lessonId) {
        guard.requireOwner(id);
        return EnrollmentResponse.from(service.completeLesson(id, lessonId));
    }

    @GetMapping("/check")
    @Operation(summary = "[Inter-services] L'étudiant a-t-il un accès actif à ce cours ?")
    public Map<String, Boolean> check(@RequestParam Long studentId, @RequestParam Long courseId) {
        service.check(studentId, courseId);
        return Map.of("enrolled", true);
    }

    // ---------- Fonctions synchrones avec UN microservice ----------

    @PostMapping("/{id}/sync-curriculum")
    @Operation(summary = "[Sync 1 : course-service] Réaligner la progression sur le programme du cours")
    @ApiResponse(responseCode = "503", description = "course-service indisponible")
    public SyncResponse syncCurriculum(@PathVariable Long id) {
        guard.requireOwner(id);
        return planning.syncCurriculum(id);
    }

    @GetMapping("/{id}/study-session")
    @Operation(summary = "[Sync 2 : course-service] Composer une séance d'étude selon le temps disponible")
    @ApiResponse(responseCode = "503", description = "course-service indisponible")
    public StudySessionResponse studySession(@PathVariable Long id, @RequestParam(defaultValue = "45") int minutes) {
        guard.requireOwner(id);
        return planning.studySession(id, minutes);
    }

    // ---------- Fonctions synchrones avec DEUX microservices ----------

    @PostMapping("/courses/{courseId}")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "[Sync 3 : course-service + marketplace-service] S'inscrire avec contrôle de l'achat")
    @ApiResponse(responseCode = "402", description = "Cours payant non acheté")
    @ApiResponse(responseCode = "409", description = "Déjà inscrit, ou cours non publié")
    @ApiResponse(responseCode = "503", description = "Un service appelé est indisponible")
    public EnrollmentResponse enroll(@PathVariable Long courseId,
                                     @RequestHeader(value = "X-Student-Id", required = false) Long studentId,
                                     @RequestParam(required = false) String studentName) {
        return EnrollmentResponse.from(access.enroll(guard.resolveStudent(studentId), studentName, courseId));
    }

    @GetMapping("/me/insights")
    @Operation(summary = "[Sync 4 : course-service + marketplace-service] Risque d'abandon et rythme conseillé")
    public List<InsightResponse> insights(@RequestHeader(value = "X-Student-Id", required = false) Long studentId) {
        return planning.insights(guard.resolveStudent(studentId));
    }

    // ---------- Résultat de la fonction asynchrone n°3 ----------

    @GetMapping("/{id}/completion-report")
    @Operation(summary = "[Async 3] Bilan de fin de parcours, calculé en arrière-plan")
    public CompletionReportResponse completionReport(@PathVariable Long id) {
        guard.requireOwner(id);
        return CompletionReportResponse.from(id, service.completionReport(id));
    }
}
