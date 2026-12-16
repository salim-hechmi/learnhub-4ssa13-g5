package com.learnhub.course.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Événement émis par course-service lui-même à la publication d'un cours (cf. CourseEventPublisher). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CoursePublishedEvent(String eventType, Integer courseId, String courseTitle,
                                   String instructorId, String publishedAt) {
}
