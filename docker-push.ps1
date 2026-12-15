# =====================================================================
#  Construit les images LearnHub et les pousse sur Docker Hub (compte dybala10)
#
#  Prérequis : Docker Desktop démarré, puis UNE fois :   docker login -u dybala10
#  Usage     : .\docker-push.ps1
#
#  Les images et leurs versions sont lues dans docker-compose.yml (ex. learnhub-api-gateway:1.1.0) :
#  chaque image est poussée avec sa version et avec le tag latest.
#    1.0.0 : conteneurisation (Homework s8)
#    1.1.0 : sécurité Keycloak (api-gateway, marketplace-service, frontend)
#    1.2.0 : Config Server (api-gateway, marketplace-service) ; config-server en 1.0.0
# =====================================================================
param(
    [string]$Account = 'dybala10'
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

Write-Host "Construction des images (docker compose build)..."
docker compose build
if ($LASTEXITCODE -ne 0) { throw "Échec du build" }

$images = docker compose config --images | Where-Object { $_ -like "$Account/learnhub-*" } | Sort-Object -Unique

foreach ($image in $images) {
    $repo = $image.Split(':')[0]
    docker tag $image "${repo}:latest"
    foreach ($ref in @($image, "${repo}:latest")) {
        Write-Host "-> push $ref"
        docker push $ref
        if ($LASTEXITCODE -ne 0) { throw "Échec du push de $ref (as-tu fait 'docker login -u $Account' ?)" }
    }
}

Write-Host ""
Write-Host "Images publiées : https://hub.docker.com/u/$Account"
