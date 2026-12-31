# =====================================================================
#  À lancer sur le PC d'AZIZ : enregistre learning-journey-service sur le serveur Eureka
#  d'un AUTRE PC du groupe (même Wi-Fi), par exemple celui de Selim.
#     powershell -ExecutionPolicy Bypass -File .\start-journey-remote.ps1 -EurekaHost 172.14.23.133
#
#  Paramètres :
#    -EurekaHost   IP du PC qui fait tourner Eureka (ipconfig chez lui, ligne « Carte réseau sans fil Wi-Fi »)
#    -EurekaPorts  port(s) Eureka sur ce PC (8761, ou 8761,8762 s'il lance les deux instances)
#    -Port         port de ce learning-journey-service (8083 par défaut)
#
#  Prérequis : Java 17+, Maven, MySQL démarré sur le port 3306 (Laragon / XAMPP, root sans mot de passe)
#  Arrêt : fermer le processus java sur le port choisi
# =====================================================================
param(
    [Parameter(Mandatory = $true)][string]$EurekaHost,
    [int[]]$EurekaPorts = @(8761),
    [int]$Port = 8083
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$logs = Join-Path $root 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null

# 1. L'IP de CE PC sur le réseau qui mène à Eureka (évite les cartes VirtualBox / VMware,
#    sinon le service s'annoncerait avec une IP que la Gateway de l'autre PC ne peut pas joindre)
$myIp = (Find-NetRoute -RemoteIPAddress $EurekaHost -ErrorAction SilentlyContinue | Where-Object { $_.IPAddress } | Select-Object -First 1).IPAddress
if (-not $myIp) { Write-Warning "Impossible de trouver une route vers $EurekaHost : êtes-vous sur le même Wi-Fi ?"; exit 1 }
Write-Host "IP de ce PC sur le réseau : $myIp"

# 2. MySQL et Eureka joignables ?
if (-not (Test-NetConnection localhost -Port 3306 -InformationLevel Quiet -WarningAction SilentlyContinue)) {
    Write-Warning 'MySQL ne répond pas sur le port 3306 : démarrez Laragon / XAMPP.'
    exit 1
}
foreach ($p in $EurekaPorts) {
    if (-not (Test-NetConnection $EurekaHost -Port $p -InformationLevel Quiet -WarningAction SilentlyContinue)) {
        Write-Warning "Eureka ne répond pas sur http://${EurekaHost}:$p : il doit être lancé, et son pare-feu doit autoriser le port $p."
        exit 1
    }
}
$zones = ($EurekaPorts | ForEach-Object { "http://${EurekaHost}:$_/eureka/" }) -join ','

# 3. JAR (compilé si absent)
$dir = Join-Path $root 'learning-journey-service\target'
$jar = Get-ChildItem $dir -Filter '*.jar' -ErrorAction SilentlyContinue | Where-Object { $_.Name -notlike '*.original' } | Select-Object -First 1
if (-not $jar) {
    Push-Location (Join-Path $root 'learning-journey-service'); mvn -q -DskipTests package; Pop-Location
    $jar = Get-ChildItem $dir -Filter '*.jar' | Where-Object { $_.Name -notlike '*.original' } | Select-Object -First 1
}

# 4. Lancement
$arguments = @('-Xms32m', '-Xmx192m', '-XX:+UseSerialGC', '-XX:TieredStopAtLevel=1', '-jar', "`"$($jar.FullName)`"",
    "--server.port=$Port",
    "--eureka.client.service-url.defaultZone=$zones",
    '--eureka.instance.prefer-ip-address=true', "--eureka.instance.ip-address=$myIp")
Start-Process java -ArgumentList $arguments -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $logs "journey-remote-$Port.log") -RedirectStandardError (Join-Path $logs "journey-remote-$Port.err.log") | Out-Null

for ($i = 0; $i -lt 90; $i++) {
    try { Invoke-WebRequest "http://localhost:$Port/actuator/health" -UseBasicParsing -TimeoutSec 2 | Out-Null; break } catch { Start-Sleep 2 }
}
Write-Host ''
Write-Host "learning-journey-service:$Port démarré ($myIp). Il apparaît en moins de 30 s sur :"
$EurekaPorts | ForEach-Object { Write-Host "  http://${EurekaHost}:$_" }
Write-Host ''
Write-Host "Pour que la Gateway de l'autre PC puisse appeler ce service, autorisez le port $Port"
Write-Host "dans le pare-feu de CE PC (PowerShell en administrateur) :"
Write-Host "  New-NetFirewallRule -DisplayName 'LearnHub journey $Port' -Direction Inbound -Protocol TCP -LocalPort $Port -RemoteAddress $EurekaHost -Action Allow -Profile Any"
