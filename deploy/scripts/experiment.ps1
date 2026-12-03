# Experiment runner for W7.3.2
# Runs the 30 office scenarios defined in experiment-cases.json against a running backend
# and writes raw indicators to docs/experiment-raw.csv.
#
# Usage:
#   powershell -NoProfile -ExecutionPolicy Bypass -File deploy\scripts\experiment.ps1
#   powershell ... -File deploy\scripts\experiment.ps1 -BaseUrl http://127.0.0.1:8080
#
# Preconditions: backend on BaseUrl, MySQL/Redis/RabbitMQ available, accounts admin/123456 and zhangsan/123456.
# This file must stay ASCII; all Chinese case inputs live in experiment-cases.json (UTF-8).

param(
    [string]$BaseUrl = 'http://127.0.0.1:8080',
    [string]$CasesFile = (Join-Path $PSScriptRoot 'experiment-cases.json'),
    [string]$OutputFile = (Join-Path $PSScriptRoot '..\..\docs\experiment-raw.csv'),
    [int]$PollTimeoutSeconds = 90
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$script:Tokens = @{}

function Invoke-Api {
    param([string]$Method, [string]$Path, [string]$Token, $Payload)
    $headers = @{}
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    $params = @{ Method = $Method; Uri = "$BaseUrl$Path"; Headers = $headers; UseBasicParsing = $true; TimeoutSec = 120 }
    if ($null -ne $Payload) {
        $json = $Payload | ConvertTo-Json -Depth 8 -Compress
        $params['ContentType'] = 'application/json; charset=utf-8'
        $params['Body'] = [System.Text.Encoding]::UTF8.GetBytes($json)
    }
    try {
        $resp = Invoke-WebRequest @params
        $body = $null
        # PowerShell 5 默认按响应头 charset 解码，后端未声明时会按 Latin-1 处理导致中文乱码，
        # 这里统一按 UTF-8 读取原始字节，并去掉可能存在的 BOM。
        $text = $null
        try {
            $stream = $resp.RawContentStream
            if ($stream.CanSeek) { $stream.Position = 0 }
            $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)
            $text = $reader.ReadToEnd()
            $reader.Close()
        } catch {
            $text = $resp.Content
        }
        try { $body = $text.TrimStart([char]0xFEFF) | ConvertFrom-Json } catch { }
        return @{ status = [int]$resp.StatusCode; body = $body }
    } catch {
        $status = 0
        $body = $null
        if ($_.Exception.Response) {
            $status = [int]$_.Exception.Response.StatusCode
            try {
                $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream(), [System.Text.Encoding]::UTF8)
                $text = $reader.ReadToEnd()
                $reader.Close()
                $body = $text | ConvertFrom-Json
            } catch { }
        }
        return @{ status = $status; body = $body }
    }
}

function Get-Token {
    param([string]$User)
    if ($script:Tokens.ContainsKey($User)) { return $script:Tokens[$User] }
    $password = '123456'
    $res = Invoke-Api -Method 'POST' -Path '/api/auth/login' -Payload @{ username = $User; password = $password }
    if ($res.status -ne 200 -or $res.body.code -ne 200) {
        throw "login failed for $User, http=$($res.status) code=$($res.body.code)"
    }
    $script:Tokens[$User] = $res.body.data.token
    return $script:Tokens[$User]
}

function Wait-Execution {
    param([long]$ExecutionId, [string]$Token)
    $deadline = (Get-Date).AddSeconds($PollTimeoutSeconds)
    $detail = $null
    while ((Get-Date) -lt $deadline) {
        $res = Invoke-Api -Method 'GET' -Path "/api/agent/execution/$ExecutionId" -Token $Token
        if ($res.status -eq 200 -and $res.body.code -eq 200) {
            $detail = $res.body.data
            $status = $detail.status
            if ($status -eq 'SUCCESS' -or $status -eq 'FAILED' -or $status -eq 'CANCELLED' -or $status -eq 'WAITING_CONFIRM') {
                return $detail
            }
        }
        Start-Sleep -Milliseconds 1000
    }
    return $detail
}

function Measure-SseFirstEvent {
    param([long]$ExecutionId, [string]$Token, [int]$TimeoutMs = 8000)
    try {
        $uri = "$BaseUrl/api/agent/stream/$ExecutionId`?token=$Token"
        $req = [System.Net.HttpWebRequest]::Create($uri)
        $req.Method = 'GET'
        $req.Accept = 'text/event-stream'
        $req.Timeout = $TimeoutMs
        $req.ReadWriteTimeout = $TimeoutMs
        $watch = [System.Diagnostics.Stopwatch]::StartNew()
        $resp = $req.GetResponse()
        $stream = $resp.GetResponseStream()
        $reader = New-Object System.IO.StreamReader($stream)
        $result = $null
        while (-not $reader.EndOfStream) {
            $line = $reader.ReadLine()
            if ($line -and $line.StartsWith('data:')) {
                $result = [int]$watch.ElapsedMilliseconds
                break
            }
            if ($watch.ElapsedMilliseconds -gt $TimeoutMs) { break }
        }
        $reader.Close()
        $resp.Close()
        return $result
    } catch {
        return $null
    }
}

