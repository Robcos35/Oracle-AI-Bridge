# ============================================================
# start.ps1  —  Avvio oracle-ai-bridge
# ============================================================
# Uso:
#   .\start.ps1                          # usa profilo JSON "mock-dev" (default in oracle-connections.json)
#   .\start.ps1 -Profile prod            # usa profilo JSON "prod"
#   .\start.ps1 -Url "jdbc:..." -User U -Pass P  # credenziali dirette
# ============================================================

param(
    [string]$Profile = "",
    [string]$Url     = "",
    [string]$User    = "",
    [string]$Pass    = ""
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

Write-Host ""
Write-Host "=== oracle-ai-bridge ===" -ForegroundColor Cyan
Write-Host ""

# Pulisce eventuali variabili Oracle residue nel processo corrente
Remove-Item Env:ORACLE_URL             -ErrorAction SilentlyContinue
Remove-Item Env:ORACLE_USERNAME        -ErrorAction SilentlyContinue
Remove-Item Env:ORACLE_PASSWORD        -ErrorAction SilentlyContinue
Remove-Item Env:ORACLE_CONNECTION_NAME -ErrorAction SilentlyContinue

# ---------------------------------------------------------------
# Modalita' 1 — credenziali dirette via parametro
# ---------------------------------------------------------------
if ($Url -ne "" -and $User -ne "" -and $Pass -ne "") {
    $env:ORACLE_URL      = $Url
    $env:ORACLE_USERNAME = $User
    $env:ORACLE_PASSWORD = $Pass
    Write-Host "Modalita': credenziali dirette" -ForegroundColor Yellow
    Write-Host "  URL  : $Url"
    Write-Host "  User : $User"
    Write-Host ""

# ---------------------------------------------------------------
# Modalita' 2 — profilo JSON (default: legge activeConnection dal file)
# ---------------------------------------------------------------
} else {
    $jsonPath = Join-Path $PSScriptRoot "config\oracle-connections.json"

    if (-not (Test-Path $jsonPath)) {
        Write-Host "ERRORE: $jsonPath non trovato." -ForegroundColor Red
        Write-Host "Copia config\oracle-connections.json.template in config\oracle-connections.json e compila le credenziali." -ForegroundColor Red
        exit 1
    }

    $json = Get-Content $jsonPath -Raw | ConvertFrom-Json

    # Scegli il profilo: parametro > activeConnection nel file
    $profileName = if ($Profile -ne "") { $Profile } else { $json.activeConnection }

    if (-not $profileName) {
        Write-Host "ERRORE: nessun profilo specificato e activeConnection non impostato nel JSON." -ForegroundColor Red
        exit 1
    }

    $conn = $json.connections.$profileName
    if (-not $conn) {
        $available = ($json.connections.PSObject.Properties.Name) -join ", "
        Write-Host "ERRORE: profilo '$profileName' non trovato nel JSON. Disponibili: $available" -ForegroundColor Red
        exit 1
    }

    if (-not $conn.url -or -not $conn.username -or -not $conn.password) {
        Write-Host "ERRORE: il profilo '$profileName' ha url/username/password mancanti." -ForegroundColor Red
        exit 1
    }

    $env:ORACLE_URL      = $conn.url
    $env:ORACLE_USERNAME = $conn.username
    $env:ORACLE_PASSWORD = $conn.password

    Write-Host "Modalita': profilo JSON '$profileName'" -ForegroundColor Yellow
    Write-Host "  URL  : $($conn.url)"
    Write-Host "  User : $($conn.username)"
    Write-Host ""
}

# ---------------------------------------------------------------
# Avvio
# ---------------------------------------------------------------
Write-Host "Avvio su http://localhost:8088 ..." -ForegroundColor Green
Write-Host "  UI:     http://localhost:8088/ui/operations"
Write-Host "  Health: http://localhost:8088/api/health"
Write-Host "  MCP:    http://localhost:8088/sse"
Write-Host ""
Write-Host "Premi Ctrl+C per fermare." -ForegroundColor DarkGray
Write-Host ""

Set-Location $PSScriptRoot
& ".\mvnw.cmd" spring-boot:run
