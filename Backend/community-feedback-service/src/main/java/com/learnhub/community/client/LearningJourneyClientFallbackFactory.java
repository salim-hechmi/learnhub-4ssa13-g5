package com.learnhub.community.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class LearningJourneyClientFallbackFactory implements FallbackFactory<LearningJourneyClient> {

    @Override
    public LearningJourneyClient create(Throwable cause) {
        return studentId -> {
            log.warn("learning-journey-service indisponible pour studentId={}; verifiedEnrollment=false : {}",
                    studentId, cause == null ? "cause inconnue" : cause.getMessage());
            return List.of();
        };
    }
}
