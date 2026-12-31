package tn.esprit.learnhub.assessment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record QuizRequest(
        @NotNull @Positive @Schema(example = "1") Long courseId,
        @NotBlank @Size(max = 150) @Schema(example = "Quiz Spring Cloud") String title,
        @Size(max = 1000) String description,
        @NotNull @Min(1) @Max(100) @Schema(description = "Pourcentage minimum pour réussir", example = "80") Integer passScore,
        @NotNull @Min(1) @Max(10) @Schema(example = "3") Integer maxAttempts,
        @NotNull @Min(1) @Max(180) @Schema(example = "10") Integer timeLimitMinutes,
        @NotEmpty @Size(max = 100) @Valid List<QuestionRequest> questions) {

    public record QuestionRequest(
            @NotBlank @Size(max = 500) String text,
            @NotNull @Min(1) @Max(100) @Schema(example = "2") Integer points,
            @Size(max = 80) @Schema(example = "Eureka") String topic,
            @NotNull @Size(min = 2, max = 10) @Valid List<ChoiceRequest> choices) { }

    public record ChoiceRequest(@NotBlank @Size(max = 300) String text, @NotNull Boolean correct) { }
}
