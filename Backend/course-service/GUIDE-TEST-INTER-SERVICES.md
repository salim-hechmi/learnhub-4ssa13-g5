# course-service — fonctionnalités inter-services (guide de test)

Responsable : Nawres Soua · seul `course-service` a été modifié (aucun autre microservice touché).

## Vue d'ensemble

| # | Type | Endpoint (course-service, port 8082 / Gateway 8080) | Services appelés | Logique métier |
|---|------|------------------------------------------------------|------------------|----------------|
| S1 | Sync, 1 service | `GET /api/courses/{id}/access?studentId=` | marketplace | Cours gratuit / instructeur propriétaire = accès total. Cours payant : vérifie l'achat (Feign `check-purchase`). Sans achat : **seules les leçons « aperçu gratuit »** sont renvoyées, les autres (et leurs URLs) sont masquées. Marketplace en panne → *fail-closed* (aperçu seulement). |
| S2 | Sync, 1 service | `GET /api/courses/instructor/{instructorId}/revenue-report` | marketplace | Pour chaque cours de l'instructeur : commandes PAYÉES et REMBOURSÉES (pagination parcourue), CA net, commission plateforme (20 %), gains instructeur, part de chaque cours, meilleur cours. Rapport partiel signalé (`complete=false`) si le marketplace échoue. |
| T1 | Sync, **2 services** | `GET /api/courses/{id}/health-report` | marketplace + community | Score de santé /100 = ventes (35) + satisfaction des avis (30) + qualité du contenu (25) + faible taux de remboursement (10) → verdict `THRIVING / STABLE / NEEDS_ATTENTION / AT_RISK` + recommandations actionnables. Un service absent dégrade le score (valeur neutre) sans erreur. |
| T2 | Sync, **2 services** | `GET /api/courses/recommendations/{studentId}?limit=5` | marketplace + learning-journey | Cours possédés = achats payés ∪ inscriptions. Déduit catégories préférées + niveau atteint, classe les autres cours publiés (catégorie, niveau suivant, gratuit, popularité, bestseller). Cold start géré. |
| A1 | **Async** RabbitMQ | consomme `payment.completed` (marketplace) → lire `GET /api/courses/{id}/stats` | — | +1 vente, +CA, **badge BESTSELLER** à 10 ventes nettes (événement `course.bestseller` émis). Idempotent (table `processed_event`). |
| A2 | **Async** RabbitMQ | consomme `order.refunded` (marketplace) → `GET /api/courses/{id}/stats`, `GET /api/courses/analytics/flagged` | — | +1 remboursement, −CA, retrait du badge, **signalement du cours** si taux de remboursement ≥ 30 % (≥ 3 ventes) → événement `course.flagged`. |
| A3 | **Async** RabbitMQ | consomme `course.published` (course-service) → `GET /api/courses/{id}/quality-report` | — | **Audit qualité automatique** du contenu à la publication (score, grade A-D, problèmes) ; événement `course.quality.warning` si score < 60. |

Technique : OpenFeign + Eureka (`marketplace-service`, `community-service`, `learning-journey-service`), timeouts Feign (2 s / 5 s), appels en mode dégradé (`ExternalCall`), 3 files RabbitMQ dédiées (`course.payment-completed.queue`, `course.order-refunded.queue`, `course.quality-audit.queue`) liées aux exchanges existants — la file `journey.payment-completed.queue` du learning-journey n'est pas affectée. Les paramètres métier sont dans `application.yml` (`course.business.*`).

> **Dépendances réelles** : `community-service` et `learning-journey-service` sont encore des squelettes dans le dépôt (le community ne compile même pas). Les endpoints T1 et T2 fonctionnent dès maintenant en mode dégradé (`communityDataAvailable=false`, `learningJourneyDataAvailable=false`) et utiliseront automatiquement les vraies données dès que ces services seront démarrés et enregistrés dans Eureka, sans changer une ligne de course-service.

## 1. Préparer l'environnement

1. MySQL démarré (Laragon/XAMPP, `root` sans mot de passe).
2. **RabbitMQ** (uniquement pour A1-A3) : non lancé par `start-all.ps1`. Installer RabbitMQ (+ Erlang) ou Docker :
   ```powershell
   docker run -d --name rabbit -p 5672:5672 -p 15672:15672 rabbitmq:3-management
   ```
