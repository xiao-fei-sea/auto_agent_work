# One-click deployment and validation for W8.1.6
# Usage:
#   powershell -NoProfile -ExecutionPolicy Bypass -File deploy\deploy.ps1
#   powershell ... -File deploy\deploy.ps1 -SkipBuild
#
# Steps: prepare .env -> docker compose config -> up -d --build -> health wait -> 8 validations.
# Keep this file ASCII-only (PowerShell 5 reads non-BOM files as ANSI).

param(
    [switch]$SkipBuild,
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

Set-Location $PSScriptRoot

function Read-EnvValue {
    param([string]$Key, [string]$Default)
    if (-not (Test-Path '.env')) { return $Default }
    $line = Get-Content '.env' | Where-Object { $_ -match "^\s*$([regex]::Escape($Key))\s*=" } | Select-Object -First 1
    if (-not $line) { return $Default }
    $value = ($line -split '=', 2)[1].Trim()
    if (-not $value) { return $Default }
    return $value
}

function Wait-Http {
    param([string]$Url, [int]$Timeout, [scriptblock]$Check)
    $deadline = (Get-Date).AddSeconds($Timeout)
    while ((Get-Date) -lt $deadline) {
        try {
            $resp = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 10
            if (-not $Check -or (& $Check $resp)) { return $resp }
        } catch { }
        Start-Sleep -Seconds 3
    }
    return $null
}

function Invoke-Api {
    param([string]$Method, [string]$Url, [string]$Token, $Payload)
    $headers = @{}
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    $params = @{ Method = $Method; Uri = $Url; Headers = $headers; UseBasicParsing = $true; TimeoutSec = 60 }
    if ($null -ne $Payload) {
        $params['ContentType'] = 'application/json; charset=utf-8'
        $params['Body'] = [System.Text.Encoding]::UTF8.GetBytes(($Payload | ConvertTo-Json -Depth 5 -Compress))
    }
    try {
        $resp = Invoke-WebRequest @params
        $text = [System.Text.Encoding]::UTF8.GetString($resp.RawContentStream.ToArray())
        return @{ status = [int]$resp.StatusCode; body = ($text.TrimStart([char]0xFEFF) | ConvertFrom-Json) }
    } catch {
        return @{ status = 0; body = $null }
    }
}

function Invoke-DockerExec {
    # docker CLI writes warnings to stderr; with ErrorActionPreference=Stop that aborts the script,
    # so run with a local preference and merge streams.
    param([string[]]$DockerArgs)
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        return ((& docker exec @DockerArgs 2>&1 | Out-String).Trim())
    } finally {
        $ErrorActionPreference = $previous
    }
}

if (-not (Test-Path '.env')) {
    Copy-Item '.env.example' '.env'
    Write-Output "[deploy] .env created from .env.example, please review secrets before production use"
}

Write-Output "===== STEP 1: docker compose config ====="
docker compose config --quiet
if ($LASTEXITCODE -ne 0) { throw "docker compose config failed" }
Write-Output "[deploy] compose file is valid"

Write-Output "===== STEP 2: up -d ====="
if ($SkipBuild) {
    docker compose up -d
} else {
    docker compose up -d --build
}
if ($LASTEXITCODE -ne 0) { throw "docker compose up failed" }

$backendPort = Read-EnvValue 'BACKEND_HOST_PORT' '8080'
$frontendPort = Read-EnvValue 'FRONTEND_HOST_PORT' '80'
$mgmtPort = Read-EnvValue 'RABBITMQ_MGMT_HOST_PORT' '15674'
$mysqlPass = Read-EnvValue 'MYSQL_ROOT_PASSWORD' 'Root@123456'
$redisPass = Read-EnvValue 'REDIS_PASSWORD' 'Redis@123456'
$base = "http://127.0.0.1:$backendPort"

