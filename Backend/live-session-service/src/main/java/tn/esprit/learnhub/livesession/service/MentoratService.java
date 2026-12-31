package tn.esprit.learnhub.livesession.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.livesession.entity.Mentorat;
import tn.esprit.learnhub.livesession.entity.StatutMentorat;
import tn.esprit.learnhub.livesession.exception.BusinessException;
import tn.esprit.learnhub.livesession.exception.NotFoundException;
import tn.esprit.learnhub.livesession.repository.MentoratRepository;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class MentoratService {

    private static final List<StatutMentorat> ACTIFS = List.of(StatutMentorat.DEMANDE, StatutMentorat.CONFIRME);

    private final MentoratRepository repository;

    public MentoratService(MentoratRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<Mentorat> findAll(Long etudiantId, String mentor, StatutMentorat statut) {
        if (etudiantId != null) {
            return repository.findByEtudiantId(etudiantId);
        }
        if (mentor != null && !mentor.isBlank()) {
            return repository.findByMentorNomIgnoreCase(mentor);
        }
        if (statut != null) {
            return repository.findByStatut(statut);
        }
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Mentorat findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Rendez-vous de mentorat introuvable : " + id));
    }

    /** Un étudiant demande un rendez-vous ; on refuse si le mentor est déjà pris sur ce créneau. */
    public Mentorat demander(Mentorat mentorat) {
        if (mentorat.getDateHeure().isBefore(LocalDateTime.now())) {
            throw new BusinessException("La date du rendez-vous doit être dans le futur");
        }
        verifierDisponibilite(mentorat, null);
        mentorat.setId(null);
        mentorat.setStatut(StatutMentorat.DEMANDE);
        return repository.save(mentorat);
    }

    public Mentorat update(Long id, Mentorat data) {
        Mentorat mentorat = findById(id);
        if (mentorat.getStatut() == StatutMentorat.TERMINE || mentorat.getStatut() == StatutMentorat.ANNULE) {
            throw new BusinessException("Un rendez-vous " + mentorat.getStatut() + " ne peut plus être modifié");
        }
        verifierDisponibilite(data, id);
        mentorat.setMentorNom(data.getMentorNom());
        mentorat.setMentorId(data.getMentorId());
        mentorat.setEtudiantId(data.getEtudiantId());
        mentorat.setEtudiantNom(data.getEtudiantNom());
        mentorat.setSujet(data.getSujet());
        mentorat.setDateHeure(data.getDateHeure());
        mentorat.setDureeMinutes(data.getDureeMinutes());
        return repository.save(mentorat);
    }

    public Mentorat confirmer(Long id) {
        Mentorat mentorat = findById(id);
        exigerStatut(mentorat, StatutMentorat.DEMANDE);
        mentorat.setStatut(StatutMentorat.CONFIRME);
        return repository.save(mentorat);
    }

    public Mentorat terminer(Long id, String notes) {
        Mentorat mentorat = findById(id);
        exigerStatut(mentorat, StatutMentorat.CONFIRME);
        mentorat.setStatut(StatutMentorat.TERMINE);
        mentorat.setNotes(notes);
        return repository.save(mentorat);
    }

    public Mentorat annuler(Long id) {
        Mentorat mentorat = findById(id);
        if (mentorat.getStatut() == StatutMentorat.TERMINE) {
            throw new BusinessException("Un rendez-vous terminé ne peut pas être annulé");
        }
        mentorat.setStatut(StatutMentorat.ANNULE);
        return repository.save(mentorat);
    }

    public void delete(Long id) {
        repository.delete(findById(id));
    }

    private void exigerStatut(Mentorat mentorat, StatutMentorat attendu) {
        if (mentorat.getStatut() != attendu) {
            throw new BusinessException("Action impossible : le rendez-vous est " + mentorat.getStatut()
                    + " (attendu : " + attendu + ")");
        }
    }

    /** Conflit si le mentor a déjà un rendez-vous actif qui chevauche ce créneau. */
    private void verifierDisponibilite(Mentorat demande, Long idIgnore) {
        LocalDateTime debut = demande.getDateHeure();
        LocalDateTime fin = debut.plusMinutes(demande.getDureeMinutes());
        // Fenêtre large de 4 h avant : couvre les rendez-vous longs qui commencent plus tôt
        List<Mentorat> proches = repository.findByMentorNomIgnoreCaseAndStatutInAndDateHeureBetween(
                demande.getMentorNom(), ACTIFS, debut.minusHours(4), fin);
        boolean conflit = proches.stream()
                .filter(m -> idIgnore == null || !m.getId().equals(idIgnore))
                .anyMatch(m -> m.getDateHeure().isBefore(fin)
                        && m.getDateHeure().plusMinutes(m.getDureeMinutes()).isAfter(debut));
        if (conflit) {
            throw new BusinessException("Le mentor " + demande.getMentorNom() + " n'est pas disponible sur ce créneau");
        }
    }
}
