package com.learnhub.community.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Filtre HTTP capturant ou générant X-Correlation-Id pour tracer les requêtes à travers
 * API Gateway -> community-service -> OpenFeign.
 */
@Component
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String cid = request.getHeader(FeignConfig.CORRELATION_HEADER);
        if (cid == null || cid.isBlank()) {
            cid = UUID.randomUUID().toString();
        }
        MDC.put(FeignConfig.MDC_CID_KEY, cid);
        response.setHeader(FeignConfig.CORRELATION_HEADER, cid);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(FeignConfig.MDC_CID_KEY);
        }
    }
}
