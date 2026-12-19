[CmdletBinding()]
param(
    [switch]$CheckOnly,
    [switch]$Build,
    [switch]$NoBrowser,
    [switch]$All,
    [int]$TimeoutSeconds = 90
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $repoRoot

$envFile = Join-Path $repoRoot '.env'
$exampleFile = Join-Path $repoRoot '.env.example'

function Read-EnvFile {
    param([Parameter(Mandatory)][string]$Path)

    $map = @{}
    foreach ($line in Get-Content -LiteralPath $Path) {
        if ($line -match '^\s*#' -or $line -match '^\s*$') {
            continue
        }
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') {
            $map[$matches[1]] = $matches[2].Trim()
        }
    }
    return $map
}

if (-not (Test-Path -LiteralPath $envFile)) {
    Write-Host "ERROR: .env not found at $envFile" -ForegroundColor Red
    Write-Host 'Create it with: Copy-Item .env.example .env  (then review the values)' -ForegroundColor Yellow
    exit 1
}

if (-not (Test-Path -LiteralPath $exampleFile)) {
    Write-Host "ERROR: .env.example not found at $exampleFile" -ForegroundColor Red
    exit 1
}

$example = Read-EnvFile -Path $exampleFile
$actual = Read-EnvFile -Path $envFile

$requiredKeys = [System.Collections.Generic.List[string]]::new()
foreach ($key in $example.Keys) {
    if (-not $requiredKeys.Contains($key)) {
        $requiredKeys.Add($key)
    }
}

$criticalKeys = @(
    'MYSQL_ROOT_PASSWORD',
    'DB_USER',
    'DB_PASSWORD',
    'DB_HOST',
    'DB_PORT',
    'JWT_SECRET',
    'JWT_EXPIRATION_MS',
    'JWT_REFRESH_EXPIRATION_MS',
    'INTERNAL_SERVICE_KEY',
    'CORS_ALLOWED_ORIGINS',
    'VITE_API_BASE_URL',
    'GATEWAY_PORT',
    'AUTH_SERVICE_PORT',
    'USER_SERVICE_PORT',
    'PROJECT_SERVICE_PORT',
    'TASK_SERVICE_PORT',
    'NOTIFICATION_SERVICE_PORT',
    'FRONTEND_PORT'
)
foreach ($key in $criticalKeys) {
    if (-not $requiredKeys.Contains($key)) {
        $requiredKeys.Add($key)
    }
}

$problems = [System.Collections.Generic.List[string]]::new()
foreach ($key in $requiredKeys) {
    if (-not $actual.ContainsKey($key)) {
        $problems.Add("$key (missing)")
    }
    elseif ([string]::IsNullOrWhiteSpace([string]$actual[$key])) {
        $problems.Add("$key (blank)")
    }
}

foreach ($secretKey in @('JWT_SECRET', 'INTERNAL_SERVICE_KEY')) {
    if ($actual.ContainsKey($secretKey) -and -not [string]::IsNullOrWhiteSpace([string]$actual[$secretKey])) {
        $bytes = [Text.Encoding]::UTF8.GetByteCount([string]$actual[$secretKey])
        if ($bytes -lt 32) {
            $problems.Add("$secretKey (shorter than 32 UTF-8 bytes)")
        }
    }
}

Write-Host ''
Write-Host 'DoNow environment check' -ForegroundColor Cyan
Write-Host "  root:          $repoRoot"
Write-Host "  .env keys:     $($actual.Keys.Count)"
Write-Host "  required keys: $($requiredKeys.Count)"

if ($problems.Count -gt 0) {
    Write-Host ''
    Write-Host 'Missing, blank or invalid keys in .env (names only):' -ForegroundColor Red
    foreach ($problem in $problems) {
        Write-Host "  - $problem" -ForegroundColor Red
    }
    Write-Host ''
    Write-Host 'Fix .env before starting the stack. Never commit .env.' -ForegroundColor Yellow
    exit 1
}

Write-Host '  result:        OK (values were not printed)' -ForegroundColor Green

if ($CheckOnly) {
    Write-Host ''
    Write-Host 'Environment check passed (-CheckOnly).' -ForegroundColor Green
    exit 0
}

