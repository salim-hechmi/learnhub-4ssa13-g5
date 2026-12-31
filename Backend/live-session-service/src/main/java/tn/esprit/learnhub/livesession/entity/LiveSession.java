package tn.esprit.learnhub.livesession.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/** Une séance de cours en direct (visioconférence) animée par un formateur. */
@Entity
public class LiveSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Le titre est obligatoire")
    private String titre;

    @Column(length = 1000)
    private String description;

    @NotBlank(message = "Le formateur est obligatoire")
    private String formateur;

    @NotNull(message = "La date de début est obligatoire")
    private LocalDateTime dateDebut;

    @Min(value = 15, message = "Durée minimale : 15 minutes")
    private int dureeMinutes = 60;

    private String lienVisio;

    @Min(value = 1, message = "Il faut au moins 1 place")
    private int capaciteMax = 30;

    private int nbInscrits;

    @Enumerated(EnumType.STRING)
    private StatutSession statut = StatutSession.PLANIFIEE;

    public LiveSession() {
    }

    public LiveSession(String titre, String description, String formateur, LocalDateTime dateDebut,
                       int dureeMinutes, String lienVisio, int capaciteMax) {
        this.titre = titre;
        this.description = description;
        this.formateur = formateur;
        this.dateDebut = dateDebut;
        this.dureeMinutes = dureeMinutes;
        this.lienVisio = lienVisio;
        this.capaciteMax = capaciteMax;
    }

    public int getPlacesRestantes() {
        return Math.max(0, capaciteMax - nbInscrits);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitre() { return titre; }
    public void setTitre(String titre) { this.titre = titre; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getFormateur() { return formateur; }
    public void setFormateur(String formateur) { this.formateur = formateur; }
    public LocalDateTime getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDateTime dateDebut) { this.dateDebut = dateDebut; }
    public int getDureeMinutes() { return dureeMinutes; }
    public void setDureeMinutes(int dureeMinutes) { this.dureeMinutes = dureeMinutes; }
    public String getLienVisio() { return lienVisio; }
    public void setLienVisio(String lienVisio) { this.lienVisio = lienVisio; }
    public int getCapaciteMax() { return capaciteMax; }
    public void setCapaciteMax(int capaciteMax) { this.capaciteMax = capaciteMax; }
    public int getNbInscrits() { return nbInscrits; }
    public void setNbInscrits(int nbInscrits) { this.nbInscrits = nbInscrits; }
    public StatutSession getStatut() { return statut; }
    public void setStatut(StatutSession statut) { this.statut = statut; }
}
