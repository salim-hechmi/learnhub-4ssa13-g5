package tn.esprit.learnhub.assessment.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;
import tn.esprit.learnhub.assessment.domain.OutboxEvent;

public interface OutboxRepository extends JpaRepository<OutboxEvent, String> {

    long countByPublishedAtIsNull();

    /**
     * Le verrou SKIP LOCKED (timeout -2) permet à plusieurs instances d'Assessment
     * de publier en parallèle sans envoyer deux fois le même événement.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    List<OutboxEvent> findByPublishedAtIsNullOrderByCreatedAt(Limit limit);
}
