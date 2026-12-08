# PulseDesk launcher — starts the API if needed and opens the live dashboard.
# Pass -Lan (PulseDesk-Phone.bat) so a phone on the same Wi-Fi can open the dashboard.
param(
    [switch]$Lan
)

$ErrorActionPreference = "Continue"
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$Backend = Join-Path $Root "backend"
$Frontend = Join-Path $Root "frontend"
$LogDir = Join-Path $Root "logs"
$LogFile = Join-Path $LogDir "launcher.log"
$ServerOut = Join-Path $LogDir "server.out.log"
$ServerErr = Join-Path $LogDir "server.err.log"
$Url = "http://127.0.0.1:8000"
$HealthUrl = "$Url/api/health"

New-Item -ItemType Directory -Force -Path $LogDir | Out-Null

function Write-Log([string]$Message, [string]$Color = "White") {
    $line = "[{0}] {1}" -f (Get-Date -Format "HH:mm:ss"), $Message
    Write-Host $line -ForegroundColor $Color
    Add-Content -Path $LogFile -Value $line
}

function Ensure-Path {
    $env:Path = [System.Environment]::GetEnvironmentVariable("Path", "Machine") + ";" +
                [System.Environment]::GetEnvironmentVariable("Path", "User")
}

function Resolve-Python {
    $candidates = @()

    foreach ($cmd in @("python", "py")) {
        try {
            $all = Get-Command $cmd -All -ErrorAction Stop
            foreach ($c in $all) {
                if ($c.Source) { $candidates += $c.Source }
            }
        } catch { }
    }

    $candidates += @(
        "$env:LOCALAPPDATA\Python\bin\python.exe",
        "$env:LOCALAPPDATA\Programs\Python\Python313\python.exe",
        "$env:LOCALAPPDATA\Programs\Python\Python312\python.exe",
        "$env:LOCALAPPDATA\Programs\Python\Python311\python.exe",
        "$env:ProgramFiles\Python313\python.exe",
        "$env:ProgramFiles\Python312\python.exe"
    )

    foreach ($path in ($candidates | Select-Object -Unique)) {
        if (-not $path) { continue }
        if ($path -match '\\WindowsApps\\') { continue }
        if (-not (Test-Path $path)) { continue }
        try {
            $out = & $path -c "import sys; print(sys.executable)" 2>$null
            if ($LASTEXITCODE -eq 0 -and $out) {
                $exe = ($out | Select-Object -Last 1).ToString().Trim()
                if ($exe -and (Test-Path $exe) -and ($exe -notmatch '\\WindowsApps\\')) {
                    return $exe
                }
            }
        } catch { }
    }
    return $null
}

function Test-PulseDesk {
    try {
        $r = Invoke-WebRequest -Uri $HealthUrl -UseBasicParsing -TimeoutSec 3
        return ($r.StatusCode -eq 200)
    } catch {
        return $false
    }
}

function Test-PythonDeps([string]$PythonExe) {
    & $PythonExe -c "import fastapi, uvicorn, psutil, pydantic" 2>$null
    return ($LASTEXITCODE -eq 0)
}

Ensure-Path
Write-Log "PulseDesk starting..." "Cyan"
Write-Log "Project root: $Root"

$Python = Resolve-Python
if (-not $Python) {
    Write-Log "Python was not found (Windows Store stub is ignored). Install Python from python.org and retry." "Red"
    Read-Host "Press Enter to close"
    exit 1
}
Write-Log "Using Python: $Python" "Green"

$Dist = Join-Path $Frontend "dist\index.html"
if (-not (Test-Path $Dist)) {
    Write-Log "Building dashboard UI (first run)..." "Yellow"
    $npm = Get-Command npm -ErrorAction SilentlyContinue
    if (-not $npm) {
        Write-Log "Node/npm not found. Install Node.js LTS, or run 'npm run build' in frontend/." "Red"
        Read-Host "Press Enter to close"
        exit 1
    }
    Push-Location $Frontend
    try {
        if (-not (Test-Path "node_modules")) {
            Write-Log "npm install..."
            npm install
            if ($LASTEXITCODE -ne 0) { throw "npm install failed" }
        }
        Write-Log "npm run build..."
        npm run build
        if ($LASTEXITCODE -ne 0) { throw "npm run build failed" }
    } catch {
        Write-Log "UI build failed: $_" "Red"
        Pop-Location
        Read-Host "Press Enter to close"
        exit 1
    }
    Pop-Location
}

if (-not (Test-PythonDeps $Python)) {
    Write-Log "Installing Python packages..." "Yellow"
    & $Python -m pip install -r (Join-Path $Backend "requirements.txt")
    if ($LASTEXITCODE -ne 0) {
        Write-Log "pip install failed. See output above." "Red"
        Read-Host "Press Enter to close"
        exit 1
    }
}

function Get-LanIPv4 {
    Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
        Where-Object {
            $_.IPAddress -notlike "127.*" -and
            $_.IPAddress -notlike "169.254.*" -and
            $_.PrefixOrigin -ne "WellKnown" -and
            $_.AddressState -eq "Preferred" -and
            $_.InterfaceAlias -notmatch "vEthernet|WSL|Virtual|Loopback|Bluetooth"
        } |
        Sort-Object { if ($_.InterfaceAlias -match "Wi-Fi|Wireless|WLAN") { 0 } else { 1 } } |
        Select-Object -ExpandProperty IPAddress -Unique
}

