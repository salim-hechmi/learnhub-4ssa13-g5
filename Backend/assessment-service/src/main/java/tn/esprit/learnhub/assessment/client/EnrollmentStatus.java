package tn.esprit.learnhub.assessment.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Seul champ utile pour nous. Journey peut ajouter d'autres champs sans casser Assessment. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EnrollmentStatus(Boolean enrolled) {

    /** 200 sans champ enrolled veut dire inscription trouvée. */
    public boolean isEnrolled() {
        return !Boolean.FALSE.equals(enrolled);
    }
}
