$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot

$required = @(
    'README.md',
    'RUN-FIRST.md',
    '.env.example',
    'docker-compose.yml',
    'android\gradle.properties.example',
    'android\gradlew.bat',
    'android\gradle\wrapper\gradle-wrapper.jar',
    'android\gradle\wrapper\gradle-wrapper.properties',
    'android\settings.gradle.kts',
    'android\app\build.gradle.kts',
    'backend\flow-backend\gradlew.bat',
    'backend\flow-backend\build.gradle.kts',
    'backend\flow-backend\src\main\resources\application.properties',
    'backend\flow-backend\src\main\resources\application-prod.properties',
    'backend\flow-backend\src\main\resources\db\migration\V1__baseline.sql',
    'backend\flow-backend\src\main\resources\db\migration\V2__trip_location_history.sql',
    'backend\flow-backend\src\main\kotlin\com\aldxynnn\flowbackend\FlowBackendApplication.kt',
    'backend\flow-backend\src\main\kotlin\com\aldxynnn\flowbackend\health\HealthController.kt',
    'web\index.html',
    'web\app.js',
    'web\styles.css'
)

foreach ($item in $required) {
    $path = Join-Path $root $item

    if (-not (Test-Path -LiteralPath $path)) {
        throw "Missing required file: $item"
    }
}

Write-Host 'FLOW structure check: OK'
Write-Host 'Android Gradle wrapper files: OK'
Write-Host 'Backend Gradle wrapper files: OK'

# Verify PostgreSQL host port 5433 consistency and Flyway/validate alignment
$envExample = Get-Content -Raw (Join-Path $root '.env.example')
$appProps   = Get-Content -Raw (Join-Path $root 'backend\flow-backend\src\main\resources\application.properties')
$prodProps  = Get-Content -Raw (Join-Path $root 'backend\flow-backend\src\main\resources\application-prod.properties')
$composeYml = Get-Content -Raw (Join-Path $root 'docker-compose.yml')
$androidTpl = Get-Content -Raw (Join-Path $root 'android\gradle.properties.example')

if ($envExample -notmatch 'localhost:5433/flow') {
    throw '.env.example must default PostgreSQL port to 5433.'
}
if ($appProps -notmatch 'localhost:5433/flow') {
    throw 'application.properties must default PostgreSQL port to 5433.'
}
if ($composeYml -notmatch '5433\}:5432') {
    throw 'docker-compose.yml must default PostgreSQL host port to 5433.'
}
if ($prodProps -notmatch 'spring\.jpa\.hibernate\.ddl-auto=validate') {
    throw 'application-prod.properties must enforce spring.jpa.hibernate.ddl-auto=validate.'
}
if ($androidTpl -notmatch 'android\.useAndroidX=true') {
    throw 'android/gradle.properties.example must include android.useAndroidX=true.'
}
Write-Host 'Config & port 5433 invariant check: OK'

if (Get-Command git -ErrorAction SilentlyContinue) {
    Push-Location $root
    try {
        $trackedAndroidProps = git ls-files android/gradle.properties
        if ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($trackedAndroidProps)) {
            throw 'android/gradle.properties must not be tracked by Git.'
        }
    }
    finally {
        Pop-Location
    }
    Write-Host 'Git secret/config tracking check: OK'
}

if (Get-Command node -ErrorAction SilentlyContinue) {
    Push-Location (Join-Path $root 'web')

    try {
        node --check app.js

        if ($LASTEXITCODE -ne 0) {
            throw "Web JavaScript syntax check failed."
        }
    }
    finally {
        Pop-Location
    }

    Write-Host 'Web JavaScript syntax: OK'
}
else {
    Write-Host 'Node not installed: JavaScript syntax check skipped.'
}

Write-Host ''
Write-Host 'Full Gradle builds must be run on a machine with the required JDK, Android SDK, and network/dependency access.'