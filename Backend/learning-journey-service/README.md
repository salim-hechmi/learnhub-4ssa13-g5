# learning-journey-service

Microservice Learning Journey — Gestion des inscriptions (`Enrollment`), suivi de progression (`LessonProgress`), back-office web et intégration Eureka / Actuator / Swagger.

- **Responsable :** Mohamed Aziz BEN MAMI (`4SSA13 - Groupe G5 - ESPRIT`)
- **Nom Eureka :** `learning-journey-service`
- **Ports :** `8083` (instance par défaut) / `8084` (profil `instance2`)
- **Base de données MySQL :** `learnhub_journey_db`
- **Back-office :** `http://localhost:8083/` (ou via Gateway)
- **Swagger UI :** `http://localhost:8083/swagger-ui.html` (agrégé sur `http://localhost:8080/swagger-ui.html`)
- **Actuator :** `http://localhost:8083/actuator/health`

## Lancement

```powershell
# Instance 1 (port 8083)
mvn spring-boot:run

# Instance 2 (port 8084)
mvn spring-boot:run "-Dspring-boot.run.profiles=instance2"
```

## Endpoints principaux (`/api/enrollments`)
| Méthode | URI | Description |
|---|---|---|
| `POST` | `/api/enrollments` | Créer une inscription |
| `GET` | `/api/enrollments` | Lister les inscriptions (filtre optionnel `?status=`) |
| `GET` | `/api/enrollments/{id}` | Consulter une inscription |
| `PUT` | `/api/enrollments/{id}` | Mettre à jour une inscription |
| `DELETE` | `/api/enrollments/{id}` | Supprimer une inscription |
| `GET` | `/api/enrollments/me` | Inscriptions d'un étudiant (`X-Student-Id`) |
| `GET` | `/api/enrollments/{id}/progress` | Progression détaillée |
| `PUT` | `/api/enrollments/{id}/lessons/{lessonId}/complete` | Marquer une leçon terminée |
| `GET` | `/api/enrollments/check?studentId=...&courseId=...` | Vérifier une inscription |
