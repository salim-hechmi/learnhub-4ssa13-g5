package tn.esprit.learnhub.assessment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;

/** Réponses de l'étudiant. Son identité n'est pas ici : elle vient du jeton. */
public record AttemptRequest(@NotEmpty @Size(max = 100) @Valid List<Answer> answers) {

    public record Answer(@NotNull Long questionId, @NotNull @Size(max = 10) Set<@NotNull Long> choiceIds) { }
}
