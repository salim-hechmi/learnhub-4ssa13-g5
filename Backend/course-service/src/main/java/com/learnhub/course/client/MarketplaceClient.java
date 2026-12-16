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
 * Les endpoints "backoffice" du marketplace exigent les en-têtes X-User-Id / X-User-Roles
 * (normalement posés par l'API Gateway). Pour un appel de service à service on s'identifie
 * comme "course-service" avec le rôle ADMIN (appel interne de confiance).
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
                                                       @RequestHeader("X-User-Id") String userId,
                                                       @RequestHeader("X-User-Roles") String roles);

    @GetMapping("/api/orders/my")
    List<ExternalDtos.Order> myOrders(@RequestHeader("X-User-Id") String studentId,
                                      @RequestHeader("X-User-Roles") String roles);
}
