package com.learnhub.course.client;

import com.learnhub.course.client.dto.ExternalDtos;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * Appels synchrones course-service -> marketplace-service (découvert via Eureka, load-balancé).
 * <p>
 * Sécurité : le marketplace est un resource server Keycloak.
 * <ul>
 *   <li>checkPurchase / myOrders : le jeton de l'utilisateur est propagé par {@code FeignAuthConfig}.</li>
 *   <li>searchOrders (back-office, rôle ADMIN) : jeton du compte de service course-service
 *       ({@link ServiceTokenProvider}), passé explicitement dans l'en-tête Authorization.</li>
 * </ul>
 * Les en-têtes X-User-* restent envoyés pour un marketplace lancé sans sécurité (tests locaux).
 */
@FeignClient(name = "marketplace-service", contextId = "marketplaceClient")
public interface MarketplaceClient {

    String INTERNAL_ID = "course-service";
    String INTERNAL_ROLES = "ADMIN";

    @GetMapping("/api/orders/check-purchase")
    ExternalDtos.PurchaseCheck checkPurchase(@RequestParam("studentId") String studentId,
                                             @RequestParam("courseId") Long courseId);

    @GetMapping("/api/orders")
    ExternalDtos.Page<ExternalDtos.Order> searchOrders(@RequestParam("courseId") Long courseId,
                                                       @RequestParam("status") String status,
                                                       @RequestParam("page") int page,
                                                       @RequestParam("size") int size,
                                                       @RequestHeader(value = "Authorization", required = false) String serviceAuthorization,
                                                       @RequestHeader("X-User-Id") String userId,
                                                       @RequestHeader("X-User-Roles") String roles);

    @GetMapping("/api/orders/my")
    List<ExternalDtos.Order> myOrders(@RequestHeader("X-User-Id") String studentId,
                                      @RequestHeader("X-User-Roles") String roles);
}
