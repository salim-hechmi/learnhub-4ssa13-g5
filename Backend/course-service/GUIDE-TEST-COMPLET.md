# Guide de test complet — course-service (Nawres Soua)

Deux façons de tester :
- **en automatique**, avec un seul script : 42 vérifications en 3 minutes environ ;
- **à la main**, avec le navigateur et Postman, pour montrer chaque fonctionnalité au prof.

---

## 0. Démarrer le projet

PowerShell, à la racine du projet :

```powershell
cd C:\Users\DELL\learnhub-4ssa13-g5
docker compose up -d --wait
docker compose ps
```

Les 17 conteneurs doivent être **healthy**. Comptez 2 à 3 minutes au premier démarrage.

> Le port 8080 est celui de la Gateway. Ne démarrez pas le Tomcat de XAMPP en même temps (voir la FAQ en fin de guide).

Pour arrêter le projet en gardant les données : `docker compose stop`.

---

## 1. Test automatique (recommandé avant la validation)

```powershell
powershell -ExecutionPolicy Bypass -File .\Backend\course-service\tester-tout-course.ps1
```

Le script crée un cours de test, l'utilise pour tout vérifier, puis le supprime. Vos cours de démonstration ne sont pas modifiés. Résultat attendu : `=== Bilan : 42 / 42 tests OK ===`.

| Partie | Ce qui est vérifié |
|---|---|
| 1. Docker | 17 conteneurs healthy, dont course-db, course-1, course-2, Keycloak, RabbitMQ et la Gateway |
| 2. Eureka et Actuator | 2 instances COURSE-SERVICE sur **chacun** des 2 serveurs Eureka ; `/actuator/health` UP sur les 2 instances |
| 3. Keycloak | jetons pour etudiant1, formateur et admin |
| 4. Gateway | 401 sans jeton, 200 avec jeton, Swagger du service, load balancing Random (les 2 instances répondent) |
| 5. CRUD | créer un cours, un chapitre et une leçon ; lire le curriculum ; modifier |
| 6. Sécurité | 403 pour un rôle insuffisant, 200 pour le bon rôle |
| 7. A3 | publication du cours, puis audit qualité calculé en asynchrone |
| 8. S1, S2, T1, T2 | les 4 fonctions synchrones |
| 9. A1, A2 | achat et paiement de test, statistiques mises à jour ; remboursement pris en compte |
| 10. Nettoyage | suppression du cours (admin), puis 404 |
| 11. Circuit breaker | les 2 instances sont arrêtées, la Gateway répond 503 via `/fallback/course`, puis le service redémarre |

Option : `-SansCircuitBreaker` saute la partie 11, plus rapide car elle n'arrête aucun conteneur.

> Lancez le script dans **une seule fenêtre à la fois** : la partie 11 arrête volontairement course-1 et course-2 pendant environ 1 minute. Si une autre exécution tourne déjà, le script le signale et s'arrête.

Autres tests :
- `mvn test` dans `Backend/course-service` : 20 tests unitaires ;
- `.\Backend\course-service\test-securite-keycloak.ps1` : les 11 tests de droits.

---

## 2. Test à la main

### 2.1 Comptes de test (Keycloak)

| Utilisateur | Mot de passe | Rôle |
|---|---|---|
| `etudiant1` | `etudiant1` | STUDENT (identifiant étudiant : `1`) |
| `formateur` | `formateur` | INSTRUCTOR |
| `admin` | `admin` | ADMIN |

### 2.2 Dans le navigateur

| Quoi | Adresse | À montrer |
|---|---|---|
| Eureka 1 et 2 | http://localhost:8761 et http://localhost:8762 | COURSE-SERVICE avec 2 instances, sur les deux serveurs |
| Swagger unifié | http://localhost:8080/swagger-ui.html | menu en haut à droite → **course-service** |
| Front (via la Gateway) | http://localhost:4200 | se connecter en `formateur`, page **Catalogue** |
| Keycloak | http://localhost:8180 (admin / admin) | realm `learnhub` : rôles, utilisateurs, clients |
| RabbitMQ | http://localhost:15673 (guest / guest) | onglet *Queues* : files `course.*` |

### 2.3 Obtenir un jeton

**PowerShell :**
```powershell
function Get-Token($u) { (Invoke-RestMethod -Method Post http://localhost:8180/realms/learnhub/protocol/openid-connect/token -Body @{grant_type="password";client_id="learnhub-front";username=$u;password=$u}).access_token }
$etu = Get-Token etudiant1; $for = Get-Token formateur; $adm = Get-Token admin
```

