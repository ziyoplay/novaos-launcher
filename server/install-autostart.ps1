#Requires -RunAsAdministrator
# Run explicitly on the hotel computer after configuring its .env.
$ErrorActionPreference = 'Stop'
if (!(Test-Path -LiteralPath (Join-Path $PSScriptRoot '.env') -PathType Leaf)) { throw 'Configure server/.env first.' }
if (!(Test-Path -LiteralPath (Join-Path $PSScriptRoot 'node_modules/fastify/package.json'))) { throw 'Install dependencies first.' }
$node = (Get-Command node.exe -CommandType Application | Select-Object -First 1).Source
$account = [System.Security.Principal.WindowsIdentity]::GetCurrent().Name
$task = New-ScheduledTaskAction -Execute $node -Argument '--env-file=.env src/index.ts' -WorkingDirectory $PSScriptRoot
$owner = New-ScheduledTaskPrincipal -UserId $account -LogonType S4U -RunLevel Limited
$trigger = New-ScheduledTaskTrigger -AtStartup
$settings = New-ScheduledTaskSettingsSet -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 20 -RestartInterval (New-TimeSpan -Minutes 1) -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
Register-ScheduledTask -TaskName 'NovaOS Hotel' -Action $task -Principal $owner -Trigger $trigger -Settings $settings
