package tn.esprit.learnhub.livesession.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.learnhub.livesession.entity.Inscription;

import java.util.List;

public interface InscriptionRepository extends JpaRepository<Inscription, Long> {
    List<Inscription> findBySession_Id(Long sessionId);

    List<Inscription> findByEtudiantId(Long etudiantId);

    boolean existsBySession_IdAndEtudiantId(Long sessionId, Long etudiantId);

    void deleteBySession_Id(Long sessionId);
}
