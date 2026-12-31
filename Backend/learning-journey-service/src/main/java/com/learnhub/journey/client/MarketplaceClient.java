package com.learnhub.journey.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Appels synchrones vers marketplace-service (Selim), trouvé dans Eureka par son nom. */
@FeignClient(name = "marketplace-service", fallbackFactory = MarketplaceClientFallbackFactory.class)
public interface MarketplaceClient {

    /** L'étudiant a-t-il une commande PAYÉE (non remboursée) pour ce cours ? */
    @GetMapping("/api/orders/check-purchase")
    PurchaseCheck checkPurchase(@RequestParam("studentId") String studentId, @RequestParam("courseId") Long courseId);
}
