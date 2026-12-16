# Rendu — course-service (Nawres Soua) · LearnHub · 4SSA13 G5

Ce document suit l'ordre des 4 consignes du professeur. Pour chaque point : ce qui est fait, où se trouve le code, et comment le démontrer (capture à faire).

| Consigne | Statut | Où |
|---|---|---|
| 1. Gateway, Eureka, Swagger unifié, load balancing, circuit breaker | Fait (groupe) | `Backend/api-gateway` |
| 2. Communication inter-services (4 sync + 3 async) | Fait | `course-service` : `client/`, `service/business/`, `messaging/` |
| 3. Docker (Dockerfile, DockerHub, docker-compose) | Fait | `course-service/Dockerfile`, `docker-compose.yml` |
| 4. Sécurité Keycloak | Fait | `keycloak/realm-export.json`, `course-service/config/` |

---

## 1. API Gateway (travail de groupe)

| Exigence | Réalisation |
|---|---|
| Microservice Gateway enregistré dans Eureka | `api-gateway` (Spring Cloud Gateway, port **8080**), client Eureka |
| Point d'accès unique | Routes `lb://course-service` pour `/api/courses/**`, `/api/categories/**`, `/api/chapters/**`, `/api/lessons/**` |
| Swagger centralisé | http://localhost:8080/swagger-ui.html → menu déroulant « course-service » |
| Algorithme **Random** sur un MS | appliqué à **course-service** (2 instances : 8082 et 8092) — `RandomLoadBalancerConfig` |
| Autre algorithme sur un 2ᵉ MS | **Weighted** sur marketplace-service — `WeightedLoadBalancerConfig` |
| CircuitBreaker + `fallbackUri` | route marketplace → `forward:/fallback/marketplace` (Resilience4j) |

**Captures à faire :**
1. Eureka http://localhost:8761 : 2 instances `COURSE-SERVICE` (8082, 8092) avec leurs ports.
2. Postman : `GET http://localhost:8080/api/courses` (port de la Gateway, pas 8082).
3. Swagger unifié avec course-service sélectionné.
4. Random : appeler 6 fois `GET http://localhost:8080/api/courses` et montrer dans les logs que les 2 instances répondent dans un ordre aléatoire.

---

## 2. Communication inter-services du course-service

Toutes les fonctions ont une logique métier propre au catalogue de cours. Elles sont aussi visibles dans Swagger, sous le tag « Cours - Logique métier inter-services ».

### 2.1 Deux fonctions synchrones vers UN microservice (OpenFeign + Eureka)

| # | Endpoint | Appelle | Logique métier |
|---|---|---|---|
| S1 | `GET /api/courses/{id}/access?studentId=` | marketplace | Accès au contenu : un cours gratuit ou le propriétaire voit tout. Pour un cours payant, l'achat est vérifié. Sans achat, seules les leçons en « aperçu gratuit » sont renvoyées. Si le marketplace est en panne, le refus est appliqué par défaut (*fail-closed*). |
| S2 | `GET /api/courses/instructor/{id}/revenue-report` | marketplace | Rapport de revenus : commandes payées et remboursées par cours, CA net, commission de 20 % et gains de l'instructeur. Il indique aussi le meilleur cours. Le rapport est marqué partiel si le service échoue. |

### 2.2 Deux fonctions synchrones vers DEUX microservices

| # | Endpoint | Appelle | Logique métier |
|---|---|---|---|
| T1 | `GET /api/courses/{id}/health-report` | marketplace + community | Score de santé sur 100 : ventes 35, avis 30, qualité du contenu 25 et remboursements 10. Il donne un verdict (THRIVING → AT_RISK) et des recommandations. |
| T2 | `GET /api/courses/recommendations/{studentId}` | marketplace + learning-journey | Exclut les cours achetés ou suivis, puis déduit les catégories et le niveau de l'étudiant. Les cours publiés sont classés par pertinence (gestion du *cold start*). |

Code : `client/MarketplaceClient`, `CommunityClient`, `LearningJourneyClient`, `client/ExternalCall` (mode dégradé), `service/business/*`.

### 2.3 Trois fonctions asynchrones (RabbitMQ)

