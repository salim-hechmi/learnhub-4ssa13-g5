# =====================================================================
#  Front LearnHub (Angular 18) servi par nginx
#  Image : dybala10/learnhub-frontend
#  nginx relaie /api/** vers la Gateway (GATEWAY_URL, par défaut le conteneur api-gateway:8080) :
#  le navigateur n'appelle jamais un microservice directement.
# =====================================================================

# ---------- Étape 1 : build Angular ----------
FROM node:20-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

# ---------- Étape 2 : nginx ----------
FROM nginx:1.27-alpine
LABEL org.opencontainers.image.title="learnhub-frontend" \
      org.opencontainers.image.description="LearnHub - front Angular, appelle les API via la Gateway" \
      org.opencontainers.image.vendor="ESPRIT 4SSA13 - Groupe G5"
ENV GATEWAY_URL=http://api-gateway:8080
ENV KEYCLOAK_URL=http://keycloak:8080
# Le modèle est complété au démarrage (envsubst de l'image nginx) avec GATEWAY_URL
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist/learnhub-client/browser /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s --retries=6 CMD wget -qO- http://127.0.0.1/ >/dev/null || exit 1
