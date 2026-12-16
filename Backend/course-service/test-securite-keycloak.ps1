# =====================================================================
#  Test des droits Keycloak sur course-service, via la Gateway (port 8080).
#  Prérequis : docker compose up -d (realm learnhub du groupe, Keycloak sur http://localhost:8180).
#  Utilisation : powershell -ExecutionPolicy Bypass -File .\test-securite-keycloak.ps1
# =====================================================================
$ErrorActionPreference = 'Stop'
$kc = 'http://localhost:8180/realms/learnhub/protocol/openid-connect/token'
$gw = 'http://localhost:8080'

function Get-Token($user, $pass) {
    (Invoke-RestMethod -Method Post $kc -Body @{
        grant_type = 'password'; client_id = 'learnhub-front'; username = $user; password = $pass }).access_token
}

function Test-Call($label, $method, $url, $token, $expected) {
    $headers = @{}
    if ($token) { $headers.Authorization = "Bearer $token" }
    try {
        $code = (Invoke-WebRequest -Method $method -Uri "$gw$url" -Headers $headers -UseBasicParsing).StatusCode
    } catch {
        $code = [int]$_.Exception.Response.StatusCode
    }
    [pscustomobject]@{
        Test = $label; Methode = $method; URL = $url
        Attendu = $expected; Obtenu = $code; OK = if ($code -eq $expected) { 'OK' } else { 'ECHEC' }
    }
}

Write-Host "Obtention des jetons (realm learnhub)..." -ForegroundColor Cyan
$student = Get-Token 'etudiant1' 'etudiant1'
$instr = Get-Token 'formateur' 'formateur'
$admin = Get-Token 'admin' 'admin'

$payload = ($student.Split('.')[1].Replace('-', '+').Replace('_', '/'))
$payload += '=' * ((4 - $payload.Length % 4) % 4)
$claims = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($payload)) | ConvertFrom-Json
Write-Host "iss   = $($claims.iss)"
Write-Host "user  = $($claims.preferred_username)   roles = $($claims.realm_access.roles -join ', ')"

# Cours à supprimer : on en crée un (INSTRUCTOR) pour ne pas toucher au jeu de données
$body = @{ title = 'Cours temporaire test securite'; description = 'Supprime par le test'; price = 0;
    level = 'BEGINNER'; instructorId = 'instr-nawres'; categoryId = 1 } | ConvertTo-Json
$tmpId = $null
try {
    $tmpId = (Invoke-RestMethod -Method Post "$gw/api/courses" -Headers @{ Authorization = "Bearer $instr" } `
        -ContentType 'application/json' -Body $body).id
} catch { Write-Warning "Création du cours temporaire impossible : $($_.Exception.Message)" }

$results = @(
    Test-Call 'Sans jeton (Gateway)' GET '/api/courses' $null 401
    Test-Call 'STUDENT - catalogue' GET '/api/courses' $student 200
    Test-Call 'Sans jeton' GET '/api/courses/1/health-report' $null 401
    Test-Call 'STUDENT - sync 2 MS' GET '/api/courses/1/health-report' $student 200
    Test-Call 'STUDENT - recommandations' GET '/api/courses/recommendations/s1' $student 200
    Test-Call 'STUDENT - revenus instructeur' GET '/api/courses/instructor/instr-nawres/revenue-report' $student 403
    Test-Call 'INSTRUCTOR - revenus' GET '/api/courses/instructor/instr-nawres/revenue-report' $instr 200
    Test-Call 'INSTRUCTOR - analytics' GET '/api/courses/analytics/flagged' $instr 403
    Test-Call 'ADMIN - analytics' GET '/api/courses/analytics/flagged' $admin 200
)
if ($tmpId) {
    $results += Test-Call 'INSTRUCTOR - DELETE' DELETE "/api/courses/$tmpId" $instr 403
    $results += Test-Call 'ADMIN - DELETE' DELETE "/api/courses/$tmpId" $admin 204
}
$results | Format-Table -AutoSize
