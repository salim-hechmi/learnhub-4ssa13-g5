# =====================================================================
#  Données de démo du course-service, ALIGNÉES sur le seed du marketplace
#  (mêmes ids 1..6, mêmes titres et prix que marketplace DemoDataSeeder).
#
#  A lancer UNE SEULE FOIS, idéalement sur une base learnhub_course_db VIDE (pour obtenir les ids 1..6) :
#     powershell -ExecutionPolicy Bypass -File .\seed-demo-data.ps1
#     powershell -ExecutionPolicy Bypass -File .\seed-demo-data.ps1 -Base http://localhost:8080   # via la Gateway
#
#  Contenu : 3 catégories, 6 cours publiés (instructeur "instr-nawres"), chapitres + leçons.
#   - cours 1 (Web)    : contenu COMPLET   -> bon score qualité
#   - cours 2 (Python) : contenu correct
#   - cours 6 (Anglais): contenu VOLONTAIREMENT pauvre (1 chapitre vide) -> avertissement qualité
# =====================================================================
#  Sécurité Keycloak : le script obtient un jeton ADMIN (realm learnhub) et l'envoie à chaque requête.
#  Service lancé avec --learnhub.security.enabled=false : ajouter -NoAuth.
param([string]$Base = 'http://localhost:8082',
      [string]$TokenUrl = 'http://keycloak:8180/realms/learnhub/protocol/openid-connect/token',
      [switch]$NoAuth)

$ErrorActionPreference = 'Stop'
$instructor = 'instr-nawres'

$authHeaders = @{}
if (-not $NoAuth) {
    $token = (Invoke-RestMethod -Method Post $TokenUrl -Body @{
        grant_type = 'password'; client_id = 'learnhub-client'; username = 'admin'; password = 'admin' }).access_token
    $authHeaders = @{ Authorization = "Bearer $token" }
}

function Post($path, $obj) {
    $json = $obj | ConvertTo-Json -Depth 5
    Invoke-RestMethod -Method Post -Uri "$Base$path" -Headers $authHeaders -ContentType 'application/json; charset=utf-8' `
        -Body ([System.Text.Encoding]::UTF8.GetBytes($json))
}

$stamp = Get-Date -Format 'HHmmss'
$web = Post '/api/categories' @{ name = "Développement Web $stamp"; description = 'HTML, CSS, JavaScript, React' }
$data = Post '/api/categories' @{ name = "Données & Bureautique $stamp"; description = 'Python, SQL, Excel' }
$lang = Post '/api/categories' @{ name = "Langues $stamp"; description = 'Langues professionnelles' }

$defs = @(
    @{ t = 'Développement web : HTML, CSS et JavaScript'; p = 59.00; l = 'BEGINNER'; c = $web.id },
    @{ t = 'Python pour débutants'; p = 45.00; l = 'BEGINNER'; c = $data.id },
    @{ t = 'Bases de données et SQL'; p = 39.00; l = 'INTERMEDIATE'; c = $data.id },
    @{ t = 'React : créer des interfaces modernes'; p = 69.00; l = 'INTERMEDIATE'; c = $web.id },
    @{ t = 'Excel pour la gestion de données'; p = 35.00; l = 'BEGINNER'; c = $data.id },
    @{ t = 'Anglais professionnel (niveau B2)'; p = 55.00; l = 'ADVANCED'; c = $lang.id }
)
$courses = @()
foreach ($d in $defs) {
    $courses += Post '/api/courses' @{
        title = $d.t; price = $d.p; level = $d.l; categoryId = $d.c; instructorId = $instructor
        description = "Formation « $($d.t) » : apprenez pas à pas avec des exercices pratiques, des projets guidés et un suivi personnalisé."
    }
}
$courses | ForEach-Object { Write-Host ("  cours {0} : {1}" -f $_.id, $_.title) }

function AddContent($course, $chapters) {
    $pos = 1
    foreach ($ch in $chapters) {
        $chapter = Post '/api/chapters' @{ title = $ch.title; position = $pos++; courseId = $course.id }
        $lp = 1
        foreach ($les in $ch.lessons) {
            Post '/api/lessons' @{
                title = $les.title; type = 'VIDEO'; durationMin = $les.min; position = $lp++
                contentUrl = "https://videos.learnhub.tn/c$($course.id)/$lp.mp4"; isFreePreview = [bool]$les.free; chapterId = $chapter.id
            } | Out-Null
        }
    }
}

# Cours 1 : complet
AddContent $courses[0] @(
    @{ title = 'Introduction au web'; lessons = @(@{ title = 'Comment fonctionne Internet'; min = 12; free = $true }, @{ title = 'Votre premier fichier HTML'; min = 15; free = $false }) },
    @{ title = 'Mise en forme avec CSS'; lessons = @(@{ title = 'Sélecteurs et couleurs'; min = 18; free = $false }, @{ title = 'Flexbox'; min = 20; free = $false }) },
    @{ title = 'JavaScript'; lessons = @(@{ title = 'Variables et fonctions'; min = 25; free = $false }, @{ title = 'Manipuler le DOM'; min = 22; free = $false }) }
)
# Cours 2 : correct
AddContent $courses[1] @(
    @{ title = 'Les bases de Python'; lessons = @(@{ title = 'Installation'; min = 10; free = $true }, @{ title = 'Variables'; min = 15; free = $false }, @{ title = 'Boucles'; min = 20; free = $false }) },
    @{ title = 'Fonctions et modules'; lessons = @(@{ title = 'Fonctions'; min = 20; free = $false }, @{ title = 'Modules'; min = 15; free = $false }) }
)
# Cours 3, 4, 5 : un peu de contenu
foreach ($i in 2, 3, 4) {
    AddContent $courses[$i] @(
        @{ title = 'Partie 1'; lessons = @(@{ title = 'Leçon d''aperçu'; min = 10; free = $true }, @{ title = 'Leçon 2'; min = 20; free = $false }) },
        @{ title = 'Partie 2'; lessons = @(@{ title = 'Leçon 3'; min = 25; free = $false }, @{ title = 'Leçon 4'; min = 20; free = $false }) }
    )
}
# Cours 6 : pauvre (un seul chapitre, vide)
Post '/api/chapters' @{ title = 'Vocabulaire'; position = 1; courseId = $courses[5].id } | Out-Null

# Publication (déclenche l'événement RabbitMQ course.published -> audit qualité asynchrone)
foreach ($c in $courses) {
    Invoke-RestMethod -Method Put -Uri "$Base/api/courses/$($c.id)/publish" -Headers $authHeaders | Out-Null
}
$ids = ($courses | ForEach-Object { $_.id }) -join ','
Write-Host "Seed terminé : 6 cours publiés (ids $ids)."
if ($ids -ne '1,2,3,4,5,6') {
    Write-Warning ("Les ids ne sont pas 1..6 : le seed du marketplace (commandes sur les cours 1..6) ne correspondra pas. " +
        "Pour repartir d'une base vide : DROP DATABASE learnhub_course_db; puis relancer course-service et ce script.")
}
