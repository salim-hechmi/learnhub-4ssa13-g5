package tn.esprit.learnhub.livesession.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/** Rendez-vous de mentorat individuel entre un mentor et un étudiant. */
@Entity
public class Mentorat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Le mentor est obligatoire")
    private String mentorNom;

    private Long mentorId;

    @NotNull(message = "L'étudiant est obligatoire")
    private Long etudiantId;

    private String etudiantNom;

    @NotBlank(message = "Le sujet est obligatoire")
    private String sujet;

    @NotNull(message = "La date est obligatoire")
    private LocalDateTime dateHeure;

    @Min(value = 15, message = "Durée minimale : 15 minutes")
    private int dureeMinutes = 30;

    @Enumerated(EnumType.STRING)
    private StatutMentorat statut = StatutMentorat.DEMANDE;

    @Column(length = 1000)
    private String notes;

    public Mentorat() {
    }

    public Mentorat(String mentorNom, Long mentorId, Long etudiantId, String etudiantNom,
                    String sujet, LocalDateTime dateHeure, int dureeMinutes) {
        this.mentorNom = mentorNom;
        this.mentorId = mentorId;
        this.etudiantId = etudiantId;
        this.etudiantNom = etudiantNom;
        this.sujet = sujet;
        this.dateHeure = dateHeure;
        this.dureeMinutes = dureeMinutes;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getMentorNom() { return mentorNom; }
    public void setMentorNom(String mentorNom) { this.mentorNom = mentorNom; }
    public Long getMentorId() { return mentorId; }
    public void setMentorId(Long mentorId) { this.mentorId = mentorId; }
    public Long getEtudiantId() { return etudiantId; }
    public void setEtudiantId(Long etudiantId) { this.etudiantId = etudiantId; }
    public String getEtudiantNom() { return etudiantNom; }
    public void setEtudiantNom(String etudiantNom) { this.etudiantNom = etudiantNom; }
    public String getSujet() { return sujet; }
    public void setSujet(String sujet) { this.sujet = sujet; }
    public LocalDateTime getDateHeure() { return dateHeure; }
    public void setDateHeure(LocalDateTime dateHeure) { this.dateHeure = dateHeure; }
    public int getDureeMinutes() { return dureeMinutes; }
    public void setDureeMinutes(int dureeMinutes) { this.dureeMinutes = dureeMinutes; }
    public StatutMentorat getStatut() { return statut; }
    public void setStatut(StatutMentorat statut) { this.statut = statut; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