3. Démarrer l'architecture (depuis `Backend`) :
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\start-all.ps1
   ```
   (Eureka, 2× course-service 8082/8092, 2× marketplace 8085/8095, gateway 8080.) **Reconstruire d'abord le jar** pour intégrer ces changements : `cd course-service; mvn -DskipTests package` puis relancer.
4. Jeu de données (cours 1 à 6 alignés sur le seed du marketplace) — idéalement sur une base vide (`DROP DATABASE learnhub_course_db;`) pour obtenir les ids 1..6 :
   ```powershell
   cd course-service
   powershell -ExecutionPolicy Bypass -File .\seed-demo-data.ps1
   ```
   Le cours 6 est volontairement pauvre (audit qualité en avertissement). Tout est aussi testable depuis **Swagger** : http://localhost:8082/swagger-ui.html (tag « Cours - Logique métier inter-services ») ou http://localhost:8080/swagger-ui.html.

Étudiants du seed marketplace : Yasmine `a1b2c3d4-0000-4000-8000-000000000001` (a acheté les cours 1 et 2), Karim `…0002`, Inès `…0003`, Mehdi `…0004`, Salma `…0005`. Instructeur du seed : `instr-nawres`.

## 2. Tester les fonctionnalités synchrones

```powershell
$y = "a1b2c3d4-0000-4000-8000-000000000001"
```

**S1 — accès au contenu** (marketplace)
```powershell
# Yasmine a acheté le cours 1 -> accessGranted=true, reason=PURCHASED, curriculum complet
Invoke-RestMethod "http://localhost:8082/api/courses/1/access?studentId=$y" | ConvertTo-Json -Depth 6
# Inconnu -> accessGranted=false, reason=NOT_PURCHASED, seule la leçon "aperçu gratuit" est renvoyée (lockedLessons=5)
Invoke-RestMethod "http://localhost:8082/api/courses/1/access?studentId=inconnu" | ConvertTo-Json -Depth 6
# Instructeur propriétaire -> INSTRUCTOR_OWNER
Invoke-RestMethod "http://localhost:8082/api/courses/1/access?studentId=instr-nawres" | ConvertTo-Json -Depth 3
```
Résilience : arrêtez les 2 marketplace puis relancez l'appel « inconnu » → `reason=MARKETPLACE_UNAVAILABLE` (aucun accès accordé par défaut).

**S2 — revenus d'un instructeur** (marketplace)
```powershell
Invoke-RestMethod "http://localhost:8082/api/courses/instructor/instr-nawres/revenue-report" | ConvertTo-Json -Depth 5
```
Attendu avec le seed : 6 cours, `netRevenue` 603.00, `platformFee` 120.60, `instructorEarnings` 482.40, meilleur cours « React … », `complete=true`.

**T1 — santé d'un cours** (marketplace + community)
```powershell
Invoke-RestMethod "http://localhost:8082/api/courses/1/health-report" | ConvertTo-Json -Depth 4   # contenu 100/100
Invoke-RestMethod "http://localhost:8082/api/courses/6/health-report" | ConvertTo-Json -Depth 4   # contenu faible -> recommandations
```

**T2 — recommandations** (marketplace + learning-journey)
```powershell
Invoke-RestMethod "http://localhost:8082/api/courses/recommendations/$y?limit=3" | ConvertTo-Json -Depth 4  # exclut les cours 1 et 2, favorise leur catégorie / le niveau suivant
Invoke-RestMethod "http://localhost:8082/api/courses/recommendations/nouveau?limit=3" | ConvertTo-Json -Depth 4 # cold start
```

> Directement sur les services (sans Gateway) il n'y a pas besoin de token. Via la Gateway (8080) utilisez les mêmes chemins.

## 3. Tester les fonctionnalités asynchrones (RabbitMQ démarré)

Redémarrez course-service après avoir lancé RabbitMQ ; la console http://localhost:15672 (guest/guest) doit montrer les files `course.payment-completed.queue`, `course.order-refunded.queue`, `course.quality-audit.queue`.

**A3 — audit qualité à la publication**
```powershell
# Créez un cours (DRAFT) puis publiez-le : l'audit est généré en asynchrone
Invoke-RestMethod -Method Put "http://localhost:8082/api/courses/6/publish" | Out-Null
Invoke-RestMethod "http://localhost:8082/api/courses/6/quality-report" | ConvertTo-Json -Depth 4
```
Cours 6 attendu : score 55, grade `C`, 3 problèmes (un seul chapitre, chapitre sans leçon, < 5 leçons) → événement `course.quality.warning` visible dans RabbitMQ.

**A1 — vente → statistiques + BESTSELLER** (flux réel via le marketplace)
```powershell
$h = @{ "X-User-Id" = "etudiant-test-1"; "X-User-Roles" = "STUDENT" }
$order = Invoke-RestMethod -Method Post http://localhost:8085/api/orders -Headers $h -ContentType "application/json" -Body '{"courseIds":[3]}'
Invoke-RestMethod -Method Post http://localhost:8085/api/payments/checkout -Headers $h -ContentType "application/json" `
  -Body (@{ orderId = $order.id; method = "STRIPE"; cardNumber = "4242424242424242" } | ConvertTo-Json)
