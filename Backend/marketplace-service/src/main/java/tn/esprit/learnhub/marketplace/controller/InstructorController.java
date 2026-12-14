package tn.esprit.learnhub.marketplace.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.learnhub.marketplace.dto.response.InstructorSalesReportResponse;
import tn.esprit.learnhub.marketplace.service.impl.InstructorSalesService;
import tn.esprit.learnhub.marketplace.util.CurrentUser;

@Validated
@RestController
@RequestMapping("/api/instructors")
@RequiredArgsConstructor
@Tag(name = "4. Formateurs (sync course-service)", description = "Rapport de ventes : catalogue course-service × ventes Marketplace")
public class InstructorController {

    private final InstructorSalesService instructorSalesService;

    @GetMapping("/{instructorId}/sales-report")
    @Operation(summary = "[Sync → course-service] Rapport de ventes d'un formateur",
            description = "Récupère le catalogue du formateur sur course-service (OpenFeign) et le croise avec les ventes : "
                    + "nombre de ventes, remboursements, CA brut / net, part formateur (70 %) et commission plateforme, "
                    + "prix moyen de vente vs prix actuel. Réservé à l'ADMIN ou au formateur lui-même (X-User-Id).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rapport calculé"),
            @ApiResponse(responseCode = "403", description = "Rapport d'un autre formateur"),
            @ApiResponse(responseCode = "503", description = "course-service indisponible")
    })
    public ResponseEntity<InstructorSalesReportResponse> salesReport(
            @Parameter(example = "instructor-0001") @PathVariable @NotBlank String instructorId, CurrentUser user) {
        return ResponseEntity.ok(instructorSalesService.report(instructorId, user));
    }
}
