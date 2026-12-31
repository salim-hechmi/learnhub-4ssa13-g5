# LearnHub – Plateforme Intelligente d'Apprentissage en Ligne

[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4.x-brightgreen.svg?logo=springboot)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring_Cloud-2024.x-blue.svg)](https://spring.io/projects/spring-cloud)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED.svg?logo=docker)](https://www.docker.com/)
[![RabbitMQ](https://img.shields.io/badge/RabbitMQ-AMQP-FF6600.svg?logo=rabbitmq)](https://www.rabbitmq.com/)
[![License](https://img.shields.io/badge/Module-AWD_Validation_1-crimson.svg)](#)

> **Projet Académique ESPRIT – Année Universitaire 2026/2027**  
> **Module :** Architecture des Applications Web Distribuées (AWD)  
> **Classe :** 4SSA13 &nbsp;|&nbsp; **Groupe :** G5  
> **Validation 1 :** Présentation du projet et modélisation microservices (Semaine Séance 4)

---

## 👥 Équipe & Responsabilités par Microservice

| Membre | Microservice Attribué | Rôle & Responsabilité Métier | Base de Données |
|---|---|---|---|
| **Selim Hechmi** *(salim-hechmi)* | **`marketplace-service`** &amp; Co-dev `identity-service` | Commandes, panier, transactions sandbox de test, facturation et émission de l'événement `PaymentCompleted` | MySQL (`learnhub_marketplace_db`) |
| **Nawres SOUA** | **`course-service`** | Catalogue officiel, cours, chapitres hiérarchisés et ressources pédagogiques | MySQL (`learnhub_course_db`) |
| **Mohamed Aziz BEN MAMI** | **`learning-journey-service`** | Inscriptions, avancement pas à pas, complétion des leçons et objectifs | MySQL (`learnhub_journey_db`) |
| **Adam NSIRI** | **`assessment-service`** | Quiz, banques de questions, calcul automatique des scores et diplômes certifiants | MySQL (`learnhub_assessment_db`) |
| **Mootez SFAIHI** | **`community-service`** | Avis notés vérifiés (réservés aux inscrits), forums de discussion et badges | MongoDB (`learnhub_community_db`) |
| **Adam NSIRI** | **`ai-learning-coach-service`** *(Avancé)* | *(Technologie avancée : Python, FastAPI, partagé par le groupe)* Plans d'étude et cours conseillés | MongoDB (`learnhub_aicoach_db`) |
| **Adam NSIRI** | **`live-session-service`** | Séances de cours en direct (visio), inscriptions limitées au nombre de places, rendez-vous de mentorat sans chevauchement | MySQL (`learnhub_live_session_db`) |
| **Toute l'équipe** | **`identity-service`** *(Socle commun)* | Authentification sécurisée par jeton JWT, profils, permissions et rôles | MySQL (`learnhub_identity_db`) |

---

## 🎯 Problématique & Solution

- **Problématique :** Les apprenants en ligne sont confrontés à une dispersion importante de leurs outils : plateformes vidéos cloisonnées, exercices sur des sites tiers, absence de suivi centralisé et manque d'accompagnement interactif.
- **Solution LearnHub :** Une plateforme intégrée, hautement modulaire, reliant dans un même parcours utilisateur : catalogue structuré, apprentissage progressif, évaluations certifiantes, paiement en ligne, reconnaissance communautaire et accompagnement intelligent par un coach IA.

---

## 🏛️ Architecture Technique Globale

L'architecture repose sur l'écosystème **Spring Cloud** et respecte scrupuleusement la stack imposée pour le module AWD :

```
                               ┌────────────────────────────────┐
                               │   Application Web Frontend     │ (Port 3000)
                               └───────────────┬────────────────┘
                                               │ HTTP / REST
                                               ▼
                               ┌────────────────────────────────┐
                               │   Spring Cloud API Gateway     │ (Port 8080)
                               │  Routage dynamique & Filtre JWT│
                               └───────────────┬────────────────┘
                                               │
            ┌──────────────────────────────────┴──────────────────────────────────┐
            ▼                                                                     ▼
┌───────────────────────┐                                             ┌───────────────────────┐
│ Netflix Eureka Server │ (:8761 - Découverte de services)            │ Keycloak / Auth JWT   │
└───────────────────────┘                                             └───────────────────────┘
            │                                                                     │
 ───────────┴─────────────────────────────────────────────────────────────────────┴───────────
                                      7 MICROSERVICES SPRING BOOT
 ─────────────────────────────────────────────────────────────────────────────────────────────
  [identity-service]    (:8081) ── MySQL (learnhub_identity_db)
  [course-service]      (:8082) ── MySQL (learnhub_course_db)
  [journey-service]     (:8083) ── MySQL (learnhub_journey_db)
  [assessment-service]  (:8084) ── MySQL (learnhub_assessment_db)
  [marketplace-service] (:8085) ── MySQL (learnhub_marketplace_db)  <-- Selim Hechmi
  [community-service]   (:8086) ── Mysql (learnhub_community_db)
  [ai-coach-service]    (:8087) ── MongoDB (learnhub_aicoach_db)      <-- Technologie Avancée (IA)
  [live-session-service](:8088) ── MySQL (learnhub_live_session_db)
 ─────────────────────────────────────────────────────────────────────────────────────────────
                                 COMMUNICATIONS INTERSERVICES
   * Synchrones (OpenFeign) : Vérifications immédiates (ex: Inscription vérifiée avant avis)
   * Asynchrones (RabbitMQ) : Événements métier découplés (PaymentCompleted, ReviewPosted, etc.)
   * Conteneurisation       : Docker & Docker Compose
```

---

## 📁 Structure du Dépôt Git

Le dépôt respecte rigoureusement l'organisation demandée par l'enseignant :

```text
learnhub-4ssa13-g5/
├── Backend/
│   ├── api-gateway/               # Point d'accès unique, Swagger unifié, load balancing, circuit breaker (:8080)
│   ├── eureka-server/             # Découverte de services, 2 instances répliquées (:8761 / :8762)
│   ├── config-server/             # Configuration centralisée, Spring Cloud Config en mode native (:8888)
│   ├── identity-service/          # Service commun d'authentification et utilisateurs (:8081)
│   ├── course-service/            # Microservice Catalogue et cours (:8082)
│   ├── learning-journey-service/  # Microservice Inscriptions et progression (:8083)
│   ├── assessment-service/        # Microservice Quiz et certifications (:8084)
│   ├── marketplace-service/       # Microservice Commandes, paiements et factures (:8085)
│   ├── community-service/         # Microservice Avis, forums et badges (:8086)
│   ├── ai-learning-coach-service/ # Microservice Avancé IA de tutorat (:8087)
│   ├── live-session-service/      # Microservice Séances live et mentorat (:8088)
│   └── README.md
├── Frontend/                      # Application cliente Web (Port 3000)
├── Documentation/
│   ├── Presentation/              # Support de présentation séance 4 & scripts oraux
│   │   ├── LearnHub_Presentation_Validation1.html
│   │   └── Guide_Oral_Speech_Validation1.md
│   ├── Diagrams/                  # Diagrammes vectoriels SVG & documentation
│   │   ├── architecture_globale_awd.svg
│   │   ├── cas_utilisation_global.svg
│   │   ├── sequence_paiement_inscription.svg
│   │   └── diagrammes_de_classes/ (1 diagramme de classes par microservice)
│   └── Dossier_Technique/         # Dossier technique complet (Markdown, HTML imprimable, LaTeX)
│       ├── Dossier_Technique_Conception_AWD_LearnHub.md
│       ├── Dossier_Technique_Conception_AWD_LearnHub.html
│       └── Dossier_Technique_Conception_AWD_LearnHub.tex
├── docker-compose.yml             # Orchestration locale Docker (Bases MySQL, MongoDB, RabbitMQ)
└── README.md                      # Présentation générale du projet
```

---

## ⚡ Principes Clés AWD Appliqués

1. **Un microservice par capacité métier (Bounded Context) :** Aucun découpage artificiel par table ou par écran.
2. **Database-per-Service :** Chaque microservice est le propriétaire exclusif de sa base de données. Aucune base n'est partagée.
3. **Découplage temporel via RabbitMQ :** 
   - L'événement `PaymentCompleted` (émis par Marketplace) permet à `learning-journey-service` de créer l'inscription de façon asynchrone et idempotente, sans bloquer la commande de l'étudiant.
4. **Appels synchrones maîtrisés via OpenFeign :**
   - Requêtes ciblées de lecture (ex: vérification de publication de cours ou d'inscription active) protégées par un timeout court (2s) et une gestion de repli (Circuit Breaker).
5. **Sécurité Décentralisée JWT :**
   - Jetons émis par le service d'identité et validés localement par chaque microservice via leurs rôles (`ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`).

---

## 🚀 Guide de Démarrage Rapide

### Prérequis
- **JDK 17** ou supérieur installé
- **Apache Maven 3.8+**
- **Docker & Docker Compose** (pour l'infrastructure MySQL / RabbitMQ)
- **Node.js 18+** (pour l'application cliente Frontend)

### 1. Tout lancer avec Docker (recommandé)
```bash
docker compose up -d --build
```
Front : [http://localhost:4200](http://localhost:4200) (connexion Keycloak, ex. `etudiant1` / `etudiant1`) · Gateway : [http://localhost:8080](http://localhost:8080) · Eureka : [http://localhost:8761](http://localhost:8761) · Config Server : [http://localhost:8888](http://localhost:8888/marketplace-service/default) · Keycloak : [http://localhost:8180](http://localhost:8180). Détails dans les sections [Docker](#-docker--images-docker-hub-docker-compose-et-front), [Config Server](#️-config-server--configuration-centralisée) et [Keycloak](#-sécurité-keycloak--jetons-jwt-rôles-et-propagation).

### 2. Sans Docker (développement)
```powershell
Backend\start-all.ps1 -Mode integration    # 2 Eureka, Config Server, 2 course, 2 journey, 2 marketplace, Gateway
cd Frontend\learnhub-client; npm install; npm start   # front sur http://localhost:4200 (proxy /api -> 8080)
```

---

## 🛰️ Découverte de services (Eureka) & Observabilité (Actuator)

### Dashboard Eureka

![Dashboard Eureka 8761](Documentation/Captures/eureka-dashboard-8761.png)

- **Deux serveurs Eureka** répliqués : [http://localhost:8761](http://localhost:8761) et [http://127.0.0.1:8762](http://127.0.0.1:8762). Chacun réplique son registre vers l'autre (*DS Replicas* et *available-replicas* sur la capture), donc les deux affichent les mêmes services. Capture du second serveur : [eureka-dashboard-8762.png](Documentation/Captures/eureka-dashboard-8762.png).
- **Les deux microservices les plus sollicités sont dupliqués** et visibles en même temps :
  - `course-service` (Nawres SOUA) : ports `8082` et `8092` ;
  - `marketplace-service` (Selim Hechmi) : ports `8085` et `8095`.
- Les microservices déclarent les **deux** serveurs dans `eureka.client.service-url.defaultZone` : si l'un tombe, ils restent visibles sur l'autre.
- Détails et marche à suivre pour rendre un service client Eureka : [Backend/eureka-server/README.md](Backend/eureka-server/README.md).

### Intégration marketplace-service ↔ course-service

Avant de créer une commande, le marketplace demande le prix et le statut du cours à `course-service`, **sans connaître son adresse** :

```
marketplace-service ──(1) « où est course-service ? »──► Eureka (8761 / 8762)
        │                                               └─► course-service:8082 , course-service:8092
        └──(2) GET /api/courses/{id}/pricing (OpenFeign + load balancer) ──► l'une des deux instances
```

- Un cours **publié** est vendu au prix renvoyé par course-service. Un cours en **brouillon** est refusé (400).
- Les appels sont **répartis entre les deux instances** de course-service. Exemple après 6 commandes : 5 appels traités par 8082 et 3 par 8092 (métrique `http.server.requests`, captures [8082](Documentation/Captures/loadbalancing-course-8082.png) · [8092](Documentation/Captures/loadbalancing-course-8092.png)).
- Si course-service ne répond pas, un circuit breaker (Resilience4j) renvoie un 503 clair au lieu de bloquer.

### Lancer l'architecture sur un PC du groupe

Prérequis : Java 17+ et Maven. Pour le mode `integration`, MySQL doit tourner sur le port 3306 (Laragon / XAMPP, utilisateur `root` sans mot de passe). Les bases `db_marketplace` et `learnhub_course_db` sont créées automatiquement.

```powershell
cd Backend
powershell -ExecutionPolicy Bypass -File .\start-all.ps1               # 2 Eureka + 2 course + 2 marketplace + Gateway
powershell -ExecutionPolicy Bypass -File .\start-all.ps1 -Mode local   # 2 Eureka + 2 marketplace + Gateway, sans MySQL
.\stop-all.ps1                                                           # tout arrêter
```

Pour tester l'intégration : créer un cours dans course-service (Swagger : http://localhost:8082/swagger-ui.html), le publier (`PUT /api/courses/{id}/publish`), puis le commander dans le marketplace (Swagger : http://localhost:8085/swagger-ui.html, `POST /api/orders` avec `"courseIds": [id]`).

### Endpoints Actuator exposés

`health`, `info`, `metrics`, `env`, `beans`, `mappings`, `loggers`, `configprops`, `threaddump`, `refresh` (sur `/actuator/...`). Les actions en `POST` (`refresh`, `loggers`) exigent un jeton Keycloak ADMIN.

| Endpoint | Capture |
|---|---|
| `/actuator` (liste des endpoints) | [actuator-index-8085.png](Documentation/Captures/actuator-index-8085.png) |
| `/actuator/health` (instance 8085, instance 8095) | [8085](Documentation/Captures/actuator-health-8085.png) · [8095](Documentation/Captures/actuator-health-8095.png) |
| `/actuator/info` | [actuator-info-8085.png](Documentation/Captures/actuator-info-8085.png) |
| `/actuator/metrics` | [actuator-metrics-8085.png](Documentation/Captures/actuator-metrics-8085.png) |
| `/actuator/metrics/http.server.requests` | [actuator-metrics-http-requests-8085.png](Documentation/Captures/actuator-metrics-http-requests-8085.png) |
| `/actuator/metrics/jvm.memory.used` | [actuator-metrics-jvm-memory-8085.png](Documentation/Captures/actuator-metrics-jvm-memory-8085.png) |
| `/actuator/env` | [actuator-env-8085.png](Documentation/Captures/actuator-env-8085.png) |
| `/actuator/mappings` | [actuator-mappings-8085.png](Documentation/Captures/actuator-mappings-8085.png) |
| `/actuator/loggers` | [actuator-loggers-8085.png](Documentation/Captures/actuator-loggers-8085.png) |
| `/actuator/health` du serveur Eureka | [actuator-eureka-health-8761.png](Documentation/Captures/actuator-eureka-health-8761.png) |
| `/actuator/health` de course-service (8082, 8092) | [8082](Documentation/Captures/course-health-8082.png) · [8092](Documentation/Captures/course-health-8092.png) |
| `/api/courses/1/pricing` (contrat lu par le marketplace) | [course-pricing-8082.png](Documentation/Captures/course-pricing-8082.png) |

---

## 🚪 API Gateway : point d'accès unique, Swagger unifié, load balancing et circuit breaker

Code : [Backend/api-gateway](Backend/api-gateway) (Spring Cloud Gateway, port **8080**). Détails : [Backend/api-gateway/README.md](Backend/api-gateway/README.md).

```
Postman / Frontend ──► API Gateway :8080 ──(« où est marketplace-service ? »)──► Eureka 8761 / 8762
                              │
                              ├─ /api/orders/**, /api/payments/**, /api/invoices/** ─► lb://marketplace-service  (Weighted + circuit breaker)
                              ├─ /api/courses/**, /api/categories/**, …             ─► lb://course-service       (Random)
                              └─ identity, learning-journey, assessment, community, ai-coach ─► lb://<service>   (Round Robin)
```

### 1. La Gateway est enregistrée dans Eureka

![Eureka avec la Gateway](Documentation/Captures/eureka-dashboard-gateway-8761.png)

`API-GATEWAY` (8080) apparaît avec les 2 Eureka (8761, 8762), les 2 `course-service` (8082, 8092) et les 2 `marketplace-service` (8085, 8095).

### 2. Point d'accès unique : tout passe par le port 8080

Chaque route utilise `lb://nom-du-service` : la Gateway demande l'adresse à Eureka et ne connaît aucun port de microservice. Les 7 routes sont visibles sur `GET /actuator/gateway/routes` ([capture](Documentation/Captures/gateway-routes.png)).

| Microservice | Endpoint testé **via la Gateway** | Résultat |
|---|---|---|
| marketplace-service | `GET http://localhost:8080/api/orders/stats` | 200 ([capture](Documentation/Captures/gateway-test-marketplace-8080.png)) |
| course-service | `GET http://localhost:8080/api/courses` | 200 ([capture](Documentation/Captures/gateway-test-course-8080.png)) |
| identity-service | `GET http://localhost:8080/api/me` | route prête : le service doit devenir client Eureka |
| learning-journey-service | `GET http://localhost:8080/api/students/{id}/enrollments` | route prête : le service doit devenir client Eureka |
| assessment-service | `GET http://localhost:8080/api/quizzes/1` | route prête : le service doit devenir client Eureka |
| community-service | `GET http://localhost:8080/api/courses/1/reviews` | route prête : le service doit devenir client Eureka |
| ai-learning-coach-service | `GET http://localhost:8080/api/students/{id}/recommendations` | service partagé en Python (FastAPI, MongoDB), client Eureka |

Collection Postman : [Backend/api-gateway/postman/LearnHub-Gateway.postman_collection.json](Backend/api-gateway/postman/LearnHub-Gateway.postman_collection.json) (un dossier par étape : Eureka, un endpoint par microservice, load balancing, circuit breaker). Chaque responsable ajoute la capture Postman de son microservice une fois celui-ci enregistré dans Eureka (dépendance `spring-cloud-starter-netflix-eureka-client` + bloc `eureka:` du yml, voir [Backend/eureka-server/README.md](Backend/eureka-server/README.md)).

### 3. Documentation centralisée : Swagger unifié

**http://localhost:8080/swagger-ui.html** : la liste « Select a definition » contient les 7 microservices. La Gateway récupère la doc OpenAPI de chacun via Eureka (`/docs/<ms>/v3/api-docs`), et « Try it out » envoie les requêtes **à la Gateway** (serveur `http://localhost:8080`).

![Swagger unifié, liste des microservices](Documentation/Captures/gateway-swagger-unifie-liste-ms.png)

Captures complètes : [marketplace-service](Documentation/Captures/gateway-swagger-unifie-marketplace.png) · [course-service](Documentation/Captures/gateway-swagger-unifie-course.png).

### 4. Algorithmes de load balancing (un par microservice)

Configuration : [LoadBalancingConfig.java](Backend/api-gateway/src/main/java/tn/esprit/learnhub/gateway/loadbalancer/LoadBalancingConfig.java). Les autres services gardent l'algorithme par défaut (Round Robin).

| Microservice | Algorithme | Principe | Mesure (20 appels via la Gateway) |
|---|---|---|---|
| course-service (8082, 8092) | **Random** | chaque requête part sur une instance tirée au hasard | 1ʳᵉ série : 5 / 15 ; 2ᵉ série : 9 / 11 |
| marketplace-service (8085, 8095) | **Weighted** (pondéré) | chaque instance annonce un poids dans Eureka (`metadata-map.weight` : 8085 = 3, 8095 = 1) | 15 / 5 à chaque série (75 % / 25 %) |

Nombre de requêtes reçues par chaque instance (`/actuator/metrics/http.server.requests`) : [8085](Documentation/Captures/gateway-lb-weighted-8085.png) · [8095](Documentation/Captures/gateway-lb-weighted-8095.png) · [8082](Documentation/Captures/gateway-lb-random-8082.png) · [8092](Documentation/Captures/gateway-lb-random-8092.png).

### 5. Circuit breaker sur la route du marketplace

Dépendance `spring-cloud-starter-circuitbreaker-reactor-resilience4j`, filtre `CircuitBreaker` sur la route `marketplace-service` avec `fallbackUri: forward:/fallback/marketplace` ([FallbackController.java](Backend/api-gateway/src/main/java/tn/esprit/learnhub/gateway/fallback/FallbackController.java)).

Test réalisé : les deux instances du marketplace sont **arrêtées**, puis `GET http://localhost:8080/api/orders/stats` est appelé plusieurs fois.

1. Les premiers appels échouent (connexion impossible, environ 2 s chacun) : la Gateway renvoie le **fallback** en 503.
2. Dès que le taux d'échec dépasse 50 % (sur 5 appels minimum), le circuit passe à **OPEN** : la Gateway répond par le fallback en **moins de 10 ms**, sans appeler le service (`CallNotPermittedException`).
3. Pendant ce temps, `course-service` reste accessible via la Gateway (200).
4. Après le redémarrage du marketplace, le circuit passe à HALF_OPEN puis revient à **CLOSED** au bout de 15 s.

![Fallback du circuit breaker](Documentation/Captures/gateway-circuitbreaker-fallback.png)

État du circuit : [gateway-circuitbreaker-open.png](Documentation/Captures/gateway-circuitbreaker-open.png) (`/actuator/circuitbreakers`).

---

## 🔗 Communication inter-services du Marketplace (Selim Hechmi)

Le marketplace communique avec **course-service** (Nawres) et **learning-journey-service** (Aziz) en **synchrone** (OpenFeign via Eureka, circuit breaker Resilience4j), et avec RabbitMQ en **asynchrone** (consommateurs avec 3 tentatives puis file de lettres mortes `*.dlq`). Tous les endpoints passent par la Gateway (port 8080).

### Fonctionnalités synchrones avec un microservice (course-service)

| # | Endpoint | Logique métier |
|---|----------|----------------|
| 1 | `POST /api/orders/{id}/revalidate-prices` (et automatiquement au checkout) | **Garde-prix** : le prix d'une commande est un snapshot. Avant d'encaisser, chaque cours est relu sur course-service (prix réel et statut). Si le formateur a changé le prix, le snapshot est mis à jour et le checkout répond **409 `PRICE_CHANGED`** avec l'ancien et le nouveau total. L'étudiant confirme en relançant le paiement. Un cours dépublié rend la commande non payable. |
| 2 | `GET /api/instructors/{instructorId}/sales-report` | **Rapport de ventes formateur** : son catalogue (course-service `/api/courses/instructor/{id}`) croisé avec les ventes, remboursements au prorata du montant rendu, CA net, **part formateur 70 %** et commission plateforme, prix moyen de vente comparé au prix actuel. Réservé à l'ADMIN ou au formateur lui-même. |

### Fonctionnalités synchrones avec deux microservices (course-service + learning-journey-service)

| # | Endpoint | Logique métier |
|---|----------|----------------|
| 3 | `GET /api/library/me` | **Bibliothèque de l'étudiant** : cours payés (marketplace), programme réel (course-service `/curriculum` : leçons, durée) et progression réelle (learning-journey `/api/enrollments/me`). Calcule le temps restant et signale les cours payés pas encore activés (`EN_ATTENTE_ACTIVATION`). Si un service est en panne, la bibliothèque reste consultable avec un avertissement. |
| 4 | `GET /api/orders/{id}/refund-quote` · `POST /api/orders/{id}/refund-request` | **Politique de remboursement**, ligne par ligne : cours archivé ou supprimé par le formateur (course-service) = 100 %. Sinon, dans les 14 jours : progression ≤ 20 % = 100 %, ≤ 50 % = 50 %, au-delà = 0 % (learning-journey). La commande passe à `REFUNDED` avec le montant rendu (total ou partiel), puis `order.refunded` est publié. Si learning-journey ne répond pas, le service refuse de décider (503) plutôt que de rembourser à l'aveugle. |

### Fonctionnalités asynchrones (RabbitMQ)

| # | Flux | Logique métier |
|---|------|----------------|
| 5 | `learnhub.topic` → `course.published` → `marketplace.course-published.queue` | **Liste d'attente** (`POST /api/waitlist`) sur un cours encore en DRAFT. Quand course-service publie le cours, son événement est consommé : chaque étudiant en attente reçoit automatiquement une commande `PENDING` au prix réel de publication. Traitement idempotent : un message rejoué ne crée pas de doublon. |
| 6 | `order.created` → `marketplace.order-expiration.delay-{N}s.queue` (TTL de file, sans consommateur) → dead-letter `order.expiration.due` → `marketplace.order-expiration.queue` | **Expiration des commandes impayées** : chaque commande a un délai de paiement (15 min, 2 min avec `start-all.ps1` pour la démo). À l'échéance, une commande toujours impayée passe à `EXPIRED` et `order.expired` est publié. Le verrou est partagé avec le checkout : une commande payée n'expire jamais. |
| 7 | `invoice.issued` → `marketplace.invoice-mail.queue` → SMTP | **Facture par e-mail** : le paiement répond tout de suite, puis le consommateur envoie la facture HTML (Mailpit de Laragon, http://localhost:8025). Si le SMTP est en panne : 3 tentatives, puis le message va en DLQ. Le paiement n'est jamais annulé. L'envoi est suivi dans la facture (`emailStatus`). |

`payment.completed` (une inscription par cours payé) et `order.refunded` restent publiés pour learning-journey-service.

**Tests :**
- `mvn test` : 20 tests, dont 8 de bout en bout ([InterServiceCommunicationIntegrationTest](Backend/marketplace-service/src/test/java/tn/esprit/learnhub/marketplace/InterServiceCommunicationIntegrationTest.java)).
- Postman ([collection Gateway](Backend/api-gateway/postman/LearnHub-Gateway.postman_collection.json)) : dossier **5** (26 requêtes, 37 assertions) avec les vrais services, puis dossier **6** deux minutes plus tard (expiration).

**Prérequis en mode intégration :**
- **RabbitMQ** (service Windows, interface http://localhost:15672) ;
- **Mailpit** de Laragon (démarré par `start-all.ps1`).

**Pourquoi un TTL de file et non de message :** RabbitMQ n'expire un message que lorsqu'il arrive en tête de file. Si une même file mélange des délais différents (15 min puis 2 min), le message de 15 min bloque ceux de 2 min derrière lui. La file temporisée porte donc le TTL, et son nom contient le délai (`delay-120s`, `delay-900s`) : changer de délai crée une autre file au lieu de provoquer un conflit de déclaration.

### Captures

| Fonctions synchrones (Postman, dossier 5) | Fonctions asynchrones (Postman, dossier 5) |
|---|---|
| ![Synchrone](Documentation/Captures/interservices-postman-synchrone.png) | ![Asynchrone](Documentation/Captures/interservices-postman-asynchrone.png) |

| Expiration 2 min plus tard (dossier 6) | Topologie RabbitMQ (files, consommateurs, liaisons) |
|---|---|
| ![Expiration](Documentation/Captures/interservices-postman-expiration.png) | ![RabbitMQ](Documentation/Captures/interservices-rabbitmq-files.png) |

| Facture reçue dans Mailpit | Rapport Newman (26 requêtes, 37 assertions, 0 échec) |
|---|---|
| ![Mailpit](Documentation/Captures/interservices-mailpit-facture.png) | ![Résumé](Documentation/Captures/interservices-postman-resume.png) |

Note : learning-journey identifie les étudiants par un **id numérique**. Le marketplace ne peut donc relier que les étudiants dont `X-User-Id` est numérique (sinon, il affiche un avertissement).

---

## 🐳 Docker : images Docker Hub, docker compose et front

### Images (Docker Hub : [hub.docker.com/u/dybala10](https://hub.docker.com/u/dybala10))

| Image | Dockerfile | Contenu |
|---|---|---|
| `dybala10/learnhub-eureka-server` | [Backend/eureka-server/Dockerfile](Backend/eureka-server/Dockerfile) | Annuaire Eureka (2 conteneurs répliqués) |
| `dybala10/learnhub-config-server` | [Backend/config-server/Dockerfile](Backend/config-server/Dockerfile) | Configuration centralisée (Spring Cloud Config) |
| `dybala10/learnhub-api-gateway` | [Backend/api-gateway/Dockerfile](Backend/api-gateway/Dockerfile) | Point d'accès unique, load balancing, circuit breaker |
| `dybala10/learnhub-course-service` | [Backend/course-service/Dockerfile](Backend/course-service/Dockerfile) | Catalogue (Nawres) |
| `dybala10/learnhub-learning-journey-service` | [Backend/learning-journey-service/Dockerfile](Backend/learning-journey-service/Dockerfile) | Parcours (Aziz) |
| `dybala10/learnhub-marketplace-service` | [Backend/marketplace-service/Dockerfile](Backend/marketplace-service/Dockerfile) | Commandes, paiements, factures (Selim) |
| `dybala10/learnhub-frontend` | [Frontend/learnhub-client/Dockerfile](Frontend/learnhub-client/Dockerfile) | Front Angular servi par nginx |

Chaque Dockerfile Java est **multi-étapes** : Maven compile le JAR (cache Maven partagé grâce à BuildKit), puis seule une JRE 17 Alpine l'exécute. L'image tourne avec un utilisateur non-root, écrit ses journaux dans `/app/logs` (volume) et déclare un `HEALTHCHECK` sur `/actuator/health`.

Publication : `docker login -u dybala10`, puis [docker-push.ps1](docker-push.ps1) (build, puis push de chaque image avec sa version et `latest`). Versions : `1.0.0` = conteneurisation ; `1.1.0` = sécurité Keycloak (api-gateway, marketplace-service, frontend) ; `1.2.0` = Config Server (api-gateway, marketplace-service ; `config-server` en `1.0.0`).

### docker compose ([docker-compose.yml](docker-compose.yml))

| Exigence | Réalisation |
|---|---|
| Une base par microservice | `course-db`, `journey-db`, `marketplace-db` (MySQL 8, une base par conteneur) |
| Même réseau | Tous les conteneurs sont sur le réseau bridge `learnhub-net` et se joignent par leur nom (`eureka1`, `rabbitmq`, `api-gateway`…) |
| Un volume par conteneur | Bases : `/var/lib/mysql` ; RabbitMQ : `/var/lib/rabbitmq` ; Mailpit : `/data` ; services Java : `/app/logs` ; front : `/var/log/nginx` (15 volumes nommés) |
| Ordre de lancement | `depends_on` + `condition: service_healthy` : bases, RabbitMQ et Mailpit → Eureka 1 et 2 → instance 1 de chaque service → instance 2 → Gateway → front |
| Communication | Synchrone : OpenFeign via Eureka (marketplace → course, marketplace → learning-journey). Asynchrone : RabbitMQ (`course.published`, expiration des commandes, facture par e-mail). Front → nginx → Gateway → services |
| Plusieurs instances | 2 Eureka, 2 course-service, 2 learning-journey-service, 2 marketplace-service |

**Load balancing** (configuré dans la Gateway) : marketplace = **Weighted 3:1**, course = **Random**, learning-journey = **Round Robin**. La Gateway ajoute l'en-tête `X-Served-By` à chaque réponse, avec l'instance Eureka qui a répondu (`course-service:course-2`…). La page **Load balancing** du front envoie N requêtes et affiche la répartition.

Seuls ces ports sont publiés sur la machine ; les microservices ne sont joignables que par la Gateway :

| URL | Service |
|---|---|
| http://localhost:4200 | Front |
| http://localhost:8080 | API Gateway (Swagger unifié : `/swagger-ui.html`) |
| http://localhost:8761 · http://localhost:8762 | Eureka 1 et 2 |
| http://localhost:8888 | Config Server (ex. `/marketplace-service/default`) |
| http://localhost:15673 | RabbitMQ (guest / guest) : 15672 et 5672 restent au RabbitMQ installé sous Windows |
| http://localhost:8025 | Mailpit (factures envoyées par e-mail) |
| http://localhost:8180 | Keycloak (console : admin / admin, realm `learnhub`) |

```bash
docker compose up -d --build     # construire et lancer (environ 2,7 Go de RAM)
docker compose ps                # état et santé des 15 conteneurs
docker compose logs -f marketplace-service-1
docker compose down              # arrêter (les volumes, donc les données, sont conservés)
```

### Captures (pile Docker)

| 15 conteneurs « healthy », images Docker Hub, 15 volumes | Eureka 1 : 2 instances par microservice, réplique eureka2 |
|---|---|
| ![docker compose ps](Documentation/Captures/docker-compose-ps.png) | ![Eureka](Documentation/Captures/docker-eureka-8761.png) |

| RabbitMQ (conteneur) : files, 2 consommateurs, DLQ | Front : load balancing Weighted 3:1 mesuré (X-Served-By) |
|---|---|
| ![RabbitMQ](Documentation/Captures/docker-rabbitmq.png) | ![Load balancing](Documentation/Captures/docker-front-load-balancing.png) |

| Front : accueil, chaque service vérifié via la Gateway | Front : bibliothèque (marketplace + course + learning-journey) |
|---|---|
| ![Accueil](Documentation/Captures/docker-front-accueil.png) | ![Bibliothèque](Documentation/Captures/docker-front-bibliotheque.png) |

Tests sur la pile Docker : Postman dossier 5 → **37/37**, dossier 6 (expiration 2 min plus tard) → **3/3**.
Après un redémarrage complet de Docker, attendre environ une minute : les caches Eureka des services se mettent à jour avec les nouvelles adresses des conteneurs.

### Front ([Frontend/learnhub-client](Frontend/learnhub-client))

Application Angular 18 (composants standalone, signals). Elle n'appelle **que la Gateway** : en Docker, nginx relaie `/api/**` au conteneur `api-gateway:8080` ; avec `npm start`, [proxy.conf.json](Frontend/learnhub-client/proxy.conf.json) relaie vers `localhost:8080`. L'utilisateur se connecte avec **Keycloak** (page de connexion, nginx relaie `/realms/**` au conteneur `keycloak`) ; chaque appel part avec `Authorization: Bearer <jeton>`. Le sélecteur en haut à droite change de compte de démonstration.

| Page | Microservices consommés |
|---|---|
| Accueil | Vérifie en direct course, learning-journey et marketplace, avec l'instance qui répond |
| Catalogue | course-service : cours publiés et à venir, création, prix, publication ; achat et liste d'attente (marketplace) |
| Mon parcours | learning-journey-service : inscriptions, progression leçon par leçon |
| Inter-services | Les 7 fonctionnalités du marketplace : bibliothèque, garde-prix et paiement, remboursement, liste d'attente et expiration, rapport formateur |
| Back office | marketplace-service : tableau de bord, commandes, transactions, factures |
| Load balancing | N requêtes vers un service, répartition par instance (`X-Served-By`) |

---

## ⚙️ Config Server : configuration centralisée

Le **Config Server** ([Backend/config-server](Backend/config-server), port **8888**, Spring Cloud Config en mode *native*) sert la configuration de **marketplace-service** et de l'**API Gateway**. Il s'enregistre dans Eureka (`CONFIG-SERVER`).

![Config Server](Documentation/Captures/config-server.png)

### 1. Fichiers servis ([config-repo](Backend/config-server/src/main/resources/config-repo))

| Fichier | Lu par | Contenu |
|---|---|---|
| [application.yml](Backend/config-server/src/main/resources/config-repo/application.yml) | tous les clients | Signal de vie Eureka, `info.config.*` (preuve dans `/actuator/info`) |
| [marketplace-service.yml](Backend/config-server/src/main/resources/config-repo/marketplace-service.yml) | marketplace-service | **Paramètres métier** : devise, politique de remboursement, part formateur, délai d'expiration des commandes, expéditeur des factures, niveaux de logs |
| [api-gateway.yml](Backend/config-server/src/main/resources/config-repo/api-gateway.yml) | api-gateway | Délais d'appel vers les microservices (`httpclient`), niveau de logs |

Ces paramètres ne sont plus dans l'`application.yml` des services. Chaque client déclare seulement :

```yaml
spring:
  config:
    import: "optional:configserver:${CONFIG_SERVER_URL:http://localhost:8888}"   # Docker : http://config-server:8888
```

`optional:` : si le Config Server est éteint, le service démarre quand même avec les valeurs par défaut du code (`@Value("${marketplace.refund.window-days:14}")`). Dans docker compose, le marketplace et la Gateway attendent que le Config Server soit *healthy*.

### 2. Changer un paramètre sans redémarrer

`RefundPolicyService` est en `@RefreshScope`. Dans Docker, le dossier `config-repo` du projet est monté dans le conteneur : on modifie le fichier, puis on demande à chaque instance de relire sa configuration. `POST /actuator/refresh` (comme tout `POST /actuator/**`) exige un jeton **ADMIN** : 401 sans jeton, 403 avec un jeton STUDENT.

```powershell
# 1. Dans config-repo/marketplace-service.yml : window-days: 14  ->  7
# 2. Relire la configuration sur les 2 instances (jeton ADMIN)
$admin = (Invoke-RestMethod -Method Post http://localhost:8180/realms/learnhub/protocol/openid-connect/token `
  -Body @{ grant_type='password'; client_id='learnhub-front'; username='admin'; password='admin' }).access_token
foreach ($c in 'learnhub-marketplace-1','learnhub-marketplace-2') {
  docker exec $c wget -qO- --post-data= --header=Content-Type:application/json "--header=Authorization: Bearer $admin" http://localhost:8085/actuator/refresh
}   # réponse : ["marketplace.refund.window-days"]
# 3. GET /api/orders/{id}/refund-quote renvoie refundWindowDays = 7
```

Résultat mesuré : 14 jours avant, toujours 14 après la seule modification du fichier, **7 sur les deux instances après le refresh**, sans redémarrage.

Postman ([LearnHub-Gateway](Backend/api-gateway/postman/LearnHub-Gateway.postman_collection.json)) : dossier **8. Config Server** → 11/11 (santé, configuration servie au marketplace et à la Gateway, `info.config` chargé par la Gateway).

## 🔐 Sécurité Keycloak : jetons JWT, rôles et propagation

Keycloak (conteneur `keycloak`, http://localhost:8180) émet les jetons. La **Gateway** et **marketplace-service** sont des *resource servers* OAuth2 : ils vérifient la signature, l'émetteur et l'expiration de chaque jeton. course-service et learning-journey-service sont protégés par la Gateway (aucune requête n'y arrive sans jeton valide).

### 1. Conteneur et realm

- [docker-compose.yml](docker-compose.yml) : service `keycloak` (`quay.io/keycloak/keycloak:24.0`, `start-dev --import-realm`), volume `keycloak-data`, healthcheck sur `/health/ready`. La Gateway, les deux instances du marketplace et le front attendent que Keycloak soit **healthy**.
- [keycloak/realm-export.json](keycloak/realm-export.json), importé au premier lancement :

| Élément | Valeur |
|---|---|
| Realm | `learnhub` (jeton valable 1 h) |
| Client | `learnhub-front` : public, *Direct access grants* et *Standard flow* activés |
| Rôles du realm | `STUDENT`, `INSTRUCTOR`, `ADMIN` |
| Claims ajoutés | `learnhub_user_id` (identifiant métier) et `student_id` (id numérique de learning-journey), issus d'attributs utilisateur |
| Comptes (mot de passe = nom) | `etudiant1` (STUDENT, id 1) · `etudiant2` (STUDENT, id 2) · `formateur` (INSTRUCTOR, instructor-001) · `admin` (ADMIN) |

### 2. Émetteur (claim `iss`) sans modifier le fichier hosts

Un jeton n'est accepté que si son `iss` correspond à l'émetteur attendu. Keycloak est lancé avec `KC_HOSTNAME_URL=http://localhost:8180` : `iss` vaut **toujours** `http://localhost:8180/realms/learnhub`, que le jeton soit demandé par le navigateur, Postman ou nginx. Les services, eux, lisent les clés publiques dans le réseau Docker :

```yaml
spring.security.oauth2.resourceserver.jwt:
  issuer-uri: ${KEYCLOAK_ISSUER:http://localhost:8180/realms/learnhub}                                   # valeur attendue de iss
  jwk-set-uri: ${KEYCLOAK_JWKS:http://localhost:8180/realms/learnhub/protocol/openid-connect/certs}     # Docker : http://keycloak:8080/...
```

### 3. Code ajouté

| Fichier | Rôle |
|---|---|
| [gateway/security/SecurityConfig.java](Backend/api-gateway/src/main/java/tn/esprit/learnhub/gateway/security/SecurityConfig.java) | WebFlux (`@EnableWebFluxSecurity`) : `/api/**` authentifié, règles par rôle (back office = ADMIN, écriture de cours = INSTRUCTOR ou ADMIN), Actuator et Swagger publics, erreurs 401/403 en JSON |
| [gateway/security/JwtIdentityHeadersFilter.java](Backend/api-gateway/src/main/java/tn/esprit/learnhub/gateway/security/JwtIdentityHeadersFilter.java) | Supprime les en-têtes `X-User-*` envoyés par le client et les recrée à partir du jeton (`X-User-Id`, `X-User-Roles`, `X-User-Email`, `X-Student-Id`) |
| [marketplace/security/SecurityConfig.java](Backend/marketplace-service/src/main/java/tn/esprit/learnhub/marketplace/security/SecurityConfig.java) | Servlet (`@EnableWebSecurity`), sans session : mêmes règles, revérifiées dans le service (défense en profondeur) |
| `KeycloakRoleConverter` (Gateway et marketplace) | `realm_access.roles` → autorités `ROLE_*` : `hasRole("ADMIN")` fonctionne |
| [marketplace/config/CurrentUserArgumentResolver.java](Backend/marketplace-service/src/main/java/tn/esprit/learnhub/marketplace/config/CurrentUserArgumentResolver.java) | L'identité des contrôleurs vient des claims du jeton |
| [marketplace/security/FeignAuthConfig.java](Backend/marketplace-service/src/main/java/tn/esprit/learnhub/marketplace/security/FeignAuthConfig.java) | **Appels synchrones** : `RequestInterceptor` Feign qui recopie `Authorization: Bearer`. Le pool du circuit breaker est enveloppé dans `DelegatingSecurityContextExecutorService`, sinon le jeton serait perdu en changeant de thread |
| [marketplace/security/RabbitJwtPropagation.java](Backend/marketplace-service/src/main/java/tn/esprit/learnhub/marketplace/security/RabbitJwtPropagation.java) | **Appels asynchrones** : le jeton part dans l'en-tête AMQP `Authorization` du message ; le consommateur le revalide avec le même `JwtDecoder` et s'exécute avec l'identité de l'utilisateur |
| [Frontend/.../core/identity.ts](Frontend/learnhub-client/src/app/core/identity.ts) | Connexion (grant password), jeton dans chaque appel `/api`, retour à la connexion sur 401 |

### 4. Obtenir un jeton et tester les droits

```powershell
$t = (Invoke-RestMethod -Method Post http://localhost:8180/realms/learnhub/protocol/openid-connect/token `
      -Body @{ grant_type='password'; client_id='learnhub-front'; username='etudiant1'; password='etudiant1' }).access_token
curl.exe -i http://localhost:8080/api/orders/my                                    # 401 sans jeton
curl.exe -i http://localhost:8080/api/orders/my    -H "Authorization: Bearer $t"   # 200
curl.exe -i http://localhost:8080/api/orders/stats -H "Authorization: Bearer $t"   # 403 (ADMIN exigé)
```

| Appel | Attendu | Obtenu |
|---|---|---|
| Sans jeton / jeton falsifié | 401 | 401 |
| Jeton STUDENT : lecture, achat, bibliothèque (Feign) | 200 / 201 | 200 / 201 |
| Jeton STUDENT : statistiques ADMIN, même avec `X-User-Roles: ADMIN` falsifié | 403 | 403 |
| Jeton STUDENT : créer un cours | 403 | 403 |
| Jeton ADMIN : statistiques | 200 | 200 |

Postman ([LearnHub-Gateway](Backend/api-gateway/postman/LearnHub-Gateway.postman_collection.json)) : un script de collection demande le jeton du bon compte avant chaque appel `/api`. Dossier **7. Sécurité Keycloak** → 19/19 ; dossier 5 (communication inter-services) → 37/37.

### 5. Captures

| Jeton d'etudiant1 et droits testés via la Gateway | Console Keycloak : comptes du realm learnhub |
|---|---|
| ![Tests Keycloak](Documentation/Captures/keycloak-tests.png) | ![Utilisateurs](Documentation/Captures/keycloak-console-users.png) |

| Front : connexion Keycloak | Front connecté (jeton STUDENT) : bibliothèque via la Gateway |
|---|---|
| ![Connexion](Documentation/Captures/keycloak-front-login.png) | ![Connecté](Documentation/Captures/keycloak-front-connecte.png) |

---

## 📊 Suivi de Projet & Méthodologie Git

- **Modèle de Branches :** GitFlow
  - `main` : Version livrée et validée.
  - `develop` : Intégration continue.
  - Branches nominatives de travail : `feature/SELIM-marketplace`, etc.
- **Outil de suivi :** Tableau Kanban GitHub Projects / Trello avec découpage des user stories, critères d'acceptation et statuts (À faire, En cours, Revue, Terminé).
- **Rendu Blackboard :** Dépôt Git configuré en visibilité publique avec ajout de l'enseignant en tant que collaborateur.