function Run-ExecuteCase {
    param($Case)
    $token = Get-Token $Case.user
    $startWatch = [System.Diagnostics.Stopwatch]::StartNew()
    $res = Invoke-Api -Method 'POST' -Path '/api/agent/execute' -Token $token -Payload @{ userRequest = $Case.input }
    $planSuccess = ($res.status -eq 200 -and $res.body.code -eq 200 -and $res.body.data.executionId)
    $executionId = $null
    $finalStatus = $null
    $stepCount = $null
    $successSteps = $null
    $failedSteps = $null
    $toolCalls = $null
    $maxRetry = $null
    $needConfirm = $false
    $sseMs = $null
    $note = $null
    if ($planSuccess) {
        $executionId = $res.body.data.executionId
        $sseMs = Measure-SseFirstEvent -ExecutionId $executionId -Token $token
        $detail = Wait-Execution -ExecutionId $executionId -Token $token
        if ($detail) {
            $finalStatus = $detail.status
            $stepCount = $detail.totalSteps
            $successSteps = $detail.successSteps
            $failedSteps = $detail.failedSteps
            $toolCalls = 0
            $maxRetry = 0
            foreach ($step in $detail.steps) {
                $toolCalls += @($step.toolCalls).Count
                if ($step.retryCount -gt $maxRetry) { $maxRetry = $step.retryCount }
            }
            if ($finalStatus -eq 'WAITING_CONFIRM') { $needConfirm = $true }
            $failedStep = $detail.steps | Where-Object { $_.status -eq 'FAILED' } | Select-Object -First 1
            if ($failedStep) {
                $note = $failedStep.message
            } elseif (-not @($detail.steps).Count) {
                $note = $detail.message
            }
        }
    } else {
        $note = "submit http=$($res.status) code=$($res.body.code) msg=$($res.body.message)"
    }
    return [pscustomobject]@{
        caseId          = $Case.id
        category        = $Case.category
        type            = $Case.type
        user            = $Case.user
        submitCode      = if ($res.body) { $res.body.code } else { $res.status }
        planSuccess     = [bool]$planSuccess
        executionId     = $executionId
        finalStatus     = $finalStatus
        stepCount       = $stepCount
        successSteps    = $successSteps
        failedSteps     = $failedSteps
        toolCalls       = $toolCalls
        maxRetry        = $maxRetry
        needConfirm     = $needConfirm
        durationMs      = [int]$startWatch.ElapsedMilliseconds
        sseFirstEventMs = $sseMs
        note            = $note
    }
}

function Run-ChatCase {
    param($Case)
    $token = Get-Token $Case.user
    $startWatch = [System.Diagnostics.Stopwatch]::StartNew()
    $res = Invoke-Api -Method 'POST' -Path '/api/agent/chat' -Token $token -Payload @{ message = $Case.input }
    $ok = ($res.status -eq 200 -and $res.body.code -eq 200)
    $reply = $null
    if ($ok) { $reply = $res.body.data.reply }
    return [pscustomobject]@{
        caseId          = $Case.id
        category        = $Case.category
        type            = $Case.type
        user            = $Case.user
        submitCode      = if ($res.body) { $res.body.code } else { $res.status }
        planSuccess     = [bool]$ok
        executionId     = $null
        finalStatus     = if ($ok) { 'REPLIED' } else { 'FAILED' }
        stepCount       = $null
        successSteps    = $null
        failedSteps     = $null
        toolCalls       = $null
        maxRetry        = $null
        needConfirm     = $false
        durationMs      = [int]$startWatch.ElapsedMilliseconds
        sseFirstEventMs = $null
        note            = if ($reply) { $reply.Substring(0, [Math]::Min(60, $reply.Length)) } else { $res.body.message }
    }
}

function Run-ApprovalSubmitCase {
    param($Case)
    $token = Get-Token $Case.user
    $startWatch = [System.Diagnostics.Stopwatch]::StartNew()
    $res = Invoke-Api -Method 'POST' -Path '/api/approval/submit' -Token $token -Payload $Case.payload
    $ok = ($res.status -eq 200 -and $res.body.code -eq 200)
    return [pscustomobject]@{
        caseId          = $Case.id
        category        = $Case.category
        type            = $Case.type
        user            = $Case.user
        submitCode      = if ($res.body) { $res.body.code } else { $res.status }
        planSuccess     = [bool]$ok
        executionId     = $null
        finalStatus     = if ($ok) { $res.body.data.status } else { 'FAILED' }
        stepCount       = $null
        successSteps    = $null
        failedSteps     = $null
        toolCalls       = $null
        maxRetry        = $null
        needConfirm     = $false
        durationMs      = [int]$startWatch.ElapsedMilliseconds
        sseFirstEventMs = $null
        note            = if ($ok) { "approvalId=$($res.body.data.id)" } else { $res.body.message }
    }
}

