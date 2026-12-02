[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [string]$Action = 'menu',

    [Parameter(Position = 1)]
    [string]$Service
)

$ErrorActionPreference = 'Stop'
$Root = 'E:\Java_SpringBoot\ExoCommerce-Backend'
$StateFile = Join-Path $Root '.exo-service-processes.json'
$LogRoot = Join-Path $Root 'logs'

$Services = @(
    'eureka-service',
    'api-gateway',
    'auth-service',
    'user-service',
    'product-service',
    'cart-service',
    'order-service'
)

function Read-State {
    $state = @{}
    if (Test-Path -LiteralPath $StateFile) {
        try {
            $parsed = Get-Content -LiteralPath $StateFile -Raw | ConvertFrom-Json
            foreach ($p in $parsed.PSObject.Properties) {
                $state[$p.Name] = @{
                    Pid = [int]$p.Value.Pid
                    Folder = [string]$p.Value.Folder
                    Started = [string]$p.Value.Started
                }
            }
        } catch {
            Write-Warning "Could not read state file; treating services as untracked."
        }
    }
    return $state
}

function Save-State($state) {
    $state | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $StateFile -Encoding UTF8
}

function Test-TrackedProcess([int]$processId) {
    # PID 0 is the Windows System Idle Process, never a service launcher.
    if ($processId -le 4) { return $false }
    return [bool](Get-Process -Id $processId -ErrorAction SilentlyContinue)
}

