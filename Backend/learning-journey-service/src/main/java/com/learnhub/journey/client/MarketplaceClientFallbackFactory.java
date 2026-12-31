package com.learnhub.journey.client;

import com.learnhub.journey.exception.ServiceUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/** Si le marketplace ne répond pas, on ne suppose ni « acheté » ni « non acheté » : 503. */
@Slf4j
@Component
public class MarketplaceClientFallbackFactory implements FallbackFactory<MarketplaceClient> {

    @Override
    public MarketplaceClient create(Throwable cause) {
        return (studentId, courseId) -> {
            log.warn("marketplace-service indisponible (étudiant {}, cours {}) : {}", studentId, courseId, String.valueOf(cause));
            throw new ServiceUnavailableException("La vérification des achats est momentanément indisponible");
        };
    }
}
