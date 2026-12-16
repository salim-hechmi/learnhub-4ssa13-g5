package tn.esprit.learnhub.marketplace.enums;

/** Cycle de vie d'une inscription en liste d'attente sur un cours pas encore publié. */
public enum WaitlistStatus {
    WAITING,    // le cours est en DRAFT : l'étudiant attend sa publication
    CONVERTED,  // course.published reçu : une commande PENDING a été créée au prix réel
    CANCELLED   // retiré par l'étudiant, ou cours déjà acheté entre-temps
}
