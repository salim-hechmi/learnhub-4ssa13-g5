"""Configuration lue dans les variables d'environnement (valeurs par défaut : lancement local)."""
import os

APP_NAME = "ai-learning-coach-service"
PORT = int(os.getenv("SERVER_PORT", "8087"))
EUREKA_URL = os.getenv("EUREKA_URL", "http://localhost:8761/eureka/,http://127.0.0.1:8762/eureka/")
INSTANCE_HOST = os.getenv("INSTANCE_HOST", "")

MONGO_URL = os.getenv("MONGO_URL", "mongodb://localhost:27017")
MONGO_DB = os.getenv("MONGO_DB", "learnhub_aicoach_db")

RABBITMQ_HOST = os.getenv("RABBITMQ_HOST", "localhost")
RABBITMQ_PORT = int(os.getenv("RABBITMQ_PORT", "5672"))
RABBITMQ_USER = os.getenv("RABBITMQ_USER", "guest")
RABBITMQ_PASSWORD = os.getenv("RABBITMQ_PASSWORD", "guest")

KEYCLOAK_ISSUER = os.getenv("KEYCLOAK_ISSUER", "http://localhost:8180/realms/learnhub")
KEYCLOAK_JWKS = os.getenv("KEYCLOAK_JWKS", KEYCLOAK_ISSUER + "/protocol/openid-connect/certs")
