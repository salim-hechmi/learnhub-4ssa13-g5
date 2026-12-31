# LearnHub — Community & Feedback (Microservices AWD : Ch3 à Ch9)

Plateforme microservices construite autour du multi-module Maven [community-feedback-platform](file:///C:/Users/mongi/community-feedback-service-mysql/community-feedback-platform/pom.xml) :

| Service | Port | Base de données / Rôle | Eureka name |
|---|---|---|---|
| **eureka-server** | `8761` | Annuaire de découverte (Register, Renew, Fetch, Cancel) | — |
| **api-gateway** | `8080` | Point d'entrée unique (Spring Cloud Gateway, CircuitBreaker, Fallback, Swagger unifié) | `api-gateway` |
| **user-service** | `8081` | H2 (`userdb`) — Membres, rôles et inscriptions (`/api/users`, `/api/enrollments/verify/{userId}`) | `user-service` |
| **community-service** (`community-feedback-service`) | `8085` | MySQL (`learnhub_community_db`) — Avis, fils de discussion, badges, attributions | `community-service` |
| **Keycloak** | `8180` | Serveur d'autorisation OAuth2 / OIDC (`LearnHub_Realm`) | — |
| **RabbitMQ** | `5672` / `15672` | Broker AMQP asynchrone (`communityQueue`, `certificateIssuedQueue`) | — |

## Architecture

```mermaid
flowchart LR
    Client["Client / Postman / Backoffice"] --> GW["API Gateway (:8080)\nSpring Cloud Gateway + Resilience4j"]
    GW -->|Découverte / lb://| EU["Eureka Server (:8761)\n(EUREKA_URL)"]
    GW -->|/api/users/**, /api/enrollments/**| US["user-service (:8081)\nH2 (userdb)"]
    GW -->|/api/reviews/**, /threads/**, /badges/**, /user-badges/**| CS["community-service (:8085)\nMySQL + OpenAPI/Swagger"]
    CS --> DB[("MySQL 8 (:3306)\nlearnhub_community_db")]
    CS -->|Synchrone : OpenFeign + CB| US
    CS -->|Asynchrone : AMQP| RMQ["RabbitMQ (:5672 / UI :15672)"]
    RMQ -->|@RabbitListener| CS
```

## Chapitre 4 — Eureka : API REST `/eureka/apps` & Découverte

### Exemple d'appel REST direct à Eureka
```bash
curl -H "Accept: application/json" http://localhost:8761/eureka/apps
```
Ou pour un service précis :
```bash
curl -H "Accept: application/json" http://localhost:8761/eureka/apps/USER-SERVICE
curl -H "Accept: application/json" http://localhost:8761/eureka/apps/COMMUNITY-SERVICE
```
Configuration heartbeat identique sur tous les clients (`api-gateway`, `user-service`, `community-service`) :
- `eureka.instance.prefer-ip-address=true`
- `eureka.instance.lease-renewal-interval-in-seconds=10` (heartbeat toutes les 10 s)
- `eureka.instance.lease-expiration-duration-in-seconds=30` (éviction sans heartbeat après 30 s)

Endpoints Actuator exposés sur **tous** les services : `/actuator/health`, `/actuator/info`, `/actuator/metrics`.

### Découverte côté client vs côté serveur

| Approche | Principe | Exemple | Avantages | Limites |
|---|---|---|---|---|
| **Côté client** *(utilisée ici)* | Le consommateur (OpenFeign ou Gateway) interroge Eureka, met le registre en cache local et choisit lui-même l'instance via `Spring Cloud LoadBalancer`. | `OpenFeign + Eureka` (`@FeignClient(name = "user-service")`), `api-gateway` (`lb://user-service`) | Pas de saut réseau supplémentaire, stratégies fines (`RoundRobin`, `Random`, `health-check`). | Une bibliothèque cliente par langage, cache local (`ttl` 20 s). |
| **Côté serveur** | Le client appelle une adresse unique (load balancer externe) qui interroge le registre et route la requête. | Nginx, HAProxy, AWS ELB, Kubernetes `Service` | Client simple et agnostique du langage. | Un saut réseau de plus, composant central à rendre hautement disponible. |

## Build & tests

```bash
mvn -f community-feedback-platform/pom.xml clean test
```

## Lancement local (sans Docker)

1. `eureka-server` (`8761`) : `mvn -f community-feedback-platform/eureka-server/pom.xml spring-boot:run`
2. `user-service` (`8081`) : `mvn -f community-feedback-platform/user-service/pom.xml spring-boot:run`
3. `community-feedback-service` (`8085`, nécessite MySQL) : `mvn -f community-feedback-service/pom.xml spring-boot:run`
4. `api-gateway` (`8080`) : `mvn -f api-gateway/pom.xml spring-boot:run`

Variable `EUREKA_URL` surchargeable partout (défaut : `http://localhost:8761/eureka/`).

## URLs utiles

Avec Docker Compose, les ports hôte `8080`, `8085`, `3306` et `8089` sont déjà utilisés sur cette machine. Les ports publiés du gateway, du service communauté, de MySQL et de phpMyAdmin ont donc été déplacés vers `8082`, `8086`, `3307` et `8091`.

Avec Docker Engine dans Ubuntu WSL, depuis Windows remplace `localhost` par l'adresse donnée par `wsl -d Ubuntu -- hostname -I` si le transfert localhost WSL n'est pas actif (adresse vérifiée sur cette session : `192.168.241.192`). En Compose, la Gateway et OpenFeign joignent `user-service` par le DNS Docker `user-service:8081`; l'enregistrement Eureka reste actif.

- **Eureka Dashboard** : http://localhost:8761
- **API Gateway** : http://localhost:8082/gateway-info
- **Swagger UI unifié (Gateway)** : http://localhost:8082/swagger-ui.html
- **Fallback Circuit Breaker** : http://localhost:8082/fallback/community et http://localhost:8082/fallback/user
- **user-service** : http://localhost:8081/api/users — http://localhost:8081/api/enrollments/verify/usr_1?courseId=crs_1
- **community-service** : http://localhost:8086/swagger-ui.html
- **phpMyAdmin** : http://localhost:8091
- **Keycloak (Docker)** : http://localhost:8180 (`admin` / `admin`)
- **RabbitMQ Management UI (Docker)** : http://localhost:15672 (`guest` / `guest`)
