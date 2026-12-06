# One-command update push:  .\scripts\push.ps1 "describe what changed"
param([string]$Message = "Update VitalLink")
Set-Location (Split-Path $PSScriptRoot -Parent)
git add -A
git diff --cached --quiet
if ($LASTEXITCODE -eq 0) { Write-Host "Nothing to commit."; exit 0 }
git commit -m $Message
git push
