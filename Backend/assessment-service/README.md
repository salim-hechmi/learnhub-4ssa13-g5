# assessment-service (port 8084)

Quiz, tentatives, scores et certificats. Base MySQL dédiée `learnhub_assessment_db`. Spring Boot 3.3.5, Spring Cloud 2023.0.3, Java 17.

## Lancer

Avec toute la plateforme, à la racine du dépôt : `docker compose up -d --build`

- Front : http://localhost:4200, page « Évaluations »
- Swagger via la Gateway : http://localhost:8080/swagger-ui.html, définition `assessment-service`
- Tests : `mvn clean verify` (17 tests)

## API (via la Gateway, port 8080)

| Méthode | URI | Rôle | Codes |
|---|---|---|---|
| GET | /api/quizzes | connecté | 200 |
| POST | /api/quizzes | INSTRUCTOR, ADMIN | 201, 400, 403 |
| GET | /api/quizzes/{id} | connecté, sans les bonnes réponses | 200, 404 |
| GET | /api/quizzes/{id}/edition | formateur propriétaire | 200, 403 |
| PUT, DELETE | /api/quizzes/{id} | formateur propriétaire | 200 ou 204, 403, 409 |
| PATCH | /api/quizzes/{id}/status | formateur propriétaire | 200, 403, 409 |
| GET | /api/quizzes/{id}/stats, /attempts | formateur propriétaire | 200, 403 |
| POST | /api/quizzes/{id}/attempts | STUDENT inscrit au cours | 201, 400, 403, 409, 503 |
| GET | /api/attempts/me, /api/attempts/{id} | propriétaire | 200, 404 |
| GET | /api/attempts/students/{studentId}/results | étudiant lui-même, formateur | 200, 403 |
| GET | /api/certificates/me, /{id}, /{id}/pdf | propriétaire | 200, 404 |
| GET | /api/certificates/verify/{code} | public | 200, 404 |

## Communication

**Synchrone (OpenFeign)** : `GET /api/enrollments/check?studentId=&courseId=` sur `learning-journey-service`. 200 : inscrit. 404 : non inscrit, la tentative est refusée (403). Timeout de 2 s et Circuit Breaker : en cas de panne, 503 et rien n'est enregistré.

**Asynchrone (RabbitMQ)** : exchange `learnhub.assessment.exchange`, clé `certificate.issued`, file `community.certificate-issued.queue` et sa `.dlq`. L'événement est d'abord écrit dans la table `outbox_event`, dans la transaction du certificat, puis envoyé : il n'est pas perdu si RabbitMQ est arrêté.

```json
{"eventId":"...","eventType":"CertificateIssued","occurredAt":"...","studentId":"1","studentName":"...",
 "courseId":1,"quizId":3,"quizTitle":"...","certificateId":1,"certificateCode":"LH-CERT-2026-...","score":100}
```

## Certificats

Chaque certificat est signé (HMAC-SHA256). Si une donnée est modifiée directement en base, la vérification publique répond « Signature invalide ». La clé vient de la variable `CERTIFICATE_SECRET`.
