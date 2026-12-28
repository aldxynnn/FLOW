$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot

$required = @(
    'README.md',
    '.gitattributes',
    '.env.example',
    'docker-compose.yml',
    'docker-compose.prod.yml',
    'backend\flow-backend\Dockerfile',
    'web\Dockerfile',
    'web\nginx.conf',
    'scripts\dev.ps1',
    'scripts\dev.sh',
    'android\gradle.properties.example',
    'android\keystore.properties.example',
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
    'backend\flow-backend\src\main\resources\db\migration\V3__production_backend_features.sql',
    'backend\flow-backend\src\main\resources\db\migration\V4__public_tracking_and_simulator_metadata.sql',
    'backend\flow-backend\src\main\resources\db\migration\V5__pod_verifications.sql',
    'backend\flow-backend\src\main\resources\db\migration\V6__geofences_and_cold_chain.sql',
    'backend\flow-backend\src\main\resources\db\migration\V7__audit_log_hash_chain.sql',
    'backend\flow-backend\src\main\resources\db\migration\V8__driver_safety_telematics.sql',
    'backend\flow-backend\src\main\resources\db\migration\V9__indexes_and_safety_foreign_keys.sql',
    'backend\flow-backend\src\main\kotlin\com\aldxynnn\flowbackend\FlowBackendApplication.kt',
    'backend\flow-backend\src\main\kotlin\com\aldxynnn\flowbackend\health\HealthController.kt',
    'web\index.html',
    'web\package.json',
    'web\vite.config.ts',
    'web\tsconfig.json',
    'web\src\main.tsx'
)

foreach ($item in $required) {
    $path = Join-Path $root $item

    if (-not (Test-Path -LiteralPath $path)) {
        throw "Missing required file: $item"
    }
}

Write-Host 'FLOW structure & Flyway V1-V9 check: OK'
Write-Host 'Android Gradle wrapper files: OK'
Write-Host 'Backend Gradle wrapper files: OK'

# Verify PostgreSQL host port 5433 consistency, PostGIS image, and Flyway/OpenAPI defaults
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
if ($appProps -notmatch 'springdoc\.api-docs\.enabled=\$\{OPENAPI_ENABLED:false\}') {
    throw 'application.properties must default OpenAPI docs to disabled.'
}
if ($composeYml -notmatch '5433\}:5432') {
    throw 'docker-compose.yml must default PostgreSQL host port to 5433.'
}
if ($composeYml -notmatch 'postgis/postgis') {
    throw 'docker-compose.yml must use a PostGIS-enabled PostgreSQL image.'
}
if ($prodProps -notmatch 'spring\.jpa\.hibernate\.ddl-auto=validate') {
    throw 'application-prod.properties must enforce spring.jpa.hibernate.ddl-auto=validate.'
}
if ($androidTpl -notmatch 'android\.useAndroidX=true') {
    throw 'android/gradle.properties.example must include android.useAndroidX=true.'
}
Write-Host 'Config, PostGIS, OpenAPI-off, and port 5433 invariant check: OK'

if (Get-Command git -ErrorAction SilentlyContinue) {
    Push-Location $root
    try {
        $trackedAndroidProps = git ls-files android/gradle.properties android/keystore.properties android/signing.properties '*.jks' '*.keystore' '*.p12' '*.pfx'
        if ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($trackedAndroidProps)) {
            throw "Sensitive Android config or signing files must not be tracked by Git: $trackedAndroidProps"
        }
    }
    finally {
        Pop-Location
    }
    Write-Host 'Git secret/config tracking check: OK'
}

if (Get-Command npm -ErrorAction SilentlyContinue) {
    $webDir = Join-Path $root 'web'
    if (Test-Path (Join-Path $webDir 'node_modules')) {
        Push-Location $webDir
        try {
            npm run lint
            if ($LASTEXITCODE -ne 0) { throw "Web ESLint check failed." }

            npm run typecheck
            if ($LASTEXITCODE -ne 0) { throw "Web TypeScript check failed." }

            npm run test
            if ($LASTEXITCODE -ne 0) { throw "Web Vitest unit tests failed." }

            npm run build
            if ($LASTEXITCODE -ne 0) { throw "Web production build failed." }
        }
        finally {
            Pop-Location
        }
        Write-Host 'Web lint, typecheck, test, build: OK'
    }
    else {
        Write-Host 'web/node_modules not found: run "cd web && npm install" to enable Web validation.'
    }
}
else {
    Write-Host 'npm not installed: Web validation skipped.'
}

Write-Host ''
Write-Host 'Full Gradle builds must be run on a machine with the required JDK, Android SDK, and network/dependency access.'
