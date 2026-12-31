package tn.esprit.learnhub.assessment.exception;

import org.springframework.http.HttpStatus;

/** Journey est arrêté, trop lent, en erreur, ou son circuit est ouvert. */
public class JourneyUnavailableException extends BusinessException {
    public JourneyUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "Service Journey indisponible",
                "L'inscription ne peut pas être vérifiée. La tentative n'est pas enregistrée, réessayez dans quelques secondes.");
    }
}
