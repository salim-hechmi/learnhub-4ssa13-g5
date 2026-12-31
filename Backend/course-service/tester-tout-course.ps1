# =====================================================================
#  Test complet du course-service (Nawres Soua) sur la stack Docker
#  Usage (à la racine du projet, stack lancée avec docker compose up -d --wait) :
#     powershell -ExecutionPolicy Bypass -File .\Backend\course-service\tester-tout-course.ps1
#  Option : -SansCircuitBreaker  (évite d'arrêter les 2 instances du course-service)
#
#  Le script crée son propre cours de test, l'utilise pour le CRUD, l'audit qualité (A3),
#  l'achat (A1) et le remboursement (A2), puis le supprime : les cours de démo ne changent pas.
# =====================================================================
param([switch]$SansCircuitBreaker)

$ErrorActionPreference = 'Stop'
$env:Path += ";C:\Program Files\Docker\Docker\resources\bin"

# Une seule exécution à la fois : la partie circuit breaker arrête les conteneurs du course-service,
# une 2e exécution lancée en parallèle échouerait.
$script:lock = New-Object System.Threading.Mutex($false, 'Global\LearnHubTesterToutCourse')
if (-not $script:lock.WaitOne(0)) {
    Write-Host 'Une autre exécution de tester-tout-course.ps1 est déjà en cours (autre fenêtre ?). Attendez qu''elle se termine.' -ForegroundColor Yellow
    exit 1
}

# Commande docker tolérante aux erreurs (conteneur arrêté, etc.) : renvoie la sortie sous forme de texte
function Docker-Run {
    $old = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try { (& docker @args 2>&1 | ForEach-Object { "$_" }) -join "`n" } finally { $ErrorActionPreference = $old }
}
$GW = 'http://localhost:8080'
$KC = 'http://localhost:8180/realms/learnhub/protocol/openid-connect/token'
$results = New-Object System.Collections.Generic.List[object]

function Section($t) { Write-Host ""; Write-Host "=== $t ===" -ForegroundColor Cyan }
function Check($name, $ok, $detail = '') {
    $results.Add([pscustomobject]@{ Test = $name; OK = [bool]$ok; Detail = $detail })
    if ($ok) { Write-Host ("  [OK] " + $name + "  " + $detail) -ForegroundColor Green }
    else     { Write-Host ("  [KO] " + $name + "  " + $detail) -ForegroundColor Red }
}
function Token($u) {
    (Invoke-RestMethod -Method Post $KC -Body @{ grant_type = 'password'; client_id = 'learnhub-front'; username = $u; password = $u }).access_token
}
# Appel HTTP : renvoie @{ Status; Body (objet ou texte); Headers }
function Api($method, $path, $token, $body = $null) {
    $h = @{}; if ($token) { $h.Authorization = "Bearer $token" }
    try {
        $p = @{ Method = $method; Uri = "$GW$path"; Headers = $h; UseBasicParsing = $true }
        if ($body) { $p.ContentType = 'application/json; charset=utf-8'; $p.Body = [Text.Encoding]::UTF8.GetBytes(($body | ConvertTo-Json -Depth 5)) }
        $r = Invoke-WebRequest @p
        $txt = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
        $obj = $null; try { $obj = $txt | ConvertFrom-Json } catch { $obj = $txt }
        return @{ Status = [int]$r.StatusCode; Body = $obj; Raw = $txt; Headers = $r.Headers }
    } catch {
        $code = 0; if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
        return @{ Status = $code; Body = $null; Raw = "$($_.ErrorDetails.Message)"; Headers = @{} }
    }
}
# Attend qu'une condition asynchrone devienne vraie (RabbitMQ)
function WaitFor([scriptblock]$cond, $seconds = 20) {
    for ($i = 0; $i -lt $seconds; $i++) { $v = & $cond; if ($v) { return $v }; Start-Sleep 1 }
    return $null
}

# ---------------------------------------------------------------------
Section '1. Infrastructure Docker'
$names = docker ps --format '{{.Names}}|{{.Status}}'
$healthy = @($names | Where-Object { $_ -match '\(healthy\)' }).Count
Check 'Conteneurs healthy' ($healthy -ge 17) "$healthy / 17"
foreach ($c in 'learnhub-course-db', 'learnhub-course-1', 'learnhub-course-2', 'learnhub-keycloak', 'learnhub-rabbitmq', 'learnhub-gateway') {
    Check "Conteneur $c" (($names -match "^$c\|.*healthy").Count -gt 0)
}

Section '2. Eureka (2 serveurs) et Actuator'
foreach ($port in 8761, 8762) {
    try {
        $apps = Invoke-RestMethod "http://localhost:$port/eureka/apps/COURSE-SERVICE" -Headers @{ Accept = 'application/json' }
        $n = @($apps.application.instance).Count
        Check "Eureka $port : instances COURSE-SERVICE" ($n -ge 2) "$n instances"
    } catch { Check "Eureka $port : instances COURSE-SERVICE" $false $_.Exception.Message }
}
foreach ($c in 'learnhub-course-1', 'learnhub-course-2') {
    $h = Docker-Run exec $c wget -qO- http://localhost:8082/actuator/health
    Check "Actuator health $c" ($h -match '"status":"UP"') $(if ($h -match 'is not running') { 'conteneur arrêté' } else { '' })
}

