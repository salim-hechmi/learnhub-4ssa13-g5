package tn.esprit.learnhub.assessment.dto;

import jakarta.validation.constraints.NotNull;
import tn.esprit.learnhub.assessment.domain.QuizStatus;

public record StatusRequest(@NotNull QuizStatus status) { }
