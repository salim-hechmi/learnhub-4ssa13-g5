package tn.esprit.learnhub.marketplace.enums;

/** Suivi de l'envoi asynchrone de la facture par e-mail. */
public enum InvoiceEmailStatus {
    QUEUED,     // événement invoice.issued publié, en attente du consommateur
    SENT,       // e-mail remis au serveur SMTP
    NO_EMAIL    // aucune adresse connue : rien à envoyer
}
