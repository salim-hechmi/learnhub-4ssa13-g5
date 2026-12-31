package tn.esprit.learnhub.livesession.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.learnhub.livesession.entity.Mentorat;
import tn.esprit.learnhub.livesession.entity.StatutMentorat;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface MentoratRepository extends JpaRepository<Mentorat, Long> {
    List<Mentorat> findByEtudiantId(Long etudiantId);

    List<Mentorat> findByMentorNomIgnoreCase(String mentorNom);

    List<Mentorat> findByStatut(StatutMentorat statut);

    /** Pour détecter un conflit d'horaire chez un mentor. */
    List<Mentorat> findByMentorNomIgnoreCaseAndStatutInAndDateHeureBetween(
            String mentorNom, Collection<StatutMentorat> statuts, LocalDateTime debut, LocalDateTime fin);
}
