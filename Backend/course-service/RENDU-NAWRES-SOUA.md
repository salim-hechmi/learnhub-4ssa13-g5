# Rendu — course-service (Nawres Soua) · LearnHub · 4SSA13 G5

Ce document suit l'ordre des 4 consignes du professeur. Pour chaque point : ce qui est fait, où se trouve le code, et la preuve que ça fonctionne. Toutes les captures ont été prises le 16/12/2026 sur l'architecture complète **du groupe** (branche `main` + course-service), lancée avec `docker compose` : 17 conteneurs. Les écrans de réponse HTTP reprennent les vraies réponses obtenues via la Gateway (port 8080), avec un jeton Keycloak.

| Consigne | Statut | Où |
|---|---|---|
| 1. Gateway, Eureka, Swagger unifié, load balancing, circuit breaker | Fait (groupe) | `Backend/api-gateway` |
| 2. Communication inter-services (4 sync + 3 async) | Fait | `course-service` : `client/`, `service/business/`, `messaging/` |
| 3. Docker (Dockerfile, DockerHub, docker-compose) | Fait | `course-service/Dockerfile`, `docker-compose.yml` (groupe) |
| 4. Sécurité Keycloak | Fait | `keycloak/realm-export.json` (groupe), `course-service/config/` |

---

## 1. API Gateway (travail de groupe)

| Exigence | Réalisation |
|---|---|
| Microservice Gateway enregistré dans Eureka | `api-gateway` (Spring Cloud Gateway, port **8080**), client Eureka |
| Point d'accès unique | Routes `lb://course-service` pour `/api/courses/**`, `/api/categories/**`, `/api/chapters/**`, `/api/lessons/**`. La Gateway exige un jeton Keycloak sur toutes les routes `/api/**`. |
| Swagger centralisé | http://localhost:8080/swagger-ui.html → menu déroulant « course-service » |
| Algorithme **Random** sur un MS | appliqué à **course-service** (2 instances : `course-1`, `course-2`) — `RandomLoadBalancerConfig` |
| Autre algorithme sur un 2ᵉ MS | **Weighted** (3:1) sur marketplace-service — `WeightedLoadBalancerConfig` ; Round Robin sur learning-journey |
| CircuitBreaker + `fallbackUri` | route marketplace → `forward:/fallback/marketplace` (Resilience4j) |

### Captures
Eureka : 2 serveurs répliqués (eureka1:8761, eureka2:8762), 2 instances de chaque microservice (course, marketplace, learning-journey), la Gateway et le Config Server.

![Eureka — instances enregistrées](../../Documentation/Captures/course-service/01-eureka-instances.png)

Requête envoyée au port de la Gateway (8080), et non au port du microservice :

