package tn.esprit.learnhub.livesession.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.learnhub.livesession.entity.LiveSession;
import tn.esprit.learnhub.livesession.entity.StatutSession;

import java.time.LocalDateTime;
import java.util.List;

public interface LiveSessionRepository extends JpaRepository<LiveSession, Long> {
    List<LiveSession> findByStatut(StatutSession statut);

    List<LiveSession> findByDateDebutAfterAndStatutOrderByDateDebutAsc(LocalDateTime date, StatutSession statut);

    List<LiveSession> findByFormateurIgnoreCase(String formateur);
}