Section '3. Keycloak (jetons)'
try { $student = Token 'etudiant1'; $instr = Token 'formateur'; $admin = Token 'admin'
      Check 'Jetons etudiant1 / formateur / admin' ($student -and $instr -and $admin) }
catch { Check 'Jetons Keycloak' $false $_.Exception.Message; Write-Host 'Keycloak injoignable : arrêt.' -ForegroundColor Red; exit 1 }

Section '4. Gateway (point d''accès unique), Swagger, load balancing Random'
$r = Api GET '/api/courses' $null;      Check 'Sans jeton -> 401 (Gateway)' ($r.Status -eq 401) "HTTP $($r.Status)"
$r = Api GET '/api/courses' $student;   Check 'GET /api/courses via 8080' ($r.Status -eq 200) "HTTP $($r.Status), $($r.Body.totalElements) cours"
$r = Api GET '/api/categories' $student; Check 'GET /api/categories via 8080' ($r.Status -eq 200) "HTTP $($r.Status)"
$r = Api GET '/docs/course/v3/api-docs' $null; Check 'Swagger du course-service via la Gateway' ($r.Status -eq 200) "HTTP $($r.Status)"
$served = 1..20 | ForEach-Object { (Api GET '/api/courses/2' $student).Headers['X-Served-By'] }
$groups = $served | Group-Object | ForEach-Object { "$($_.Name.Split(':')[-1])=$($_.Count)" }
Check 'Random : les 2 instances répondent' (@($served | Select-Object -Unique).Count -ge 2) ($groups -join ', ')

Section '5. CRUD (Course -> Chapter -> Lesson) via la Gateway'
$course = Api POST '/api/courses' $instr @{ title = 'Cours de test automatique'; description = 'Cours créé par tester-tout-course.ps1 pour vérifier toutes les fonctionnalités'; price = 25.00; level = 'BEGINNER'; instructorId = 'instr-nawres'; categoryId = 1 }
Check 'Create cours (formateur)' ($course.Status -eq 201) "HTTP $($course.Status), id=$($course.Body.id)"
if ($course.Status -ne 201) { Write-Host 'Impossible de créer le cours de test : arrêt.' -ForegroundColor Red; exit 1 }
$id = $course.Body.id
$ch = Api POST '/api/chapters' $instr @{ title = 'Chapitre de test'; position = 1; courseId = $id }
Check 'Create chapitre' ($ch.Status -eq 201) "HTTP $($ch.Status)"
$ls = Api POST '/api/lessons' $instr @{ title = 'Leçon de test'; type = 'VIDEO'; contentUrl = 'https://cdn.learnhub.tn/test.mp4'; durationMin = 15; position = 1; isFreePreview = $true; chapterId = $ch.Body.id }
Check 'Create leçon' ($ls.Status -eq 201) "HTTP $($ls.Status)"
$cur = Api GET "/api/courses/$id/curriculum" $student
Check 'Read curriculum (associations)' ($cur.Status -eq 200 -and $cur.Body.totalLessons -eq 1) "HTTP $($cur.Status), $($cur.Body.totalLessons) leçon"
$up = Api PUT "/api/courses/$id" $instr @{ title = 'Cours de test automatique (modifié)'; description = 'Cours créé par tester-tout-course.ps1 pour vérifier toutes les fonctionnalités'; price = 20.00; level = 'BEGINNER'; instructorId = 'instr-nawres'; categoryId = 1 }
Check 'Update cours' ($up.Status -eq 200 -and $up.Body.price -eq 20) "HTTP $($up.Status), prix=$($up.Body.price)"

Section '6. Sécurité Keycloak (rôles)'
$r = Api GET '/api/courses/instructor/instr-nawres/revenue-report' $student; Check 'STUDENT -> rapport de revenus refusé (403)' ($r.Status -eq 403) "HTTP $($r.Status)"
$r = Api GET '/api/courses/analytics/flagged' $instr;   Check 'INSTRUCTOR -> analytics refusé (403)' ($r.Status -eq 403) "HTTP $($r.Status)"
$r = Api GET '/api/courses/analytics/flagged' $admin;   Check 'ADMIN -> analytics autorisé (200)' ($r.Status -eq 200) "HTTP $($r.Status)"
$r = Api DELETE "/api/courses/$id" $instr;              Check 'INSTRUCTOR -> DELETE refusé (403)' ($r.Status -eq 403) "HTTP $($r.Status)"