$composeArguments = @('compose', 'up', '-d')
if ($Build) {
    $composeArguments += '--build'
}

Write-Host ''
Write-Host "Starting the stack: docker $($composeArguments -join ' ')" -ForegroundColor Cyan
& docker @composeArguments
if ($LASTEXITCODE -ne 0) {
    Write-Host 'ERROR: docker compose failed to start the stack.' -ForegroundColor Red
    exit $LASTEXITCODE
}

$services = @(
    [pscustomobject]@{ Name = 'gateway';              Url = 'http://localhost:1437/actuator/health'; Status = 'waiting' },
    [pscustomobject]@{ Name = 'auth-service';         Url = 'http://localhost:1438/actuator/health'; Status = 'waiting' },
    [pscustomobject]@{ Name = 'user-service';         Url = 'http://localhost:1439/actuator/health'; Status = 'waiting' },
    [pscustomobject]@{ Name = 'project-service';      Url = 'http://localhost:1440/actuator/health'; Status = 'waiting' },
    [pscustomobject]@{ Name = 'task-service';         Url = 'http://localhost:1441/actuator/health'; Status = 'waiting' },
    [pscustomobject]@{ Name = 'notification-service'; Url = 'http://localhost:1442/actuator/health'; Status = 'waiting' },
    [pscustomobject]@{ Name = 'frontend';             Url = 'http://localhost:5173/';                 Status = 'waiting' }
)

$deadline = (Get-Date).AddSeconds([Math]::Max($TimeoutSeconds, 15))
Write-Host ''
Write-Host 'Waiting for readiness...' -ForegroundColor Cyan

while ((Get-Date) -lt $deadline) {
    $allReady = $true

    foreach ($service in $services) {
        if ($service.Status -eq 'UP') {
            continue
        }

        $ready = $false
        try {
            $response = Invoke-WebRequest -Uri $service.Url -UseBasicParsing -TimeoutSec 3
            if ($service.Name -eq 'frontend') {
                $ready = $response.StatusCode -ge 200 -and $response.StatusCode -lt 500
            }
            else {
                $ready = $response.StatusCode -eq 200
            }
        }
        catch {
            $ready = $false
        }

        if ($ready) {
            $service.Status = 'UP'
        }
        else {
            $allReady = $false
        }
    }

    if ($allReady) {
        break
    }

    Start-Sleep -Seconds 2
}

$services | Format-Table -Property Name, Status, Url -AutoSize | Out-String -Width 200 | Write-Host

$notReady = @($services | Where-Object { $_.Status -ne 'UP' })
if ($notReady.Count -gt 0) {
    Write-Host ''
    Write-Host "ERROR: Not ready within $TimeoutSeconds seconds: $($notReady.Name -join ', ')" -ForegroundColor Red
    Write-Host 'Inspect logs with: docker compose logs --tail=100 <service>' -ForegroundColor Yellow
    exit 1
}

Write-Host 'All services are ready.' -ForegroundColor Green
Write-Host ''
Write-Host 'Useful URLs' -ForegroundColor Cyan
Write-Host '  Landing page:      http://localhost:1437/'
Write-Host '  Aggregated docs:   http://localhost:1437/swagger-ui.html'
Write-Host '  Frontend:          http://localhost:5173'
Write-Host '  Service docs:      http://localhost:1438/swagger-ui.html (then 1439-1442)'
Write-Host ''
Write-Host 'Tip: use the Gateway Swagger UI and its Authorize button (bearer JWT) for protected endpoints.' -ForegroundColor DarkGray

if (-not $NoBrowser) {
    $browserUrls = @(
        'http://localhost:1437/',
        'http://localhost:1437/swagger-ui.html',
        'http://localhost:5173'
    )

    if ($All) {
        foreach ($port in 1438..1442) {
            $browserUrls += "http://localhost:$port/swagger-ui.html"
        }
    }

    foreach ($url in $browserUrls) {
        try {
            Start-Process $url | Out-Null
        }
        catch {
            Write-Host "Could not open $url in the default browser." -ForegroundColor Yellow
        }
    }
}

exit 0
