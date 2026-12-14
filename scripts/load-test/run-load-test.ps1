<#
.SYNOPSIS
    Runs the FLOW v2.2.0 k6 telemetry & operations board load test suite.
.EXAMPLE
    .\scripts\load-test\run-load-test.ps1 -BaseUrl "http://localhost:8080" -Profile "standard"
#>
param(
    [string]$BaseUrl = $(if ($env:BASE_URL) { $env:BASE_URL } else { "http://localhost:8080" }),
    [ValidateSet("smoke", "standard", "stress")]
    [string]$Profile = $(if ($env:FLOW_LOAD_PROFILE) { $env:FLOW_LOAD_PROFILE } else { "standard" })
)

$ErrorActionPreference = "Stop"

if (-not (Get-Command k6 -ErrorAction SilentlyContinue)) {
    Write-Error @"
k6 is not installed or not in PATH.
Install k6 on Windows:
  winget install k6 --source winget
  # or: choco install k6
Docs: https://grafana.com/docs/k6/latest/set-up/install-k6/
"@
    exit 1
}

$scriptPath = Join-Path $PSScriptRoot "telemetry-stress.js"
Write-Host "Running FLOW k6 load test..." -ForegroundColor Cyan
Write-Host "  Target:  $BaseUrl"
Write-Host "  Profile: $Profile (smoke=10 VUs, standard=200-300 VUs, stress=500 VUs)"

$env:BASE_URL = $BaseUrl
$env:FLOW_LOAD_PROFILE = $Profile

k6 run $scriptPath
exit $LASTEXITCODE
