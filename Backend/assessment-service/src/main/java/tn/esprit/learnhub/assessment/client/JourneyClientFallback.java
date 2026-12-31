package tn.esprit.learnhub.assessment.client;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.assessment.exception.JourneyUnavailableException;

/** Plan de secours : on n'invente jamais une inscription, on renvoie une erreur claire. */
@Component
public class JourneyClientFallback implements FallbackFactory<JourneyClient> {

    private static final Logger log = LoggerFactory.getLogger(JourneyClientFallback.class);

    @Override
    public JourneyClient create(Throwable cause) {
        return (token, correlationId, studentId, courseId) -> {
            if (cause instanceof FeignException.NotFound) {
                return new EnrollmentStatus(false);
            }
            log.warn("Journey indisponible pour studentId={} courseId={} : {}", studentId, courseId, cause.toString());
            throw new JourneyUnavailableException();
        };
    }
}
