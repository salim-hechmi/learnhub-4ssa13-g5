# learning-journey-service

Inscriptions aux cours, progression, aide à l'étude et bilans de fin de parcours.

- **Responsable :** Mohamed Aziz BEN MAMI (4SSA13, groupe G5, ESPRIT)
- **Nom Eureka :** `learning-journey-service`, ports `8083` et `8084` (profil `instance2`)
- **Base :** MySQL `learnhub_journey_db`
- **Swagger unifié :** http://localhost:8080/swagger-ui.html, liste déroulante « learning-journey-service »

## Lancement

```powershell
# Pile complète (depuis la racine du dépôt)
docker compose up -d --build

# Service seul, avec MySQL sur 3306 ; Keycloak est nécessaire pour appeler /api
mvn clean spring-boot:run
mvn spring-boot:run "-Dspring-boot.run.profiles=instance2"

# Tests (base H2, aucun autre service nécessaire)
mvn test
```

## Fonctions synchrones (OpenFeign + Eureka + circuit breaker)

| N° | Endpoint | Services appelés | Rôle |
|---|---|---|---|
| 1 | `POST /api/enrollments/{id}/sync-curriculum` | course | Réaligne la progression quand le formateur ajoute ou retire des leçons |
| 2 | `GET /api/enrollments/{id}/study-session?minutes=45` | course | Prochaines leçons qui tiennent dans le temps disponible |
| 3 | `POST /api/enrollments/courses/{courseId}` | course + marketplace | Inscription seulement si le cours est publié, et gratuit ou acheté (sinon 402) |
| 4 | `GET /api/enrollments/me/insights` | course + marketplace | Risque d'abandon, temps restant, rythme conseillé, délai de remboursement |

## Fonctions asynchrones (RabbitMQ)

| N° | Message | File | Effet |
|---|---|---|---|
| 1 | `payment.completed` (marketplace) | `journey.payment-completed.queue` | Inscription automatique, ou réactivation après un rachat |
| 2 | `order.refunded` (marketplace) | `journey.order-refunded.queue` | Accès suspendu, progression conservée |
| 3 | `enrollment.completed` (publié par ce service) | `journey.completion-report.queue` | Bilan de fin de parcours : `GET /api/enrollments/{id}/completion-report` |

Après 3 échecs, un message part dans la file `.dlq` correspondante.

## CRUD et progression

| Méthode | URI | Droit |
|---|---|---|
| `POST` | `/api/enrollments` | Étudiant pour lui-même (cours gratuit ou acheté), ADMIN |
| `GET` | `/api/enrollments?status=` | ADMIN, INSTRUCTOR |
| `GET` | `/api/enrollments/{id}` et `/{id}/progress` | Propriétaire, ADMIN |
| `PUT`, `DELETE` | `/api/enrollments/{id}` | ADMIN |
| `GET` | `/api/enrollments/me` | Étudiant (numéro lu dans le jeton) |
| `PUT` | `/api/enrollments/{id}/lessons/{lessonId}/complete` | Propriétaire, ADMIN |
| `GET` | `/api/enrollments/check?studentId=&courseId=` | Tout utilisateur connecté |

Sans jeton : 401. Rôle insuffisant ou inscription d'un autre : 403.

## Démonstration

Importer `postman/LearnHub-Learning-Journey.postman_collection.json` et lancer toute la collection avec le Runner.
