package tn.esprit.learnhub.assessment.exception;

import org.springframework.http.HttpStatus;

/** Erreur métier avec son code HTTP : 400, 403, 404, 409 ou 503. */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    public BusinessException(HttpStatus status, String title, String detail) {
        super(detail);
        this.status = status;
        this.title = title;
    }

    public static BusinessException badRequest(String detail) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "Requête invalide", detail);
    }

    public static BusinessException forbidden(String detail) {
        return new BusinessException(HttpStatus.FORBIDDEN, "Accès refuse", detail);
    }

    public static BusinessException notFound(String detail) {
        return new BusinessException(HttpStatus.NOT_FOUND, "Ressource introuvable", detail);
    }

    public static BusinessException conflict(String detail) {
        return new BusinessException(HttpStatus.CONFLICT, "Règle métier non respectée", detail);
    }

    public HttpStatus getStatus() { return status; }
    public String getTitle() { return title; }
}
