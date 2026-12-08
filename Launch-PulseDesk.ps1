# PulseDesk launcher — starts the app (if needed) and opens the live dashboard.
$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$Backend = Join-Path $Root "backend"
$Frontend = Join-Path $Root "frontend"
$Url = "http://127.0.0.1:8000"
$HealthUrl = "$Url/api/health"

function Test-PulseDesk {
    try {
        $r = Invoke-WebRequest -Uri $HealthUrl -UseBasicParsing -TimeoutSec 2
        return $r.StatusCode -eq 200
    } catch {
        return $false
    }
}

function Ensure-Path {
    $env:Path = [System.Environment]::GetEnvironmentVariable("Path", "Machine") + ";" +
                [System.Environment]::GetEnvironmentVariable("Path", "User")
}

Ensure-Path

Write-Host "PulseDesk — starting..." -ForegroundColor Cyan

if (-not (Get-Command python -ErrorAction SilentlyContinue)) {
    Write-Host "Python was not found. Install Python, then try again." -ForegroundColor Red
    Read-Host "Press Enter to close"
    exit 1
}

# Prefer the built single-server UI so one click opens everything.
$Dist = Join-Path $Frontend "dist\index.html"
if (-not (Test-Path $Dist)) {
    Write-Host "Building dashboard UI (first run)..." -ForegroundColor Yellow
    if (-not (Get-Command npm -ErrorAction SilentlyContinue)) {
        Write-Host "Node/npm not found. Install Node.js LTS, then try again." -ForegroundColor Red
        Read-Host "Press Enter to close"
        exit 1
    }
    Push-Location $Frontend
    try {
        if (-not (Test-Path "node_modules")) {
            npm install
        }
        npm run build
    } finally {
        Pop-Location
    }
}

if (-not (Test-PulseDesk)) {
    Write-Host "Starting backend..." -ForegroundColor Yellow
    Push-Location $Backend
    try {
        python -m pip install -r requirements.txt --quiet
    } catch {
        # Continue even if pip quiet install warns; run.py will fail clearly if deps missing.
    }
    Pop-Location

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = "python"
    $psi.Arguments = "run.py"
    $psi.WorkingDirectory = $Backend
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.WindowStyle = [System.Diagnostics.ProcessWindowStyle]::Hidden
    [void][System.Diagnostics.Process]::Start($psi)

    $ready = $false
    foreach ($i in 1..40) {
        Start-Sleep -Milliseconds 500
        if (Test-PulseDesk) {
            $ready = $true
            break
        }
    }
    if (-not $ready) {
        Write-Host "Backend did not become ready. Check Python deps and port 8000." -ForegroundColor Red
        Read-Host "Press Enter to close"
        exit 1
    }
} else {
    Write-Host "PulseDesk is already running." -ForegroundColor Green
}

Write-Host "Opening dashboard..." -ForegroundColor Green
Start-Process $Url
