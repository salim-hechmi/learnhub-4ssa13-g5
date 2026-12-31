package tn.esprit.learnhub.livesession.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.livesession.entity.Inscription;
import tn.esprit.learnhub.livesession.entity.LiveSession;
import tn.esprit.learnhub.livesession.entity.StatutSession;
import tn.esprit.learnhub.livesession.exception.BusinessException;
import tn.esprit.learnhub.livesession.exception.NotFoundException;
import tn.esprit.learnhub.livesession.repository.InscriptionRepository;
import tn.esprit.learnhub.livesession.repository.LiveSessionRepository;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class LiveSessionService {

    private final LiveSessionRepository sessionRepository;
    private final InscriptionRepository inscriptionRepository;

    public LiveSessionService(LiveSessionRepository sessionRepository, InscriptionRepository inscriptionRepository) {
        this.sessionRepository = sessionRepository;
        this.inscriptionRepository = inscriptionRepository;
    }

    // ---------- Séances ----------

    @Transactional(readOnly = true)
    public List<LiveSession> findAll(StatutSession statut, String formateur) {
        if (statut != null) {
            return sessionRepository.findByStatut(statut);
        }
        if (formateur != null && !formateur.isBlank()) {
            return sessionRepository.findByFormateurIgnoreCase(formateur);
        }
        return sessionRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<LiveSession> findUpcoming() {
        return sessionRepository.findByDateDebutAfterAndStatutOrderByDateDebutAsc(LocalDateTime.now(), StatutSession.PLANIFIEE);
    }

    @Transactional(readOnly = true)
    public LiveSession findById(Long id) {
        return sessionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Séance introuvable : " + id));
    }

    public LiveSession create(LiveSession session) {
        if (session.getDateDebut().isBefore(LocalDateTime.now())) {
            throw new BusinessException("La date de début doit être dans le futur");
        }
        session.setId(null);
        session.setNbInscrits(0);
        session.setStatut(StatutSession.PLANIFIEE);
        return sessionRepository.save(session);
    }

    public LiveSession update(Long id, LiveSession data) {
        LiveSession session = findById(id);
        if (data.getCapaciteMax() < session.getNbInscrits()) {
            throw new BusinessException("La capacité ne peut pas être inférieure au nombre d'inscrits ("
                    + session.getNbInscrits() + ")");
        }
        session.setTitre(data.getTitre());
        session.setDescription(data.getDescription());
        session.setFormateur(data.getFormateur());
        session.setDateDebut(data.getDateDebut());
        session.setDureeMinutes(data.getDureeMinutes());
        session.setLienVisio(data.getLienVisio());
        session.setCapaciteMax(data.getCapaciteMax());
        return sessionRepository.save(session);
    }

    public LiveSession changeStatut(Long id, StatutSession statut) {
        LiveSession session = findById(id);
        if (session.getStatut() == StatutSession.TERMINEE || session.getStatut() == StatutSession.ANNULEE) {
            throw new BusinessException("Une séance " + session.getStatut() + " ne peut plus changer de statut");
        }
        session.setStatut(statut);
        return sessionRepository.save(session);
    }

    public void delete(Long id) {
        LiveSession session = findById(id);
        inscriptionRepository.deleteBySession_Id(id);
        sessionRepository.delete(session);
    }

    // ---------- Inscriptions ----------

    @Transactional(readOnly = true)
    public List<Inscription> findInscriptions(Long sessionId) {
        findById(sessionId);
        return inscriptionRepository.findBySession_Id(sessionId);
    }

    @Transactional(readOnly = true)
    public List<Inscription> findInscriptionsEtudiant(Long etudiantId) {
        return inscriptionRepository.findByEtudiantId(etudiantId);
    }

    public Inscription inscrire(Long sessionId, Long etudiantId, String etudiantNom) {
        LiveSession session = findById(sessionId);
        if (session.getStatut() != StatutSession.PLANIFIEE) {
            throw new BusinessException("Inscription impossible : la séance est " + session.getStatut());
        }
        if (session.getPlacesRestantes() <= 0) {
            throw new BusinessException("La séance est complète");
        }
        if (inscriptionRepository.existsBySession_IdAndEtudiantId(sessionId, etudiantId)) {
            throw new BusinessException("Cet étudiant est déjà inscrit à cette séance");
        }
        Inscription inscription = new Inscription();
        inscription.setSession(session);
        inscription.setEtudiantId(etudiantId);
        inscription.setEtudiantNom(etudiantNom);
        session.setNbInscrits(session.getNbInscrits() + 1);
        sessionRepository.save(session);
        return inscriptionRepository.save(inscription);
    }

    public void desinscrire(Long sessionId, Long inscriptionId) {
        Inscription inscription = inscriptionRepository.findById(inscriptionId)
                .orElseThrow(() -> new NotFoundException("Inscription introuvable : " + inscriptionId));
        if (!inscription.getSession().getId().equals(sessionId)) {
            throw new BusinessException("Cette inscription n'appartient pas à la séance " + sessionId);
        }
        LiveSession session = inscription.getSession();
        session.setNbInscrits(Math.max(0, session.getNbInscrits() - 1));
        sessionRepository.save(session);
        inscriptionRepository.delete(inscription);
    }
}