**Postman :**
1. Créer une requête `POST http://localhost:8180/realms/learnhub/protocol/openid-connect/token`.
2. Onglet *Body*, mode `x-www-form-urlencoded`, avec les clés :
   - `grant_type` = `password`
   - `client_id` = `learnhub-front`
   - `username` = `etudiant1`
   - `password` = `etudiant1`
3. Copier `access_token` de la réponse.
4. Dans chaque requête suivante : onglet *Authorization*, type **Bearer Token**, puis coller le jeton.

Le jeton est valable 1 heure : ensuite, il suffit d'en redemander un.

### 2.4 Requêtes à tester (toujours sur le port 8080 de la Gateway)

| # | Requête | Jeton | Résultat attendu |
|---|---|---|---|
| Gateway | `GET /api/courses` | aucun | **401** |
| Gateway | `GET /api/courses` | etudiant1 | 200, liste des cours ; l'en-tête `X-Served-By` alterne au hasard entre course-1 et course-2 |
| CRUD | `GET /api/courses/1/curriculum` | etudiant1 | le cours avec ses chapitres et leçons |
| CRUD | `POST /api/courses` avec le corps ci-dessous | formateur | 201 |
| CRUD | `PUT /api/courses/{id}`, `DELETE /api/courses/{id}` | formateur / admin | 200 / 204 (403 pour un DELETE en formateur) |
| S1 | `GET /api/courses/3/access?studentId=1` | etudiant1 | `PURCHASED` : accès complet |
| S1 | `GET /api/courses/1/access?studentId=1` | etudiant1 | `NOT_PURCHASED` : seules les leçons en aperçu gratuit |
| S2 | `GET /api/courses/instructor/instr-nawres/revenue-report` | formateur | rapport de revenus (403 en etudiant1) |
| T1 | `GET /api/courses/1/health-report` | etudiant1 | score de santé, verdict, recommandations |
| T2 | `GET /api/courses/recommendations/1?limit=3` | etudiant1 | cours recommandés |
| A1 | `GET /api/courses/3/stats` | etudiant1 | ventes, CA, badge BESTSELLER |
| A2 | `GET /api/courses/analytics/flagged` | admin | cours signalés (403 en formateur) |
| A3 | `GET /api/courses/6/quality-report` | formateur | score, note A à D, problèmes |

Corps JSON pour créer un cours :
```json
{ "title": "Mon cours de test", "description": "Description du cours de test", "price": 30.00,
  "level": "BEGINNER", "instructorId": "instr-nawres", "categoryId": 1 }
```

### 2.5 Montrer l'asynchrone en direct (A1 et A3)

**A3 :**
1. En formateur, créer un cours, un chapitre et une leçon, puis le publier avec `PUT /api/courses/{id}/publish`.
2. Quelques secondes plus tard, `GET /api/courses/{id}/quality-report` donne le rapport.
3. Pour voir le traitement dans les logs : `docker logs learnhub-course-1 --tail 30` (ou `learnhub-course-2`). La ligne « traité pour le compte de 'formateur' » montre que le jeton a été propagé.

**A1 :**
1. En etudiant1, `POST /api/orders` avec `{ "courseIds": [<id>] }`.
2. Puis `POST /api/payments/checkout` avec `{ "orderId": <id de la commande>, "method": "STRIPE", "cardNumber": "4242424242424242" }` (carte de test).
3. `GET /api/courses/{id}/stats` affiche alors 1 vente.

### 2.6 Circuit breaker

```powershell
docker stop learnhub-course-1 learnhub-course-2
```
`GET http://localhost:8080/api/courses/1` répond **503** avec le message du fallback `/fallback/course`. Ensuite :

```powershell
docker start learnhub-course-1 learnhub-course-2
```
Attendre environ 1 minute que les deux instances redeviennent healthy.

### 2.7 Actuator

Le port du course-service n'est pas publié : on interroge Actuator depuis le conteneur.
```powershell
docker exec learnhub-course-1 wget -qO- http://localhost:8082/actuator/health
docker exec learnhub-course-1 wget -qO- http://localhost:8082/actuator/metrics/http.server.requests
```

---

## 3. FAQ

- **« Port 8080 in use by wslrelay.exe » dans XAMPP** : c'est la Gateway LearnHub, qui tourne dans Docker. Ne lancez pas Tomcat, ou mettez-le sur le port 8081.
- **401 alors que j'envoie un jeton** : le jeton a expiré (validité : 1 heure). Redemandez-en un.
- **503 sur /api/courses** : le course-service redémarre. Attendez qu'il soit healthy (`docker compose ps`).
- **Tout réinitialiser** (efface les données) : `docker compose down -v`, puis `docker compose up -d --wait`.
