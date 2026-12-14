$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$BackendDir  = Join-Path $ProjectRoot "backend\flow-backend"
$WebDir      = Join-Path $ProjectRoot "web"

function Set-EnvDefault {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][string]$Value
    )
    $current = [Environment]::GetEnvironmentVariable($Name, "Process")
    if ([string]::IsNullOrWhiteSpace($current)) {
        [Environment]::SetEnvironmentVariable($Name, $Value, "Process")
    }
}

Write-Host ""
Write-Host "========================================"
Write-Host " FLOW DEVELOPMENT"
Write-Host "========================================"
Write-Host ""

# Safe local development defaults (never overwrite variables already set by the caller).
Set-EnvDefault "POSTGRES_DB" "flow"
Set-EnvDefault "POSTGRES_USER" "postgres"
Set-EnvDefault "POSTGRES_PASSWORD" "change-me"
Set-EnvDefault "FLOW_POSTGRES_PORT" "5433"
Set-EnvDefault "DB_URL" "jdbc:postgresql://127.0.0.1:$($env:FLOW_POSTGRES_PORT)/$($env:POSTGRES_DB)"
Set-EnvDefault "DB_USERNAME" $env:POSTGRES_USER
Set-EnvDefault "DB_PASSWORD" $env:POSTGRES_PASSWORD
Set-EnvDefault "JPA_DDL_AUTO" "validate"
Set-EnvDefault "JWT_SECRET" "FLOW-LOCAL-DEV-JWT-SECRET-CHANGE-ME-32-BYTES"
Set-EnvDefault "FLOW_CORS_ALLOWED_ORIGINS" "http://localhost:5500,http://127.0.0.1:5500,http://localhost:5173,http://127.0.0.1:5173,http://localhost:3000,http://127.0.0.1:3000,http://localhost:8080,http://127.0.0.1:8080"
Set-EnvDefault "FLOW_WEBSOCKET_ALLOWED_ORIGINS" "http://localhost:5500,http://127.0.0.1:5500,http://localhost:5173,http://127.0.0.1:5173,http://localhost:3000,http://127.0.0.1:3000,http://localhost:8080,http://127.0.0.1:8080"
Set-EnvDefault "FLOW_BOOTSTRAP_ADMIN_USERNAME" "admin"
Set-EnvDefault "FLOW_BOOTSTRAP_ADMIN_PASSWORD" "TestPassword-ChangeMe-123!"
Set-EnvDefault "VITE_DEMO_MODE" "true"

Write-Host "[1/4] Starting PostgreSQL + PostGIS..."
Push-Location $ProjectRoot
try {
    docker compose up -d postgres
    if ($LASTEXITCODE -ne 0) { throw "Docker Compose failed to start postgres." }

    Write-Host -NoNewline "Waiting for PostgreSQL to accept connections"
    $pgReady = $false
    for ($i = 0; $i -lt 30; $i++) {
        docker compose exec -T postgres pg_isready -U $env:POSTGRES_USER -d $env:POSTGRES_DB | Out-Null
        if ($LASTEXITCODE -eq 0) {
            $pgReady = $true
            break
        }
        Write-Host -NoNewline "."
        Start-Sleep -Seconds 1
    }
    Write-Host ""
    if (-not $pgReady) {
        throw "PostgreSQL did not become healthy within 30 seconds."
    }
} finally {
    Pop-Location
}
Write-Host "PostgreSQL + PostGIS is healthy on localhost:$($env:FLOW_POSTGRES_PORT)."
Write-Host ""

Write-Host "[2/4] Starting Spring Boot backend..."
$BackendCommand = 'Set-Location "' + $BackendDir + '"; .\gradlew.bat bootRun --no-daemon'
Start-Process powershell.exe -ArgumentList "-NoExit", "-Command", $BackendCommand
Write-Host "Backend process started."
Write-Host ""

Write-Host "[3/4] Starting web server (Vite)..."
$WebCommand = 'Set-Location "' + $WebDir + '"; if (-not (Test-Path "node_modules")) { npm install }; npm run dev -- --port 5173'
Start-Process powershell.exe -ArgumentList "-NoExit", "-Command", $WebCommand
Write-Host "Web server process started."
Write-Host ""

Write-Host "[4/4] Waiting for backend..."
$MaxAttempts = 60
$Attempt = 0
while ($Attempt -lt $MaxAttempts) {
    Start-Sleep -Seconds 1
    $Attempt++
    try {
        $Response = Invoke-WebRequest -Uri "http://localhost:8080/api/health" -UseBasicParsing -TimeoutSec 2
        if ($Response.StatusCode -eq 200) {
            Write-Host ""
            Write-Host "========================================"
            Write-Host " FLOW READY"
            Write-Host "========================================"
            Write-Host ""
            Write-Host "Backend : http://localhost:8080"
            Write-Host "Web     : http://localhost:5173"
            Write-Host "Postgres: localhost:$($env:FLOW_POSTGRES_PORT)"
            Write-Host ""
            Write-Host "Bootstrap admin: $($env:FLOW_BOOTSTRAP_ADMIN_USERNAME) / $($env:FLOW_BOOTSTRAP_ADMIN_PASSWORD)"
            Write-Host ""
            Write-Host "Open android/ in Android Studio to run the driver app."
            Write-Host ""
            exit 0
        }
    } catch { Write-Host -NoNewline "." }
}
Write-Host ""
throw "Backend did not become ready within $MaxAttempts seconds."
