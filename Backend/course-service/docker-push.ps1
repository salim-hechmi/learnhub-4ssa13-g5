# =====================================================================
#  Construit et pousse l'image du course-service sur DockerHub.
#  Utilisation (depuis Backend\course-service) :
#     docker login
#     powershell -ExecutionPolicy Bypass -File .\docker-push.ps1 -User <votre-compte-dockerhub>
# =====================================================================
param(
    [Parameter(Mandatory = $true)][string]$User,
    [string]$Tag = '1.0'
)
$ErrorActionPreference = 'Stop'
$image = "$User/learnhub-course-service"

docker build -t "${image}:$Tag" -t "${image}:latest" $PSScriptRoot
docker push "${image}:$Tag"
docker push "${image}:latest"
Write-Host "Image publiée : https://hub.docker.com/r/$image"