![GET http://localhost:8080/api/courses via la Gateway](../../Documentation/Captures/course-service/02-gateway-get-courses.png)

Sans jeton, la Gateway refuse l'appel avant même de contacter le microservice :

![Gateway — appel sans jeton refusé (401)](../../Documentation/Captures/course-service/02b-gateway-sans-jeton.png)

Swagger unifié servi par la Gateway : un menu déroulant liste tous les microservices.

![Swagger unifié — liste des microservices](../../Documentation/Captures/course-service/03b-swagger-liste-microservices.png)

![Swagger unifié — course-service sélectionné](../../Documentation/Captures/course-service/03-swagger-unifie-course-service.png)

Load balancing **Random** sur course-service : 20 appels via la Gateway. L'en-tête de réponse `X-Served-By` indique l'instance qui a répondu, dans un ordre irrégulier.

![Load balancing Random — répartition des 20 appels](../../Documentation/Captures/course-service/04-load-balancing-random.png)

Circuit breaker : les 2 instances de marketplace-service sont arrêtées (`docker stop`), la Gateway répond par son fallback (503).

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
| T2 | `GET /api/courses/recommendations/{studentId}` | marketplace + learning-journey | Exclut les cours achetés (marketplace) ou suivis (`/api/enrollments/me` de learning-journey), puis déduit les catégories et le niveau de l'étudiant. Les cours publiés sont classés par pertinence (gestion du *cold start*). |

Code : `client/MarketplaceClient`, `CommunityClient`, `LearningJourneyClient`, `client/ExternalCall` (mode dégradé), `client/ServiceTokenProvider`, `service/business/*`.

### Captures des fonctions synchrones (via la Gateway, avec jeton Keycloak)
![Swagger — endpoints inter-services du course-service](../../Documentation/Captures/course-service/03c-swagger-endpoints-inter-services.png)

S1 — etudiant1 a acheté le cours 3 (achat vérifié auprès du marketplace) : accès complet.

![S1 — accès accordé (PURCHASED)](../../Documentation/Captures/course-service/10-sync-s1-acces-achete.png)

S1 — etudiant1 n'a pas acheté le cours 1 : seules les leçons en aperçu gratuit sont renvoyées (5 leçons verrouillées).

![S1 — accès limité à l’aperçu (NOT_PURCHASED)](../../Documentation/Captures/course-service/11-sync-s1-acces-verrouille.png)

S2 — rapport complet calculé à partir des commandes réelles du marketplace : 12 commandes payées, 1 remboursée, CA net 642, gains de l'instructeur 513,60.

![S2 — rapport de revenus de l’instructeur](../../Documentation/Captures/course-service/12-sync-s2-revenus.png)

T1 — community-service n'est pas encore livré par son responsable : le rapport l'indique (`communityDataAvailable=false`) et utilise une valeur neutre, sans erreur.

![T1 — rapport de santé du cours](../../Documentation/Captures/course-service/13-sync-t1-sante.png)

T2 — les deux sources répondent (`marketplaceDataAvailable` et `learningJourneyDataAvailable` à `true`).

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
Les files du course-service (`course.*`) à côté de celles des autres membres, dans RabbitMQ. Les messages en attente dans `course.published.queue` sont destinés au community-service, qui n'est pas encore livré. L'audit du course-service lit `course.quality-audit.queue`.

![RabbitMQ — files du course-service](../../Documentation/Captures/course-service/15-rabbitmq-files.png)

A1 — etudiant1 achète le cours 3 sur le marketplace (39,00), via la Gateway. Le marketplace publie `payment.completed`, et le course-service met à jour ses statistiques.

![A1 — statistiques de vente mises à jour](../../Documentation/Captures/course-service/16-async-a1-stats-vente.png)

A3 — à la publication du cours 6, l'audit qualité est calculé en asynchrone : score 55, note C, 3 problèmes, avertissement émis.

![A3 — rapport d’audit qualité](../../Documentation/Captures/course-service/17-async-a3-audit-qualite.png)

---

## 3. Docker

### 3.1 Dockerfile du course-service
`Backend/course-service/Dockerfile` suit le modèle commun du groupe, construit en **multi-stage** :
- l'étape Maven compile le jar, avec un cache Maven BuildKit ;
- l'étape d'exécution garde une JRE 17 alpine, avec un utilisateur non-root `learnhub`, un `HEALTHCHECK` sur `/actuator/health` et les journaux dans `/app/logs` (volume).

### 3.2 DockerHub
Le `docker-compose.yml` du groupe utilise les images du compte du groupe (`dybala10/learnhub-*`). Le course-service a aussi été publié sur le compte personnel **nawres2004** :

| Image | Tags |
|---|---|
| `nawres2004/learnhub-course-service` | `1.0`, `1.1` (version alignée sur le Keycloak du groupe), `latest` |
| `nawres2004/learnhub-eureka-server` | `1.0`, `latest` |
| `nawres2004/learnhub-api-gateway` | `1.0`, `latest` |

```powershell
docker login
docker compose build course-service-1
docker tag dybala10/learnhub-course-service:1.0.0 nawres2004/learnhub-course-service:1.1
docker push nawres2004/learnhub-course-service:1.1
```
![DockerHub — dépôt nawres2004/learnhub-course-service](../../Documentation/Captures/course-service/32-dockerhub-course-service.png)

### 3.3 docker-compose (racine du projet, groupe)
| Condition du prof | Réalisation dans `docker-compose.yml` |
|---|---|
| Chaque MS lié à une base (image docker) | `course-service` → `course-db` (MySQL), `marketplace-service` → `marketplace-db`, `learning-journey-service` → `journey-db` |
| Même réseau | tous les conteneurs sont sur `learnhub-net` |
| Un volume par image | `course-db-data`, `course1-logs`, `course2-logs`, `rabbitmq-data`, `keycloak-data`, `eureka1-logs`… |
| Ordre de lancement | `depends_on` + `healthcheck` : bases, RabbitMQ et Keycloak (healthy) → eureka1/eureka2 → config-server → instance 1 puis instance 2 de chaque MS → Gateway → front |
| Communication entre MS | Gateway → course (HTTP), course ↔ marketplace et learning-journey (Feign via Eureka), marketplace → course (RabbitMQ) |
| Plusieurs instances (load balancing) | **2 Eureka** (`eureka1`, `eureka2`) et **2 instances** de chaque MS (`course-service-1`, `course-service-2`…) |
| Conteneur du front (groupe) | `frontend` (Angular), port 4200 |

```powershell
docker compose up -d --build
docker compose ps
```
![docker compose ps — les 17 conteneurs](../../Documentation/Captures/course-service/30-docker-compose-ps.png)

![Volumes Docker et réseau learnhub-net](../../Documentation/Captures/course-service/31-docker-volumes-reseau.png)

---

## 4. Sécurité Keycloak — étapes réalisées

### Étape 1 — Conteneur Keycloak dans docker-compose
Service `keycloak` (image `quay.io/keycloak/keycloak:24.0`, commande `start-dev --import-realm`), publié sur le port **8180** de la machine (`8180:8080`) parce que la Gateway utilise déjà 8080. `KC_HOSTNAME_URL=http://localhost:8180` fixe l'émetteur des jetons. Les microservices attendent que Keycloak soit *healthy* avant de démarrer.

### Étape 2 — Configuration du realm (par script)
Fichier `keycloak/realm-export.json` (commun au groupe), importé au premier démarrage :

| Élément | Valeur |
|---|---|
| Realm | `learnhub` |
| Client public | `learnhub-front` (front Angular, Postman ; Direct Access Grants activé) |
| Client de service | `course-service` (confidentiel, *service account* avec le rôle ADMIN) — ajouté pour les appels inter-services du course-service |
| Rôles | `STUDENT`, `INSTRUCTOR`, `ADMIN` |
| Utilisateurs | `etudiant1` / `etudiant1` et `etudiant2` / `etudiant2` (STUDENT) · `formateur` / `formateur` (INSTRUCTOR) · `admin` / `admin` (ADMIN) |

### Étape 3 — Démarrer et vérifier
```powershell
docker compose up -d --build
```
- Console : http://localhost:8180 (admin / admin) → realm *learnhub*
- OIDC : http://localhost:8180/realms/learnhub/.well-known/openid-configuration

![Keycloak — rôles du realm learnhub](../../Documentation/Captures/course-service/20-keycloak-realm-roles.png)

![Keycloak — utilisateurs de test](../../Documentation/Captures/course-service/21-keycloak-users.png)

![Keycloak — clients learnhub-front et course-service](../../Documentation/Captures/course-service/22-keycloak-client.png)

![Configuration OIDC du realm (issuer http://localhost:8180/realms/learnhub)](../../Documentation/Captures/course-service/23-keycloak-openid-configuration.png)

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
          issuer-uri: ${KEYCLOAK_ISSUER:http://localhost:8180/realms/learnhub}
          jwk-set-uri: ${KEYCLOAK_JWKS:http://localhost:8180/realms/learnhub/protocol/openid-connect/certs}
```
Dans Docker, `KEYCLOAK_JWKS` vaut `http://keycloak:8080/...` : les clés publiques sont lues dans le réseau interne. C'est la même convention que la Gateway et le marketplace (ancre `keycloak-env` du compose).

### Étape 5 — Classes de configuration (`com.learnhub.course.config`)
| Classe | Rôle |
|---|---|
| `SecurityConfig` | `SecurityFilterChain` *stateless*, Resource Server JWT, règles d'accès par rôle |
| `FeignAuthConfig` | propagation du jeton dans les appels **synchrones** Feign |
| `RabbitTokenPropagationConfig` | propagation du jeton dans les échanges **asynchrones** RabbitMQ |
| `SwaggerConfig` | bouton **Authorize** (Bearer JWT) dans Swagger |
| `client/ServiceTokenProvider` | jeton du compte de service `course-service` (flux `client_credentials`, mis en cache) |

Règles d'accès du course-service. Il revérifie les droits même derrière la Gateway (défense en profondeur) :

| Requête | Accès |
|---|---|
| Actuator, Swagger, `GET` catalogue (`/api/courses`, `/api/courses/{id}`, `/pricing`, `/api/categories`) | public dans le service (la Gateway exige quand même un jeton) |
| `POST` / `PUT` cours, chapitres, leçons ; `/instructor/{id}/revenue-report` | INSTRUCTOR ou ADMIN |
| `DELETE /api/**`, gestion des catégories, `/api/courses/analytics/**` | ADMIN |
| Tout le reste (accès au contenu, recommandations, health-report, stats…) | authentifié |

### Étape 6 — Convertir les rôles Keycloak en rôles Spring
`SecurityConfig.jwtAuthConverter()` lit `realm_access.roles` et le transforme en `ROLE_STUDENT`, `ROLE_INSTRUCTOR` et `ROLE_ADMIN`. `hasRole("ADMIN")` fonctionne ainsi directement. Le nom de l'utilisateur est pris dans `preferred_username`.

### Étape 7 — Propager le jeton
- **Synchrone (Feign)** : un `RequestInterceptor` ajoute `Authorization: Bearer <jwt>` de l'utilisateur courant à chaque appel vers marketplace, community et learning-journey (par exemple S1 : « cet étudiant a-t-il acheté le cours ? »).
- **Synchrone, agrégats de back-office** : la liste de toutes les commandes d'un cours (S2, T1) est réservée à l'ADMIN dans le marketplace. Le course-service vérifie d'abord le rôle de l'utilisateur (INSTRUCTOR ou ADMIN). Il appelle ensuite le marketplace avec le jeton de **son propre compte de service** (`client_credentials`), jamais avec des en-têtes falsifiables.
- **Asynchrone (RabbitMQ)** : à l'émission, un `MessagePostProcessor` du `RabbitTemplate` ajoute les en-têtes `Authorization` et `X-User-Id` au message, par exemple quand le formateur publie son cours.
- **À la réception**, une *advice* du `@RabbitListener` effectue les étapes suivantes :
  - elle **vérifie** le jeton avec le `JwtDecoder` (signature et issuer) ;
  - elle place l'utilisateur dans le `SecurityContext` pendant le traitement ;
  - les appels Feign faits depuis le consommateur portent donc le même jeton ;
  - un message sans jeton ou avec un jeton expiré est traité en tant que « système », pour ne perdre aucun événement.

Preuve dans les logs : le formateur publie un cours via la Gateway, et le message `course.published` est traité « pour le compte de 'formateur' », puis l'audit qualité s'exécute.

![Logs — jeton propagé dans RabbitMQ](../../Documentation/Captures/course-service/26-rabbitmq-jeton-propage.png)

> Point technique corrigé pendant les tests : à la réception, le client RabbitMQ livre l'en-tête `Authorization` sous forme de `LongString` et non de `String`. Le code le convertit avec `toString()`, et le test `RabbitTokenPropagationTest` couvre ce cas.

### Étape 8 — Aligner le claim `iss`
Le jeton n'est accepté que si `iss` = `issuer-uri` = `http://localhost:8180/realms/learnhub`. Keycloak fixe cette valeur avec `KC_HOSTNAME_URL`, quel que soit le chemin par lequel le jeton est demandé : depuis la machine (`localhost:8180`) ou depuis un conteneur (`keycloak:8080`, compte de service). Aucune modification du fichier `hosts` n'est donc nécessaire.

### Étape 9 — Obtenir un jeton et tester les droits (via la Gateway)
```powershell
function Get-Token($u, $p) {
  (Invoke-RestMethod -Method Post http://localhost:8180/realms/learnhub/protocol/openid-connect/token `
    -Body @{ grant_type = "password"; client_id = "learnhub-front"; username = $u; password = $p }).access_token
}
$student = Get-Token etudiant1 etudiant1
$instr   = Get-Token formateur formateur
$admin   = Get-Token admin admin
```

| Appel | Jeton | Code attendu |
|---|---|---|
| `GET :8080/api/courses` | aucun | **401** (refus de la Gateway) |
| `GET :8080/api/courses` | etudiant1 | **200** |
| `GET :8080/api/courses/1/health-report` | aucun | **401** |
| `GET :8080/api/courses/1/health-report` | etudiant1 | **200** (appel sync vers 2 MS) |
| `GET :8080/api/courses/instructor/instr-nawres/revenue-report` | etudiant1 | **403** |
| `GET :8080/api/courses/instructor/instr-nawres/revenue-report` | formateur | **200** |
| `GET :8080/api/courses/analytics/flagged` | formateur / admin | **403** / **200** |
| `DELETE :8080/api/courses/{id}` (cours temporaire) | formateur | **403** |
| `DELETE :8080/api/courses/{id}` (cours temporaire) | admin | **204** |

```powershell
Invoke-WebRequest http://localhost:8080/api/courses/1/health-report -Headers @{Authorization="Bearer $student"}
```
Dans Postman : onglet *Authorization*, type *Bearer Token*, puis coller le jeton. Le même scénario est automatisé par `Backend/course-service/test-securite-keycloak.ps1`.

Ces règles sont aussi vérifiées automatiquement par `SecurityRulesTest` (401 / 403 / 200 et conversion des rôles).

Jeton obtenu pour etudiant1 : le claim `iss` correspond bien à l'`issuer-uri` du service, et les rôles sont dans `realm_access.roles`.

![Claims du jeton Keycloak](../../Documentation/Captures/course-service/24-keycloak-jeton-claims.png)

Exécution réelle de `test-securite-keycloak.ps1` : les 11 appels donnent le code attendu.

![Tests des droits — 401 / 403 / 200 / 204](../../Documentation/Captures/course-service/25-keycloak-tests-droits.png)

> Lancement local **sans** Keycloak (ancien script `start-all.ps1`) : ajouter `--learnhub.security.enabled=false` au lancement du course-service.
