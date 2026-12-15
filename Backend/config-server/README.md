# config-server — configuration centralisée de LearnHub

Serveur **Spring Cloud Config** (port **8888**) en mode *native* : il sert des fichiers YAML rangés dans un dossier, sans dépôt Git séparé. Il s'enregistre dans Eureka sous le nom `CONFIG-SERVER`.

## Fichiers servis : `src/main/resources/config-repo/`

| Fichier | Servi à | Contenu |
|---|---|---|
| `application.yml` | tous les clients | Réglages communs (signal de vie Eureka, `info.config.*`) |
| `marketplace-service.yml` | marketplace-service | Paramètres métier : devise, remboursement, part formateur, délai d'expiration, expéditeur des factures |
| `api-gateway.yml` | api-gateway | Délais d'appel vers les microservices, niveau de logs |

Vérifier ce que reçoit un service : `GET http://localhost:8888/<nom-du-service>/default`, par exemple [http://localhost:8888/marketplace-service/default](http://localhost:8888/marketplace-service/default).

## Lancer

```bash
mvn -DskipTests package
java -jar target/config-server-1.0.0.jar
```

- Par défaut, les fichiers sont lus dans le JAR (`classpath:/config-repo/`).
- `CONFIG_REPO_LOCATION=file:/chemin/vers/config-repo/` les lit dans un dossier : c'est ce que fait docker compose (dossier du projet monté dans le conteneur), pour changer une valeur sans reconstruire l'image.
- Avec `Backend/start-all.ps1`, il démarre juste après les deux serveurs Eureka.

## Rendre un service client du Config Server

1. Dépendance `spring-cloud-starter-config`.
2. Dans son `application.yml` :
   ```yaml
   spring:
     application:
       name: marketplace-service          # nom du fichier lu : config-repo/marketplace-service.yml
     config:
       import: "optional:configserver:${CONFIG_SERVER_URL:http://localhost:8888}"
   ```
   `optional:` : le service démarre aussi si le Config Server est éteint (valeurs par défaut du code).
3. Pour relire une valeur sans redémarrer : `@RefreshScope` sur le bean qui l'utilise, endpoint Actuator `refresh` exposé, puis `POST /actuator/refresh` (dans marketplace-service : jeton Keycloak ADMIN exigé).