Write-Output "===== STEP 3: wait for backend health ====="
$health = Wait-Http -Url "$base/actuator/health" -Timeout $TimeoutSeconds -Check {
    param($r)
    # Invoke-WebRequest 对 application/json 返回 byte[]，需按 UTF-8 解码后再匹配
    $text = [System.Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
    return ($text -match 'UP')
}
if (-not $health) { throw "backend health check timeout" }
$healthText = [System.Text.Encoding]::UTF8.GetString($health.RawContentStream.ToArray())
Write-Output "[deploy] backend health: $healthText"

Write-Output "===== STEP 3b: wait for ai-service health ====="
$aiPort = Read-EnvValue 'AI_SERVICE_HOST_PORT' '8090'
$aiHealth = Wait-Http -Url "http://127.0.0.1:$aiPort/health" -Timeout 120 -Check {
    param($r)
    $text = [System.Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
    return ($text -match 'ok')
}
if (-not $aiHealth) { throw "ai-service health check timeout" }
Write-Output "[deploy] ai-service health: ok (port $aiPort, works without API key)"

Write-Output "===== STEP 4: 8 validations ====="
$results = @()

$front = Wait-Http -Url "http://127.0.0.1:$frontendPort/" -Timeout 60
$results += [pscustomobject]@{ No = 1; Item = 'frontend page'; Result = if ($front -and $front.StatusCode -eq 200) { 'PASS' } else { 'FAIL' } }

$healthResp = Invoke-WebRequest -Uri "$base/actuator/health" -UseBasicParsing
$healthBody = [System.Text.Encoding]::UTF8.GetString($healthResp.RawContentStream.ToArray())
$results += [pscustomobject]@{ No = 2; Item = 'actuator health'; Result = if ($healthBody -match '"UP"') { 'PASS' } else { 'FAIL' } }

$login = Invoke-Api -Method 'POST' -Url "$base/api/auth/login" -Payload @{ username = 'admin'; password = '123456' }
$token = $null
if ($login.body -and $login.body.code -eq 200) { $token = $login.body.data.token }
$results += [pscustomobject]@{ No = 3; Item = 'login api'; Result = if ($token) { 'PASS' } else { 'FAIL' } }

$mysqlPing = Invoke-DockerExec @('office-mysql', 'mysqladmin', 'ping', '-h', '127.0.0.1', '-uroot', "-p$mysqlPass")
$results += [pscustomobject]@{ No = 4; Item = 'mysql ping'; Result = if ($mysqlPing -match 'alive') { 'PASS' } else { 'FAIL' } }

$redisPing = Invoke-DockerExec @('office-redis', 'redis-cli', '-a', $redisPass, 'ping')
$results += [pscustomobject]@{ No = 5; Item = 'redis ping'; Result = if ($redisPing -match 'PONG') { 'PASS' } else { 'FAIL' } }

try {
    $mq = Invoke-WebRequest -Uri "http://127.0.0.1:$mgmtPort/" -UseBasicParsing -TimeoutSec 10
    $mqOk = $mq.StatusCode -eq 200
} catch { $mqOk = $false }
$results += [pscustomobject]@{ No = 6; Item = 'rabbitmq management'; Result = if ($mqOk) { 'PASS' } else { 'FAIL' } }

if ($token) {
    # Chinese payloads are kept out of this ASCII-only file: decode from UTF-8 base64 at runtime.
    $utf8 = [System.Text.Encoding]::UTF8
    $execText = $utf8.GetString([Convert]::FromBase64String('5biu5oiR5Yib5bu65LiA5Liq5Lu75Yqh77ya6YOo572y5Y+R5biD5qOA5p+l77yM5piO5aSp5oiq5q2i'))
    $chatText = $utf8.GetString([Convert]::FromBase64String('5L2g5aW977yM6K+35LuL57uN5LiA5LiL5L2g6IO95YGa5LuA5LmI'))
    $exec = Invoke-Api -Method 'POST' -Url "$base/api/agent/execute" -Token $token -Payload @{ userRequest = $execText }
    $execId = $null
    if ($exec.body -and $exec.body.code -eq 200) { $execId = $exec.body.data.executionId }
    $sseOk = $false
    if ($execId) {
        try {
            $req = [System.Net.HttpWebRequest]::Create("$base/api/agent/stream/$execId`?token=$token")
            $req.Accept = 'text/event-stream'
            $req.Timeout = 10000
            $req.ReadWriteTimeout = 10000
            $resp = $req.GetResponse()
            $sseOk = ($resp.ContentType -match 'text/event-stream')
            $reader = New-Object System.IO.StreamReader($resp.GetResponseStream())
            $reader.ReadLine() | Out-Null
            $reader.Close()
            $resp.Close()
        } catch { }
    }
    $results += [pscustomobject]@{ No = 7; Item = 'sse stream'; Result = if ($sseOk) { 'PASS' } else { 'FAIL' } }

    $chat = Invoke-Api -Method 'POST' -Url "$base/api/agent/chat" -Token $token -Payload @{ message = $chatText }
    $chatOk = ($chat.body -and $chat.body.code -eq 200 -and $chat.body.data.reply)
    $results += [pscustomobject]@{ No = 8; Item = 'ai chat'; Result = if ($chatOk) { 'PASS' } else { 'FAIL' } }
} else {
    $results += [pscustomobject]@{ No = 7; Item = 'sse stream'; Result = 'SKIP' }
    $results += [pscustomobject]@{ No = 8; Item = 'ai chat'; Result = 'SKIP' }
}

$results | Format-Table -AutoSize | Out-String | Write-Output

$passCount = @($results | Where-Object { $_.Result -eq 'PASS' }).Count
Write-Output ("[deploy] validations passed: " + $passCount + "/8")
Write-Output ("[deploy] frontend: http://localhost:" + $frontendPort + "  backend health: " + $base + "/actuator/health  rabbitmq: http://localhost:" + $mgmtPort)