function Test-Http([string]$Target) {
    try {
        $r = Invoke-WebRequest -Uri $Target -UseBasicParsing -TimeoutSec 3
        return ($r.StatusCode -eq 200)
    } catch {
        return $false
    }
}

function Stop-Listener {
    $listeners = Get-NetTCPConnection -LocalPort 8000 -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique
    foreach ($procId in $listeners) {
        if ($procId -and $procId -ne 0) {
            Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
            Write-Log "Stopped process $procId that was using port 8000."
        }
    }
    Start-Sleep -Seconds 1
}

function Ensure-LanFirewall {
    $name = "PulseDesk LAN (TCP 8000)"
    $existing = Get-NetFirewallRule -DisplayName $name -ErrorAction SilentlyContinue
    if ($existing) {
        Write-Log "Firewall already allows PulseDesk on TCP 8000."
        return
    }
    try {
        New-NetFirewallRule -DisplayName $name -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8000 -Profile Private -ErrorAction Stop | Out-Null
        Write-Log "Allowed inbound TCP 8000 on Private networks." "Green"
    } catch {
        Write-Log "Could not add a firewall rule (Administrator is required). If the phone cannot connect, allow TCP port 8000 on Private networks." "Yellow"
    }
}

if ($Lan) {
    $env:PULSEDESK_HOST = "0.0.0.0"
    Write-Log "Phone mode: this PC will accept the PulseDesk app from your Wi-Fi." "Yellow"
    Write-Log "Trusted network only. The phone can see processes and end them, same as this PC." "Yellow"
} else {
    $env:PULSEDESK_HOST = "127.0.0.1"
}

$lanIps = @(Get-LanIPv4)
$localhostUp = Test-PulseDesk
$lanUp = $false
if ($Lan -and $lanIps.Count -gt 0) {
    $lanUp = Test-Http "http://$($lanIps[0]):8000/api/health"
}

$needStart = $true
if ($Lan) {
    if ($lanUp) {
        Write-Log "PulseDesk is already reachable from the network." "Green"
        $needStart = $false
    } elseif ($localhostUp) {
        Write-Log "PulseDesk is running for this PC only. Restarting it so the phone can connect..." "Yellow"
        Stop-Listener
    }
} elseif ($localhostUp) {
    Write-Log "PulseDesk is already running." "Green"
    $needStart = $false
}

if ($needStart) {
    Write-Log "Starting backend on port 8000..." "Yellow"

    foreach ($f in @($ServerOut, $ServerErr)) {
        if (Test-Path $f) { Remove-Item $f -Force -ErrorAction SilentlyContinue }
    }

    $env:PYTHONUNBUFFERED = "1"
    $proc = Start-Process -FilePath $Python `
        -ArgumentList "run.py" `
        -WorkingDirectory $Backend `
        -WindowStyle Hidden `
        -RedirectStandardOutput $ServerOut `
        -RedirectStandardError $ServerErr `
        -PassThru

    Write-Log "Backend PID $($proc.Id). Waiting for health check..."

    $ready = $false
    foreach ($i in 1..60) {
        Start-Sleep -Milliseconds 500
        if ($proc.HasExited) {
            Write-Log "Backend exited early (code $($proc.ExitCode)). See logs\server.err.log" "Red"
            if (Test-Path $ServerErr) { Get-Content $ServerErr | Select-Object -Last 40 | ForEach-Object { Write-Host $_ } }
            elseif (Test-Path $ServerOut) { Get-Content $ServerOut | Select-Object -Last 40 | ForEach-Object { Write-Host $_ } }
            Read-Host "Press Enter to close"
            exit 1
        }
        if (Test-PulseDesk) {
            $ready = $true
            break
        }
        if (($i % 6) -eq 0) {
            Write-Log "Still starting... ($([int]($i / 2))s)"
        }
    }

    if (-not $ready) {
        Write-Log "Backend did not become ready within 30s. See logs\server.err.log" "Red"
        if (Test-Path $ServerErr) { Get-Content $ServerErr | Select-Object -Last 40 | ForEach-Object { Write-Host $_ } }
        Read-Host "Press Enter to close"
        exit 1
    }
}

if (-not $Lan) {
    Write-Log "Opening dashboard: $Url" "Green"
    Start-Process $Url
    Start-Sleep -Milliseconds 600
    exit 0
}

Ensure-LanFirewall
$lanIps = @(Get-LanIPv4)
Write-Log "On your Samsung, open PulseDesk and enter one of these addresses:" "Green"
if ($lanIps.Count -eq 0) {
    Write-Log "No Wi-Fi/Ethernet address found. Connect this PC to the same network as the phone." "Red"
} else {
    foreach ($ip in $lanIps) {
        Write-Log "  http://${ip}:8000" "Green"
    }
}
Write-Log "Leave this PC awake. The server keeps running after you close this window." "Cyan"
Read-Host "Press Enter to close"
exit 0
