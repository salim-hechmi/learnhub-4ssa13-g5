package tn.esprit.learnhub.marketplace.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.marketplace.dto.event.CoursePublishedEvent;
import tn.esprit.learnhub.marketplace.service.impl.WaitlistService;

/** Consommateur RabbitMQ de course.published (course-service) : convertit la liste d'attente en commandes. */
@Slf4j
@Component
@RequiredArgsConstructor
public class CoursePublishedListener {

    private final WaitlistService waitlistService;

    @RabbitListener(queues = "${marketplace.rabbitmq.course-published-queue}")
    public void onCoursePublished(CoursePublishedEvent event) {
        log.info("[RabbitMQ] reçu course.published : cours {} « {} »", event.courseId(), event.courseTitle());
        if (event.courseId() == null) {
            log.warn("[RabbitMQ] course.published sans courseId : ignoré");
            return;
        }
        waitlistService.onCoursePublished(event);
    }
}