function Run-ApprovalHandleCase {
    param($Case)
    $token = Get-Token $Case.user
    $startWatch = [System.Diagnostics.Stopwatch]::StartNew()
    $todo = Invoke-Api -Method 'GET' -Path '/api/approval/todo' -Token $token
    $targetId = $null
    if ($todo.status -eq 200 -and $todo.body.code -eq 200 -and @($todo.body.data.list).Count -gt 0) {
        $targetId = @($todo.body.data.list)[0].id
    }
    if (-not $targetId) {
        return [pscustomobject]@{
            caseId = $Case.id; category = $Case.category; type = $Case.type; user = $Case.user
            submitCode = $todo.body.code; planSuccess = $false; executionId = $null; finalStatus = 'NO_TODO'
            stepCount = $null; successSteps = $null; failedSteps = $null; toolCalls = $null; maxRetry = $null
            needConfirm = $false; durationMs = [int]$startWatch.ElapsedMilliseconds; sseFirstEventMs = $null
            note = 'no pending approval'
        }
    }
    $path = "/api/approval/$targetId/$($Case.handle)"
    $res = Invoke-Api -Method 'POST' -Path $path -Token $token -Payload @{ remark = $Case.remark }
    $ok = ($res.status -eq 200 -and $res.body.code -eq 200)
    return [pscustomobject]@{
        caseId          = $Case.id
        category        = $Case.category
        type            = $Case.type
        user            = $Case.user
        submitCode      = if ($res.body) { $res.body.code } else { $res.status }
        planSuccess     = [bool]$ok
        executionId     = $null
        finalStatus     = if ($ok) { $res.body.data.status } else { 'FAILED' }
        stepCount       = $null
        successSteps    = $null
        failedSteps     = $null
        toolCalls       = $null
        maxRetry        = $null
        needConfirm     = $false
        durationMs      = [int]$startWatch.ElapsedMilliseconds
        sseFirstEventMs = $null
        note            = if ($ok) { "approvalId=$targetId" } else { $res.body.message }
    }
}

function Run-ApiCase {
    param($Case)
    $token = Get-Token $Case.user
    $startWatch = [System.Diagnostics.Stopwatch]::StartNew()
    $res = Invoke-Api -Method $Case.method -Path $Case.path -Token $token
    $expect = [int]$Case.expectStatus
    $ok = ($res.status -eq $expect)
    return [pscustomobject]@{
        caseId          = $Case.id
        category        = $Case.category
        type            = $Case.type
        user            = $Case.user
        submitCode      = $res.status
        planSuccess     = [bool]$ok
        executionId     = $null
        finalStatus     = if ($ok) { "HTTP_$($res.status)" } else { "HTTP_$($res.status)" }
        stepCount       = $null
        successSteps    = $null
        failedSteps     = $null
        toolCalls       = $null
        maxRetry        = $null
        needConfirm     = $false
        durationMs      = [int]$startWatch.ElapsedMilliseconds
        sseFirstEventMs = $null
        note            = "expect=$expect"
    }
}

Write-Output "===== W7.3.2 experiment start, backend=$BaseUrl ====="
$cases = Get-Content -Path $CasesFile -Raw -Encoding UTF8 | ConvertFrom-Json
Write-Output ("cases loaded: " + @($cases).Count)

$rows = @()
foreach ($case in $cases) {
    Write-Output ("RUN " + $case.id + " [" + $case.category + "] " + $case.type)
    switch ($case.type) {
        'execute' { $row = Run-ExecuteCase $case }
        'chat' { $row = Run-ChatCase $case }
        'approvalSubmit' { $row = Run-ApprovalSubmitCase $case }
        'approvalHandle' { $row = Run-ApprovalHandleCase $case }
        'api' { $row = Run-ApiCase $case }
        default { throw "unknown case type: $($case.type)" }
    }
    $rows += $row
    Write-Output ("  code=" + $row.submitCode + " plan=" + $row.planSuccess + " status=" + $row.finalStatus + " duration=" + $row.durationMs + "ms sse=" + $row.sseFirstEventMs + "ms")
}

$csv = $rows | ConvertTo-Csv -NoTypeInformation
[System.IO.File]::WriteAllText((Resolve-Path -LiteralPath (Split-Path -Parent $OutputFile)).Path + "\" + (Split-Path -Leaf $OutputFile), ($csv -join "`r`n"), (New-Object System.Text.UTF8Encoding($true)))
Write-Output ("raw results written to " + $OutputFile)

$planOk = @($rows | Where-Object { $_.planSuccess }).Count
$execRows = @($rows | Where-Object { $_.type -eq 'execute' })
$execOk = @($execRows | Where-Object { $_.finalStatus -eq 'SUCCESS' }).Count
$confirmRows = @($execRows | Where-Object { $_.needConfirm }).Count
Write-Output ("summary: planSuccess=" + $planOk + "/" + $rows.Count + " executeSuccess=" + $execOk + "/" + $execRows.Count + " waitingConfirm=" + $confirmRows)