Start-Sleep 2
Invoke-RestMethod "http://localhost:8082/api/courses/3/stats"        # salesCount=1, revenue=39.00
```
Répétez avec `X-User-Id` différents (un étudiant ne peut pas racheter le même cours : erreur 409) jusqu'à 10 ventes → `bestseller=true` ; `GET /api/courses/analytics/bestsellers` liste le cours.

**A2 — remboursement → signalement qualité** (admin du marketplace)
```powershell
$admin = @{ "X-User-Id" = "admin-1"; "X-User-Roles" = "ADMIN" }
Invoke-RestMethod -Method Post "http://localhost:8085/api/orders/$($order.id)/refund" -Headers $admin | Out-Null
Start-Sleep 2
Invoke-RestMethod "http://localhost:8082/api/courses/3/stats"              # refundCount=1, revenue en baisse
Invoke-RestMethod "http://localhost:8082/api/courses/analytics/flagged"    # le cours apparaît dès que refunds/ventes >= 30 % avec >= 3 ventes
```

**Sans marketplace** : publier directement dans RabbitMQ (console 15672 → exchange `learnhub.marketplace.exchange` → *Publish message*, propriété `content_type = application/json`) :
- routing key `payment.completed` : `{"studentId":"s1","courseId":3,"orderId":900,"paidAt":"2026-12-09T10:00:00"}`
- routing key `order.refunded` : `{"studentId":"s1","orderId":900,"courseIds":[3],"refundedAt":"2026-12-09T11:00:00"}`

Idempotence : publiez deux fois le même message → `salesCount` n'augmente qu'une fois.

## 4. Tests automatisés (sans RabbitMQ ni MySQL)

```powershell
cd Backend\course-service
mvn test -Dtest=AsyncBusinessLogicTest,QualityEvaluationTest
```
12 tests : désérialisation des messages du marketplace (en-tête `__TypeId__` étranger), idempotence, BESTSELLER, remboursements/signalement, règles de l'audit qualité.

## 5. Résumé des fichiers ajoutés / modifiés (course-service uniquement)

- `client/` — `MarketplaceClient`, `CommunityClient`, `LearningJourneyClient` (Feign), `ExternalCall`, `dto/ExternalDtos`
- `service/business/` — `CourseAccessService`, `InstructorRevenueService`, `CourseHealthService`, `StudentRecommendationService`, `CourseStatsService`, `CourseQualityService`
- `messaging/CourseEventListeners` + `messaging/event/*` — 3 `@RabbitListener`
- `controller/CourseInsightController`, `dto/business/BusinessDtos`
- `model/` + `repository/` — `CourseSalesStats`, `ProcessedEvent`, `CourseQualityReport` (tables créées automatiquement par `ddl-auto: update`)
- modifiés : `RabbitMQConfig` (files, bindings, convertisseur JSON), `CourseEventPublisher` (`publishEvent`), `application.yml`
- `seed-demo-data.ps1`, `src/test/…`
