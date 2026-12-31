package tn.esprit.learnhub.marketplace.dto.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Événement CONSOMMÉ : publié par course-service (Nawres Soua) sur l'exchange learnhub.topic,
 * routing key course.published, quand un cours passe de DRAFT à PUBLISHED.
 * Contrat : { eventType, courseId, courseTitle, instructorId, publishedAt }.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CoursePublishedEvent(
        String eventType,
        Long courseId,
        String courseTitle,
        String instructorId,
        String publishedAt
) {
}
