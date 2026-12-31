package tn.esprit.learnhub.livesession.exception;

/** Règle métier non respectée (séance complète, déjà inscrit, conflit d'horaire...). */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }
}