Section '7. Asynchrone A3 : audit qualité à la publication (course.published)'
$pub = Api PUT "/api/courses/$id/publish" $instr
Check 'Publication du cours' ($pub.Status -eq 200) "HTTP $($pub.Status)"
$q = WaitFor { $x = Api GET "/api/courses/$id/quality-report" $instr; if ($x.Status -eq 200) { $x } }
Check 'A3 rapport d''audit qualité calculé' ($null -ne $q) $(if ($q) { "score=$($q.Body.score), note=$($q.Body.grade)" } else { 'pas de rapport après 20 s' })

Section '8. Synchrone S1, S2 (1 MS) et T1, T2 (2 MS)'
$r = Api GET '/api/courses/1/access?studentId=1' $student
Check 'S1 accès au contenu (marketplace)' ($r.Status -eq 200) "HTTP $($r.Status), $($r.Body.reason)"
$r = Api GET '/api/courses/instructor/instr-nawres/revenue-report' $instr
Check 'S2 rapport de revenus (marketplace)' ($r.Status -eq 200) "HTTP $($r.Status)"
$r = Api GET '/api/courses/1/health-report' $student
Check 'T1 santé du cours (marketplace + community)' ($r.Status -eq 200) "HTTP $($r.Status), $($r.Body.verdict)"
$r = Api GET '/api/courses/recommendations/1?limit=3' $student
Check 'T2 recommandations (marketplace + learning-journey)' ($r.Status -eq 200 -and $r.Raw -match '"learningJourneyDataAvailable":true') "HTTP $($r.Status)"

Section '9. Asynchrone A1 (payment.completed) et A2 (order.refunded)'
$order = Api POST '/api/orders' $student @{ courseIds = @($id) }
Check 'Commande du cours de test (marketplace)' ($order.Status -in 200, 201) "HTTP $($order.Status), commande $($order.Body.id)"
$pay = Api POST '/api/payments/checkout' $student @{ orderId = $order.Body.id; method = 'STRIPE'; cardNumber = '4242424242424242' }
Check 'Paiement de test (carte de test 4242…)' ($pay.Status -in 200, 201) "HTTP $($pay.Status)"
$s = WaitFor { $x = Api GET "/api/courses/$id/stats" $student; if ($x.Status -eq 200 -and $x.Body.salesCount -ge 1) { $x } }
Check 'A1 statistiques mises à jour (1 vente)' ($null -ne $s) $(if ($s) { "ventes=$($s.Body.salesCount), CA=$($s.Body.revenue)" } else { 'pas de mise à jour après 20 s' })
$r = Api GET "/api/courses/$id/access?studentId=1" $student
Check 'S1 après achat : accès PURCHASED' ($r.Body.reason -eq 'PURCHASED') "$($r.Body.reason)"
$ref = Api POST "/api/orders/$($order.Body.id)/refund" $admin
Check 'Remboursement (admin)' ($ref.Status -eq 200) "HTTP $($ref.Status)"
$s = WaitFor { $x = Api GET "/api/courses/$id/stats" $admin; if ($x.Status -eq 200 -and $x.Body.refundCount -ge 1) { $x } }
Check 'A2 remboursement pris en compte' ($null -ne $s) $(if ($s) { "remboursements=$($s.Body.refundCount), taux=$([math]::Round($s.Body.refundRate*100))%" } else { 'pas de mise à jour après 20 s' })

Section '10. Nettoyage : suppression du cours de test (ADMIN)'
$del = Api DELETE "/api/courses/$id" $admin;   Check 'DELETE cours de test (204)' ($del.Status -eq 204) "HTTP $($del.Status)"
$r = Api GET "/api/courses/$id" $student;      Check 'Cours supprimé -> 404' ($r.Status -eq 404) "HTTP $($r.Status)"

if (-not $SansCircuitBreaker) {
    Section '11. Circuit breaker (2 instances du course-service arrêtées)'
    $null = Docker-Run stop learnhub-course-1 learnhub-course-2
    Start-Sleep 3
    $r = Api GET '/api/courses/1' $student
    Check 'Fallback /fallback/course (503)' ($r.Status -eq 503 -and $r.Raw -match 'course-service') "HTTP $($r.Status)"
    $null = Docker-Run start learnhub-course-1 learnhub-course-2
    Write-Host '  Redémarrage des 2 instances (jusqu''à 2 minutes)...'
    $ok = WaitFor { (docker ps --filter name=learnhub-course- --format '{{.Status}}' | Where-Object { $_ -match '\(healthy\)' }).Count -ge 2 } 120
    Start-Sleep 20   # le temps que la Gateway revoie les instances dans Eureka
    $r = WaitFor { $x = Api GET '/api/courses/1' $student; if ($x.Status -eq 200) { $x } } 60
    Check 'Service revenu après redémarrage (200)' ($null -ne $r)
}

# ---------------------------------------------------------------------
$ko = @($results | Where-Object { -not $_.OK })
Write-Host ""
Write-Host ("=== Bilan : {0} / {1} tests OK ===" -f ($results.Count - $ko.Count), $results.Count) -ForegroundColor $(if ($ko.Count) { 'Yellow' } else { 'Green' })
if ($ko.Count) { $ko | Format-Table Test, Detail -AutoSize | Out-String | Write-Host }
