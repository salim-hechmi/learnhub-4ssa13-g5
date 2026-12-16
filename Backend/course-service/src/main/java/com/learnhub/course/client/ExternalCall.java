package com.learnhub.course.client;

import lombok.extern.slf4j.Slf4j;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Exécute un appel inter-services en "mode dégradé" : si le service distant est absent d'Eureka,
 * lent ou en erreur, on log et on renvoie Optional.empty() — c'est à la logique métier de décider
 * de la conduite à tenir (refuser, dégrader, compléter plus tard).
 */
@Slf4j
public final class ExternalCall {

    private ExternalCall() {
    }

    public static <T> Optional<T> tryCall(String service, Supplier<T> call) {
        try {
            return Optional.ofNullable(call.get());
        } catch (RuntimeException e) {
            log.warn("Appel vers {} impossible : {}", service, e.getMessage());
            return Optional.empty();
        }
    }
}
