# Rendu — course-service (Nawres Soua) · LearnHub · 4SSA13 G5

Ce document suit l'ordre des 4 consignes du professeur. Pour chaque point : ce qui est fait, où se trouve le code, et la preuve que ça fonctionne. Toutes les captures ont été prises le 16/12/2026 sur l'architecture complète lancée avec `docker compose` (14 conteneurs). Les écrans de réponse HTTP reprennent les vraies réponses obtenues via la Gateway (port 8080).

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

### Captures
Eureka : 2 serveurs répliqués (eureka1:8761, eureka2:8762), 2 instances de COURSE-SERVICE, la Gateway et le marketplace.

![Eureka — instances enregistrées](../../Documentation/Captures/course-service/01-eureka-instances.png)

Requête envoyée au port de la Gateway (8080), et non au port du microservice :

![GET http://localhost:8080/api/courses via la Gateway](../../Documentation/Captures/course-service/02-gateway-get-courses.png)

Swagger unifié servi par la Gateway : un menu déroulant liste tous les microservices.

![Swagger unifié — liste des microservices](../../Documentation/Captures/course-service/03b-swagger-liste-microservices.png)

![Swagger unifié — course-service sélectionné](../../Documentation/Captures/course-service/03-swagger-unifie-course-service.png)

Load balancing **Random** sur course-service : 20 appels via la Gateway, répartis de façon irrégulière entre les 2 instances.

![Load balancing Random — répartition des 20 appels](../../Documentation/Captures/course-service/04-load-balancing-random.png)

Circuit breaker : marketplace-service arrêté (`docker stop`), la Gateway répond par son fallback.

![Circuit breaker — réponse du fallback](../../Documentation/Captures/course-service/05-circuit-breaker-fallback.png)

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

### Captures des fonctions synchrones (via la Gateway, avec jeton Keycloak)
![Swagger — endpoints inter-services du course-service](../../Documentation/Captures/course-service/03c-swagger-endpoints-inter-services.png)

S1 — l'étudiant a acheté le cours (achat vérifié auprès du marketplace) : accès complet.

![S1 — accès accordé (PURCHASED)](../../Documentation/Captures/course-service/10-sync-s1-acces-achete.png)

S1 — sans achat : seules les leçons en aperçu gratuit sont renvoyées (5 leçons verrouillées).

![S1 — accès limité à l’aperçu (NOT_PURCHASED)](../../Documentation/Captures/course-service/11-sync-s1-acces-verrouille.png)

![S2 — rapport de revenus de l’instructeur](../../Documentation/Captures/course-service/12-sync-s2-revenus.png)

T1 — community-service n'est pas encore livré par son responsable : le rapport l'indique (`communityDataAvailable=false`) et utilise une valeur neutre, sans erreur.

![T1 — rapport de santé du cours](../../Documentation/Captures/course-service/13-sync-t1-sante.png)

![T2 — recommandations pour un étudiant](../../Documentation/Captures/course-service/14-sync-t2-recommandations.png)

### 2.3 Trois fonctions asynchrones (RabbitMQ)

| # | Événement consommé | Résultat | Logique métier |
|---|---|---|---|
| A1 | `payment.completed` (marketplace) | `GET /api/courses/{id}/stats` | +1 vente et +CA. Badge **BESTSELLER** à 10 ventes nettes, avec émission de `course.bestseller`. Traitement idempotent. |
| A2 | `order.refunded` (marketplace) | `GET /api/courses/analytics/flagged` | +1 remboursement et −CA. Retrait du badge. Le cours est **signalé** si le taux de remboursement atteint 30 %, avec émission de `course.flagged`. |
| A3 | `course.published` (course-service) | `GET /api/courses/{id}/quality-report` | **Audit qualité automatique** à la publication : score, note A à D et problèmes. Un avertissement `course.quality.warning` est émis si le score est inférieur à 60. |

Code : `messaging/CourseEventListeners`, `config/RabbitMQConfig`, `service/business/CourseStatsService`, `CourseQualityService`.
Scénarios de test détaillés : `GUIDE-TEST-INTER-SERVICES.md`. Tests automatisés : `mvn test` (20 tests).

### Captures des fonctions asynchrones
Les 3 files dédiées du course-service dans RabbitMQ :

![RabbitMQ — files du course-service](../../Documentation/Captures/course-service/15-rabbitmq-files.png)

A1 — un étudiant achète le cours 3 sur le marketplace (39 €). Le marketplace publie `payment.completed`, et le course-service met à jour ses statistiques.

![A1 — statistiques de vente mises à jour](../../Documentation/Captures/course-service/16-async-a1-stats-vente.png)

A3 — à la publication du cours 6, l'audit qualité est calculé en asynchrone : score 55, note C, 3 problèmes, avertissement émis.

![A3 — rapport d’audit qualité](../../Documentation/Captures/course-service/17-async-a3-audit-qualite.png)

---

## 3. Docker

### 3.1 Dockerfile du course-service
`Backend/course-service/Dockerfile` est construit en **multi-stage** :
- l'étape Maven compile le jar ;
- l'étape d'exécution garde une JRE 17 alpine, avec un utilisateur non-root et un `HEALTHCHECK` sur `/actuator/health`.

Des Dockerfiles ont aussi été ajoutés pour `eureka-server` et `api-gateway`, ce qui permet de lancer l'ensemble.

### 3.2 DockerHub
Compte DockerHub : **nawres2004**. Images publiées :

| Image | Tags |
|---|---|
| `nawres2004/learnhub-course-service` | `1.0`, `latest` |
| `nawres2004/learnhub-eureka-server` | `1.0`, `latest` |
| `nawres2004/learnhub-api-gateway` | `1.0`, `latest` |

```powershell
docker login
cd Backend\course-service
powershell -ExecutionPolicy Bypass -File .\docker-push.ps1 -User nawres2004
```
![DockerHub — dépôt nawres2004/learnhub-course-service](../../Documentation/Captures/course-service/32-dockerhub-course-service.png)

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
![docker compose ps — les 14 conteneurs](../../Documentation/Captures/course-service/30-docker-compose-ps.png)

![Volumes Docker et réseau learnhub-net](../../Documentation/Captures/course-service/31-docker-volumes-reseau.png)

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

![Keycloak — rôles du realm learnhub](../../Documentation/Captures/course-service/20-keycloak-realm-roles.png)

![Keycloak — utilisateurs de test](../../Documentation/Captures/course-service/21-keycloak-users.png)

![Keycloak — client learnhub-client](../../Documentation/Captures/course-service/22-keycloak-client.png)

![Configuration OIDC du realm (issuer http://keycloak:8180/realms/learnhub)](../../Documentation/Captures/course-service/23-keycloak-openid-configuration.png)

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

Preuve dans les logs des 2 instances : chaque message `course.published` est traité pour le compte de l'utilisateur qui a publié le cours (`admin`, utilisé par le script de données de démo).

![Logs — jeton propagé dans RabbitMQ](../../Documentation/Captures/course-service/26-rabbitmq-jeton-propage.png)

> Point technique corrigé pendant les tests : à la réception, le client RabbitMQ livre l'en-tête `Authorization` sous forme de `LongString` et non de `String`. Le code le convertit avec `toString()`, et le test `RabbitTokenPropagationTest` couvre ce cas.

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
| `DELETE :8080/api/courses/{id}` (cours temporaire) | instructor1 | **403** |
| `DELETE :8080/api/courses/{id}` (cours temporaire) | admin | **204** |

```powershell
Invoke-WebRequest http://localhost:8080/api/courses/1/health-report -Headers @{Authorization="Bearer $student"}
```
Dans Postman : onglet *Authorization*, type *Bearer Token*, puis coller le jeton. Le même scénario est automatisé par `Backend/course-service/test-securite-keycloak.ps1`.

Ces règles sont aussi vérifiées automatiquement par `SecurityRulesTest` (401 / 403 / 200 et conversion des rôles).

Jeton obtenu pour student1 : le claim `iss` correspond bien à l'`issuer-uri` du service, et les rôles sont dans `realm_access.roles`.

![Claims du jeton Keycloak](../../Documentation/Captures/course-service/24-keycloak-jeton-claims.png)

Exécution réelle de `test-securite-keycloak.ps1` : les 10 appels donnent le code attendu.

![Tests des droits — 401 / 403 / 200 / 204](../../Documentation/Captures/course-service/25-keycloak-tests-droits.png)

> Lancement local **sans** Keycloak (ancien script `start-all.ps1`) : ajouter `--learnhub.security.enabled=false` au lancement du course-service.
