# ai-learning-coach-service

Microservice **partagé par le groupe G5**, dans une autre technologie que Spring : **Python 3.12, FastAPI, MongoDB**.
Il crée des plans d'étude et conseille des cours.

- **Port :** 8087. **Nom Eureka :** `ai-learning-coach-service`
- **Base :** MongoDB `learnhub_aicoach_db`, collections `study_plans` et `recommendations` (liées par `planId`)
- **Documentation :** Swagger unifié de la Gateway, http://localhost:8080/swagger-ui.html

## Lancement

```bash
docker compose up -d --build        # toute la pile, depuis la racine

pip install -r requirements-dev.txt # tests seuls : aucune infrastructure nécessaire
python -m pytest
```

## API

| Méthode | URI | Rôle |
|---|---|---|
| `POST` | `/api/study-plans` | Générer un plan |
| `GET` | `/api/study-plans?studentId=` et `/api/study-plans/{id}` | Lire |
| `PUT` | `/api/study-plans/{id}` | Changer la disponibilité et recalculer |
| `DELETE` | `/api/study-plans/{id}` | Supprimer |
| `GET` | `/api/students/{id}/recommendations` | Cours conseillés |

## Communication avec les microservices Spring

| Type | Fonction | Services |
|---|---|---|
| Synchrone 1 | Plan d'étude : progression + programme | learning-journey, course |
| Synchrone 2 | Cours conseillés : cours suivis + catalogue | learning-journey, course |
| Asynchrone 1 | `enrollment.completed` : plan clos, suite du parcours préparée | learning-journey |
| Asynchrone 2 | `order.refunded` : plan annulé | marketplace |

Les adresses viennent d'Eureka ; si une instance ne répond pas, une autre est essayée. Le jeton Keycloak de
l'utilisateur est vérifié (signature, `iss`, expiration), puis propagé. Un message en échec part dans la file `.dlq`.

## Comment les cours sont conseillés

TF-IDF et similarité cosinus sur le titre, la description et la catégorie, plus un bonus si le niveau convient.
Le calcul est fait dans `app/recommender.py`, sans service d'IA externe. Il n'y a pas de chatbot.