function Start-One([string]$name) {
    $folder = Join-Path $Root $name
    if (-not (Test-Path -LiteralPath $folder -PathType Container)) {
        Write-Host "MISSING: $name ($folder)" -ForegroundColor Red
        return
    }

    $state = Read-State
    if ($state.ContainsKey($name)) {
        $existingPid = [int]$state[$name].Pid
        if (Test-TrackedProcess $existingPid) {
            Write-Host "ALREADY RUNNING: $name (PID $existingPid)" -ForegroundColor Yellow
            return
        }

        # Remove stale/invalid entries (including PID 0) before starting.
        $state.Remove($name)
        Save-State $state
    }

    $mvnw = Join-Path $folder 'mvnw.cmd'
    if (Test-Path -LiteralPath $mvnw) {
        $command = "`"$mvnw`" spring-boot:run"
    } elseif (Get-Command mvn.cmd -ErrorAction SilentlyContinue) {
        $command = "mvn.cmd spring-boot:run"
    } elseif (Get-Command mvn -ErrorAction SilentlyContinue) {
        $command = "mvn spring-boot:run"
    } else {
        Write-Host "Maven not found for $name. Add mvnw.cmd or install Maven." -ForegroundColor Red
        return
    }

    $serviceLogDir = Join-Path $LogRoot $name
    New-Item -ItemType Directory -Path $serviceLogDir -Force | Out-Null
    $stdout = Join-Path $serviceLogDir 'console.log'
    $stderr = Join-Path $serviceLogDir 'error.log'

    # Run each Maven process in the background; output is kept in separate log files.
    $proc = Start-Process -FilePath 'cmd.exe' `
        -ArgumentList @('/c', $command) `
        -WorkingDirectory $folder `
        -WindowStyle Hidden `
        -RedirectStandardOutput $stdout `
        -RedirectStandardError $stderr `
        -PassThru

    $state[$name] = @{
        Pid = $proc.Id
        Folder = $folder
        Started = (Get-Date).ToString('s')
    }
    Save-State $state
    Write-Host ("START REQUESTED: {0,-16} PID {1}" -f $name, $proc.Id) -ForegroundColor Green
    Write-Host "  Logs: $serviceLogDir"
}

function Stop-One([string]$name) {
    $state = Read-State
    if (-not $state.ContainsKey($name)) {
        Write-Host "NOT TRACKED: $name (not started by this manager)" -ForegroundColor Yellow
        return
    }

    $processId = [int]$state[$name].Pid
    if (Test-TrackedProcess $processId) {
        & taskkill.exe /PID $processId /T /F | Out-Null
        Write-Host "STOPPED: $name" -ForegroundColor Green
    } else {
        Write-Host "ALREADY STOPPED: $name" -ForegroundColor DarkYellow
    }

    $state.Remove($name)
    Save-State $state
}

function Start-All {
    Write-Host "`nStarting Eureka first..." -ForegroundColor Cyan
    Start-One 'eureka-service'
    Start-Sleep -Seconds 8
    foreach ($name in $Services) {
        if ($name -ne 'eureka-service') { Start-One $name }
    }
    Write-Host "`nStartup commands sent. Check status in a few seconds." -ForegroundColor Cyan
}

function Stop-All {
    foreach ($name in ($Services[6..0])) { Stop-One $name }
}

function Restart-All {
    Stop-All
    Start-Sleep -Seconds 2
    Start-All
}

function Show-Status {
    $state = Read-State
    foreach ($name in $Services) {
        if ($state.ContainsKey($name) -and (Test-TrackedProcess ([int]$state[$name].Pid))) {
            Write-Host ("RUNNING (process active)  {0,-16} PID {1}" -f $name, $state[$name].Pid) -ForegroundColor Green
        } elseif ($state.ContainsKey($name)) {
            Write-Host "PROCESS EXITED            $name (check logs)" -ForegroundColor Red
        } else {
            Write-Host "NOT STARTED BY MANAGER    $name" -ForegroundColor DarkGray
        }
    }
    Write-Host "`nNote: RUNNING means the launcher process exists; confirm application readiness in the logs/Eureka dashboard."
}

function Invoke-CommandText([string]$line) {
    $parts = $line.Trim() -split '\s+', 2
    $cmd = $parts[0].ToLowerInvariant()
    $svc = if ($parts.Count -gt 1) { $parts[1].ToLowerInvariant() } else { $null }

    switch ($cmd) {
        'start-all' { Start-All }
        'stop-all' { Stop-All }
        'restart-all' { Restart-All }
        'status' { Show-Status }
        'logs' {
            if (-not $svc -or $svc -notin $Services) {
                Write-Host "Usage: logs <service-name>. Services: $($Services -join ', ')" -ForegroundColor Yellow
            } else {
                $log = Join-Path (Join-Path $LogRoot $svc) 'console.log'
                if (Test-Path $log) { Get-Content -LiteralPath $log -Tail 40 -Wait } else { Write-Host "No log found for $svc." }
            }
        }
        'start' {
            if ($svc -in $Services) { Start-One $svc }
            else { Write-Host "Usage: start <service-name>. Services: $($Services -join ', ')" -ForegroundColor Yellow }
        }
        'stop' {
            if ($svc -in $Services) { Stop-One $svc }
            else { Write-Host "Usage: stop <service-name>. Services: $($Services -join ', ')" -ForegroundColor Yellow }
        }
        'restart' {
            if ($svc -in $Services) { Stop-One $svc; Start-Sleep -Seconds 2; Start-One $svc }
            else { Write-Host "Usage: restart <service-name>. Services: $($Services -join ', ')" -ForegroundColor Yellow }
        }
        'help' {
            Write-Host @"
Commands:
  start-all       Start all seven services
  stop-all        Stop services started by this manager
  restart-all     Restart all seven services
  start <service> Start one service
  stop <service>  Stop one service
  restart <service>
  status          Show tracked process status
  logs <service>  Follow that service's console log (Ctrl+C to return)
  help            Show commands
  exit            Close this manager window

Services: $($Services -join ', ')
"@
        }
        'exit' { return $false }
        '' { }
        default { Write-Host "Unknown command. Type 'help'." -ForegroundColor Yellow }
    }
    return $true
}

if (-not (Test-Path -LiteralPath $Root -PathType Container)) {
    throw "Project root not found: $Root"
}
New-Item -ItemType Directory -Path $LogRoot -Force | Out-Null

if ($Action -ne 'menu') {
    switch ($Action.ToLowerInvariant()) {
        'start-all' { Start-All }
        'stop-all' { Stop-All }
        'restart-all' { Restart-All }
        'status' { Show-Status }
        'start' { if ($Service -in $Services) { Start-One $Service } else { throw "Unknown service: $Service" } }
        'stop' { if ($Service -in $Services) { Stop-One $Service } else { throw "Unknown service: $Service" } }
        'restart' { if ($Service -in $Services) { Stop-One $Service; Start-Sleep 2; Start-One $Service } else { throw "Unknown service: $Service" } }
        default { Write-Host "Unknown action '$Action'. Run without arguments for the command menu." }
    }
    exit
}

Write-Host @"
========================================
       EXOCOMMERCE SERVICE MANAGER
========================================
Type 'help' to see commands.
Logs are saved under: $LogRoot
========================================
"@ -ForegroundColor Cyan

while ($true) {
    $line = Read-Host 'ExoCommerce'
    if (-not (Invoke-CommandText $line)) { break }
}
