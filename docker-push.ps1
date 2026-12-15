# =====================================================================
#  Construit les images LearnHub et les pousse sur Docker Hub (compte dybala10)
#
#  Prérequis : Docker Desktop démarré, puis UNE fois :   docker login -u dybala10
#  Usage     : .\docker-push.ps1                 (version 1.0.0 + latest)
#              .\docker-push.ps1 -Version 1.1.0
# =====================================================================
param(
    [string]$Account = 'dybala10',
    [string]$Version = '1.0.0'
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$images = 'eureka-server', 'api-gateway', 'course-service', 'learning-journey-service', 'marketplace-service', 'frontend'

Write-Host "Construction des images (docker compose build)..."
docker compose build
if ($LASTEXITCODE -ne 0) { throw "Échec du build" }

foreach ($name in $images) {
    $image = "$Account/learnhub-$name"
    if ($Version -ne '1.0.0') { docker tag "${image}:1.0.0" "${image}:$Version" }
    docker tag "${image}:1.0.0" "${image}:latest"
    foreach ($tag in @($Version, 'latest')) {
        Write-Host "-> push ${image}:$tag"
        docker push "${image}:$tag"
        if ($LASTEXITCODE -ne 0) { throw "Échec du push de ${image}:$tag (as-tu fait 'docker login -u $Account' ?)" }
    }
}

Write-Host ""
Write-Host "Images publiées : https://hub.docker.com/u/$Account"
