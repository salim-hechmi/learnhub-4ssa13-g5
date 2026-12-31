package com.learnhub.journey.client;

import java.math.BigDecimal;

/** Réponse de course-service : GET /api/courses/{id}/pricing. */
public record CoursePricing(Long id, String title, BigDecimal price, String status) {

    public boolean isPublished() {
        return "PUBLISHED".equals(status);
    }

    public boolean isFree() {
        return price == null || price.signum() == 0;
    }
}
