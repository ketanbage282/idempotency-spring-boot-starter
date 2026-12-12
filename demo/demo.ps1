$url = "http://localhost:8080/payments"
$dir = $PSScriptRoot

Set-Content -Path "$dir\body1.json" -Value '{"amount":500,"currency":"INR"}' -Encoding ascii
Set-Content -Path "$dir\body2.json" -Value '{"amount":900,"currency":"INR"}' -Encoding ascii

function Send-Payment($key, $file) {
    if ($key) {
        curl.exe -s -i -X POST $url -H "Content-Type: application/json" -H "Idempotency-Key: $key" --data-binary "@$dir\$file"
    } else {
        curl.exe -s -i -X POST $url -H "Content-Type: application/json" --data-binary "@$dir\$file"
    }
    Write-Host ""
}

$key = [guid]::NewGuid().ToString()
Write-Host "=== 1. First call: runs the handler (takes about 3 seconds) ===" -ForegroundColor Cyan
Send-Payment $key "body1.json"

Write-Host "=== 2. Same key, same body: replayed instantly, same payment id ===" -ForegroundColor Cyan
Send-Payment $key "body1.json"

Write-Host "=== 3. Same key, different body: 422 ===" -ForegroundColor Cyan
Send-Payment $key "body2.json"

Write-Host "=== 4. No Idempotency-Key header: 400 ===" -ForegroundColor Cyan
Send-Payment $null "body1.json"

Write-Host "=== 5. Duplicate while the first call is still running: 409 ===" -ForegroundColor Cyan
$key2 = [guid]::NewGuid().ToString()
$job = Start-Job -ScriptBlock {
    param($u, $k, $f)
    curl.exe -s -i -X POST $u -H "Content-Type: application/json" -H "Idempotency-Key: $k" --data-binary "@$f"
} -ArgumentList $url, $key2, "$dir\body1.json"
Start-Sleep -Seconds 1
Write-Host "Duplicate:" -ForegroundColor Yellow
Send-Payment $key2 "body1.json"
Write-Host "Original call, once it finishes:" -ForegroundColor Yellow
Receive-Job -Job $job -Wait | Out-Host
Remove-Job $job