# live-session-service

Microservice **Séances live & mentorat** de LearnHub (port **8088**, base MySQL `learnhub_live_session_db`).

## Fonctionnalités

- **Séances live** : planifier, modifier, supprimer une séance (titre, formateur, date, durée, lien visio, places).
  Cycle de vie `PLANIFIEE → EN_COURS → TERMINEE` (ou `ANNULEE`).
- **Inscriptions** : un étudiant s'inscrit à une séance planifiée. Refus (409) si la séance est complète,
  si l'étudiant est déjà inscrit ou si la séance n'est plus planifiée.
- **Mentorat** : un étudiant demande un rendez-vous à un mentor. Refus (409) si le mentor a déjà un rendez-vous
  qui chevauche ce créneau. Le mentor confirme, puis clôture avec ses notes.

## Endpoints (toujours via la Gateway : http://localhost:8080)

| Méthode | Chemin | Rôle requis |
|---|---|---|
| GET | `/api/live-sessions`, `/api/live-sessions/a-venir`, `/api/live-sessions/{id}` | connecté |
| POST / PUT / DELETE | `/api/live-sessions`, `/api/live-sessions/{id}` | INSTRUCTOR ou ADMIN |
| PATCH | `/api/live-sessions/{id}/statut?statut=EN_COURS` | INSTRUCTOR ou ADMIN |
| GET / POST | `/api/live-sessions/{id}/inscriptions` | connecté |
| DELETE | `/api/live-sessions/{id}/inscriptions/{inscriptionId}` | connecté |
| GET | `/api/live-sessions/etudiants/{etudiantId}/inscriptions` | connecté |
| GET | `/api/live-sessions/instance` (instance qui répond : load balancing) | connecté |
| GET / POST / PUT / DELETE | `/api/mentorats`, `/api/mentorats/{id}` | connecté |
| PATCH | `/api/mentorats/{id}/confirmer`, `/api/mentorats/{id}/terminer` | INSTRUCTOR ou ADMIN |
| PATCH | `/api/mentorats/{id}/annuler` | connecté |

Swagger : http://localhost:8088/swagger-ui.html (ou Swagger unifié de la Gateway : http://localhost:8080/swagger-ui.html, entrée `live-session-service`).

## Lancement

- **Local** (IntelliJ + XAMPP/Laragon, MySQL root sans mot de passe) : lancer `LiveSessionServiceApplication`.
  La base est créée automatiquement, des données de démonstration sont ajoutées au premier démarrage.
- **Sans MySQL** : profil `demo` (base H2 en mémoire) : `-Dspring.profiles.active=demo`.
- **Docker** : `docker compose up -d --build` à la racine du dépôt lance `live-session-db` et deux instances
  (`live-session-service-1`, `live-session-service-2`) enregistrées dans les deux Eureka.
