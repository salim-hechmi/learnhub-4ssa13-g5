package tn.esprit.learnhub.marketplace.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.marketplace.client.CourseClient;
import tn.esprit.learnhub.marketplace.client.LearningJourneyClient;
import tn.esprit.learnhub.marketplace.dto.response.CourseCurriculumResponse;
import tn.esprit.learnhub.marketplace.dto.response.EnrollmentSnapshot;
import tn.esprit.learnhub.marketplace.dto.response.StudentLibraryResponse;
import tn.esprit.learnhub.marketplace.dto.response.StudentLibraryResponse.Item;
import tn.esprit.learnhub.marketplace.entity.OrderItem;
import tn.esprit.learnhub.marketplace.enums.OrderStatus;
import tn.esprit.learnhub.marketplace.exception.ExternalServiceUnavailableException;
import tn.esprit.learnhub.marketplace.exception.ResourceNotFoundException;
import tn.esprit.learnhub.marketplace.repository.OrderItemRepository;
import tn.esprit.learnhub.marketplace.util.JourneyStudentId;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * FONCTION SYNCHRONE n°3 (2 microservices : course-service + learning-journey-service) —
 * bibliothèque de l'étudiant.
 * <p>
 * Pour chaque cours PAYÉ (Marketplace) : programme réel (course-service : leçons, durée) et
 * progression réelle (learning-journey : inscription, %). Le croisement fait apparaître le temps
 * restant et les cours payés mais pas encore activés (événement payment.completed pas encore traité).
 * Mode dégradé : si un service est en panne, la bibliothèque reste consultable avec un avertissement.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentLibraryService {

    private final OrderItemRepository orderItemRepository;
    private final CourseClient courseClient;
    private final LearningJourneyClient learningJourneyClient;

    @Value("${marketplace.currency:TND}")
    private String currency;

    public StudentLibraryResponse library(String studentId) {
        List<String> warnings = new ArrayList<>();

        // Un cours n'apparaît qu'une fois (achat le plus récent en premier)
        Map<Long, OrderItem> purchases = orderItemRepository.findItemsOfStudent(studentId, OrderStatus.PAID).stream()
                .collect(Collectors.toMap(OrderItem::getCourseId, Function.identity(), (first, second) -> first,
                        LinkedHashMap::new));

        // learning-journey-service : inscriptions et progression
        Map<Long, EnrollmentSnapshot> enrollments = Map.of();
        boolean journeyKnown = true;
        Optional<Long> journeyId = JourneyStudentId.parse(studentId);
        if (purchases.isEmpty()) {
            journeyKnown = true;
        } else if (journeyId.isEmpty()) {
            warnings.add(JourneyStudentId.NOT_NUMERIC_WARNING);
        } else {
            try {
                enrollments = learningJourneyClient.getEnrollmentsOfStudent(journeyId.get()).stream()
                        .collect(Collectors.toMap(EnrollmentSnapshot::courseId, Function.identity(), (a, b) -> a));
            } catch (ExternalServiceUnavailableException ex) {
                journeyKnown = false;
                warnings.add("Progression indisponible : " + ex.getMessage());
            }
        }

        List<Item> items = new ArrayList<>();
        boolean catalogWarned = false;
        for (OrderItem purchase : purchases.values()) {
            CourseCurriculumResponse curriculum = null;
            try {
                curriculum = courseClient.getCurriculum(purchase.getCourseId());
            } catch (ExternalServiceUnavailableException ex) {
                if (!catalogWarned) {
                    warnings.add("Programme des cours indisponible : " + ex.getMessage());
                    catalogWarned = true;
                }
            } catch (ResourceNotFoundException ex) {
                warnings.add("Le cours « " + purchase.getCourseTitle() + " » n'existe plus dans le catalogue.");
            }
            items.add(toItem(purchase, curriculum, enrollments.get(purchase.getCourseId()), journeyKnown));
        }

        return new StudentLibraryResponse(studentId, summarize(items), items, warnings);
    }

    private Item toItem(OrderItem purchase, CourseCurriculumResponse curriculum, EnrollmentSnapshot enrollment,
                        boolean journeyKnown) {
        Integer lessons = curriculum != null ? curriculum.totalLessons() : null;
        Integer minutes = curriculum != null ? curriculum.totalDurationMin() : null;
        Integer progress = enrollment != null ? enrollment.progressPercent() : null;

        String status;
        if (enrollment == null) {
            status = journeyKnown ? "EN_ATTENTE_ACTIVATION" : "INCONNU";
        } else if ("COMPLETED".equalsIgnoreCase(enrollment.status()) || enrollment.progressPercent() >= 100) {
            status = "TERMINE";
        } else if (enrollment.progressPercent() == 0) {
            status = "NON_COMMENCE";
        } else {
            status = "EN_COURS";
        }

        Integer remainingLessons = null;
        Integer remainingMinutes = null;
        if (progress != null && lessons != null) {
            remainingLessons = lessons - (int) Math.round(lessons * progress / 100.0);
            remainingMinutes = minutes - (int) Math.round(minutes * progress / 100.0);
        } else if ("EN_ATTENTE_ACTIVATION".equals(status)) {
            remainingLessons = lessons;
            remainingMinutes = minutes;
        }

        return new Item(purchase.getCourseId(), purchase.getCourseTitle(), purchase.getOrder().getId(),
                purchase.getUnitPrice(), purchase.getOrder().getPaidAt(), lessons, minutes,
                enrollment != null ? enrollment.id() : null, progress, remainingLessons, remainingMinutes, status);
    }

    private StudentLibraryResponse.Summary summarize(List<Item> items) {
        BigDecimal spent = items.stream().map(Item::pricePaid).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Integer> progresses = items.stream().map(Item::progressPercent).filter(p -> p != null).toList();
        Integer average = progresses.isEmpty() ? null
                : (int) Math.round(progresses.stream().mapToInt(Integer::intValue).average().orElse(0));
        List<Integer> remaining = items.stream().map(Item::remainingMinutes).filter(m -> m != null).toList();
        return new StudentLibraryResponse.Summary(
                items.size(),
                count(items, "TERMINE"),
                count(items, "EN_COURS"),
                count(items, "NON_COMMENCE"),
                count(items, "EN_ATTENTE_ACTIVATION"),
                spent, currency, average,
                remaining.isEmpty() ? null : remaining.stream().mapToInt(Integer::intValue).sum());
    }

    private static int count(List<Item> items, String status) {
        return (int) items.stream().filter(i -> status.equals(i.learningStatus())).count();
    }
}
