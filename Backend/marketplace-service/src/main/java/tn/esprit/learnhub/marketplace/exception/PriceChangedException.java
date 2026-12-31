package tn.esprit.learnhub.marketplace.exception;

import lombok.Getter;
import tn.esprit.learnhub.marketplace.dto.response.PriceRevalidationResponse;

/**
 * Levée au checkout quand le catalogue a changé depuis la création de la commande (prix modifié
 * ou cours retiré). La transaction est VALIDÉE malgré l'exception (noRollbackFor) : la commande
 * garde le nouveau prix, et l'étudiant confirme en relançant le paiement. Réponse HTTP 409.
 */
@Getter
public class PriceChangedException extends RuntimeException {

    private final transient PriceRevalidationResponse revalidation;

    public PriceChangedException(PriceRevalidationResponse revalidation) {
        super(revalidation.message());
        this.revalidation = revalidation;
    }
}