| # | Événement consommé | Résultat | Logique métier |
|---|---|---|---|
| A1 | `payment.completed` (marketplace) | `GET /api/courses/{id}/stats` | +1 vente et +CA. Badge **BESTSELLER** à 10 ventes nettes, avec émission de `course.bestseller`. Traitement idempotent. |
| A2 | `order.refunded` (marketplace) | `GET /api/courses/analytics/flagged` | +1 remboursement et −CA. Retrait du badge. Le cours est **signalé** si le taux de remboursement atteint 30 %, avec émission de `course.flagged`. |
| A3 | `course.published` (course-service) | `GET /api/courses/{id}/quality-report` | **Audit qualité automatique** à la publication : score, note A à D et problèmes. Un avertissement `course.quality.warning` est émis si le score est inférieur à 60. |

Code : `messaging/CourseEventListeners`, `config/RabbitMQConfig`, `service/business/CourseStatsService`, `CourseQualityService`.
Scénarios de test détaillés : `GUIDE-TEST-INTER-SERVICES.md`. Tests automatisés : `mvn test` (18 tests).

---

## 3. Docker

### 3.1 Dockerfile du course-service
`Backend/course-service/Dockerfile` est construit en **multi-stage** :
- l'étape Maven compile le jar ;
- l'étape d'exécution garde une JRE 17 alpine, avec un utilisateur non-root et un `HEALTHCHECK` sur `/actuator/health`.

Des Dockerfiles ont aussi été ajoutés pour `eureka-server` et `api-gateway`, ce qui permet de lancer l'ensemble.

### 3.2 DockerHub
```powershell
docker login
cd Backend\course-service
powershell -ExecutionPolicy Bypass -File .\docker-push.ps1 -User <compte-dockerhub>
```
**Capture à faire :** le dépôt `learnhub-course-service` sur hub.docker.com.

### 3.3 docker-compose (racine du projet)
| Condition du prof | Réalisation dans `docker-compose.yml` |
|---|---|
| Chaque MS lié à une base (image docker) | `course-service` → `course-db` (mysql:8.0), `marketplace-service` → `marketplace-db` |
| Même réseau | tous les conteneurs sont sur `learnhub-net` |
| Un volume par image | `course_data`, `rabbitmq_data`, `keycloak_data`, `eureka1_tmp`, `course1_tmp`… |
| Ordre de lancement | `depends_on` + `healthcheck` : bases/RabbitMQ (healthy) → Keycloak (started) → eureka1/eureka2 (healthy) → microservices → gateway |
| Communication entre MS | Gateway → course (HTTP), course ↔ marketplace (Feign via Eureka), marketplace → course (RabbitMQ) |
| Plusieurs instances (load balancing) | **2 Eureka** (`eureka1`, `eureka2`) et **2 course-service** (`course-service-1` 8082, `course-service-2` 8092) |

```powershell
docker compose up -d --build
docker compose ps
```
**Captures à faire :** `docker compose ps` (tous *healthy/running*), Docker Desktop avec les volumes, Eureka montrant les 2 instances de course-service.

---

## 4. Sécurité Keycloak — étapes réalisées

### Étape 1 — Conteneur Keycloak dans docker-compose
Service `keycloak` (image `quay.io/keycloak/keycloak:24.0`, commande `start-dev --import-realm --http-port=8180`). Le port **8180** est choisi parce que la Gateway utilise déjà 8080. Les microservices et la Gateway déclarent `keycloak: { condition: service_started }` dans `depends_on`, avec `restart: unless-stopped`.

### Étape 2 — Configuration du realm (par script)
Fichier `keycloak/realm-export.json`, importé au premier démarrage :

| Élément | Valeur |
|---|---|
| Realm | `learnhub` |
| Client | `learnhub-client` (public, Direct Access Grants activé) |
| Rôles | `STUDENT`, `INSTRUCTOR`, `ADMIN` |
| Utilisateurs | `student1` / `password` (STUDENT) · `instructor1` / `password` (INSTRUCTOR) · `admin` / `admin` (les 3 rôles) |

### Étape 3 — Démarrer et vérifier
```powershell
docker compose up -d --build
```
- Console : http://keycloak:8180 (admin / admin) → realm *learnhub*
- OIDC : http://keycloak:8180/realms/learnhub/.well-known/openid-configuration

### Étape 4 — pom.xml + application.yml du microservice
```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-oauth2-resource-server</artifactId>
</dependency>
```
```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: ${KEYCLOAK_ISSUER_URI:http://keycloak:8180/realms/learnhub}
```

### Étape 5 — Classes de configuration (`com.learnhub.course.config`)
| Classe | Rôle |
|---|---|
| `SecurityConfig` | `SecurityFilterChain` *stateless*, Resource Server JWT, règles d'accès par rôle |
| `FeignAuthConfig` | propagation du jeton dans les appels **synchrones** Feign |
| `RabbitTokenPropagationConfig` | propagation du jeton dans les échanges **asynchrones** RabbitMQ |
| `SwaggerConfig` | bouton **Authorize** (Bearer JWT) dans Swagger |

Règles d'accès du course-service :

| Requête | Accès |
|---|---|
| Actuator, Swagger, `GET` catalogue (`/api/courses`, `/api/courses/{id}`, `/pricing`, `/api/categories`) | public |
| `POST` / `PUT` cours, chapitres, leçons ; `/instructor/{id}/revenue-report` | INSTRUCTOR ou ADMIN |
| `DELETE /api/**`, gestion des catégories, `/api/courses/analytics/**` | ADMIN |
| Tout le reste (accès au contenu, recommandations, health-report, stats…) | authentifié |

### Étape 6 — Convertir les rôles Keycloak en rôles Spring
`SecurityConfig.jwtAuthConverter()` lit `realm_access.roles` et le transforme en `ROLE_STUDENT`, `ROLE_INSTRUCTOR` et `ROLE_ADMIN`. `hasRole("ADMIN")` fonctionne ainsi directement. Le nom de l'utilisateur est pris dans `preferred_username`.

### Étape 7 — Propager le jeton
- **Synchrone (Feign)** : un `RequestInterceptor` ajoute `Authorization: Bearer <jwt>` de l'utilisateur courant à chaque appel vers marketplace, community et learning-journey.
- **Asynchrone (RabbitMQ)** : à l'émission, un `MessagePostProcessor` du `RabbitTemplate` ajoute les en-têtes `Authorization` et `X-User-Id` au message, par exemple quand l'instructeur publie son cours.
- **À la réception**, une *advice* du `@RabbitListener` effectue les étapes suivantes :
  - elle **vérifie** le jeton avec le `JwtDecoder` (signature et issuer) ;
  - elle place l'utilisateur dans le `SecurityContext` pendant le traitement ;
  - les appels Feign faits depuis le consommateur portent donc le même jeton ;
  - un message sans jeton ou avec un jeton expiré est traité en tant que « système », pour ne perdre aucun événement.

### Étape 8 — Aligner le claim `iss`
Le jeton n'est accepté que si `iss` = `http://keycloak:8180/realms/learnhub`. Ajouter dans `C:\Windows\System32\drivers\etc\hosts` (en administrateur) :
```
127.0.0.1 keycloak
```
Le jeton est demandé via `keycloak:8180`, jamais via `localhost:8180`.

### Étape 9 — Obtenir un jeton et tester les droits (via la Gateway)
```powershell
function Get-Token($u, $p) {
  (Invoke-RestMethod -Method Post http://keycloak:8180/realms/learnhub/protocol/openid-connect/token `
    -Body @{ grant_type = "password"; client_id = "learnhub-client"; username = $u; password = $p }).access_token
}
$student = Get-Token student1 password
$instr   = Get-Token instructor1 password
$admin   = Get-Token admin admin
```

| Appel | Jeton | Code attendu |
|---|---|---|
| `GET :8080/api/courses` | aucun | **200** (catalogue public) |
| `GET :8080/api/courses/1/health-report` | aucun | **401** |
| `GET :8080/api/courses/1/health-report` | student1 | **200** (appel sync vers 2 MS) |
| `GET :8080/api/courses/instructor/instr-nawres/revenue-report` | student1 | **403** |
| `GET :8080/api/courses/instructor/instr-nawres/revenue-report` | instructor1 | **200** |
| `DELETE :8080/api/courses/6` | instructor1 | **403** |
| `DELETE :8080/api/courses/6` | admin | **204** |

```powershell
Invoke-WebRequest http://localhost:8080/api/courses/1/health-report -Headers @{Authorization="Bearer $student"}
```
Dans Postman : onglet *Authorization*, type *Bearer Token*, puis coller le jeton.

Ces règles sont aussi vérifiées automatiquement par `SecurityRulesTest` (401 / 403 / 200 et conversion des rôles).

**Captures à faire :** realm learnhub (rôles et utilisateurs), réponse du *token endpoint*, un 401, un 403 et un 200 dans Postman, et le log `Message RabbitMQ traité pour le compte de 'instructor1'` après `PUT /api/courses/{id}/publish`.

> Lancement local **sans** Keycloak (ancien script `start-all.ps1`) : ajouter `--learnhub.security.enabled=false` au lancement du course-service.
