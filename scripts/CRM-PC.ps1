param(
    [ValidateSet('Init','Start','Stop','Status','Logs','Backup','Update','Rollback','RestoreTest','ImportEmpty','Password','Reconnect')]
    [string]$Action = 'Start',
    [string]$BackupFile,
    [string]$TargetDatabase
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$composeArgs = @('compose', '-f', (Join-Path $root 'compose.pc.yaml'))

function Invoke-Docker {
    param([string[]]$Arguments)
    & docker @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Docker command failed (exit $LASTEXITCODE). Read the error above; no data cleanup is performed." }
}
function Invoke-Compose {
    param([string[]]$Arguments)
    Invoke-Docker -Arguments ($composeArgs + $Arguments)
}
function Assert-Secrets {
    foreach ($name in @('postgres-admin-password','postgres-password','application-local.properties')) {
        $path = Join-Path $root ('.local/' + $name)
        if (-not (Test-Path -LiteralPath $path -PathType Leaf) -or (Get-Item -LiteralPath $path).Length -eq 0) {
            throw 'Local secrets are missing. Restore the original .local files for the existing database. Do not run Init or regenerate passwords.'
        }
    }
}

function Assert-BackupFile {
    if (-not $BackupFile -or $BackupFile -notmatch '^[A-Za-z0-9_][A-Za-z0-9_.-]*$') { throw 'Provide -BackupFile: a filename from .local/pc-backups, without a path.' }
}

function Assert-ExistingDatabaseMount {
    $databaseId = (& docker @composeArgs ps -a -q postgres)
    if ($LASTEXITCODE -ne 0 -or -not $databaseId -or @($databaseId).Count -ne 1) {
        throw 'Cannot identify the existing PostgreSQL container. Check its real data attachment; no update was started.'
    }
    $mountJson = (& docker inspect --format '{{json .Mounts}}' $databaseId)
    if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect the existing database mount.' }
    $mounts = ConvertFrom-Json -InputObject ($mountJson -join [Environment]::NewLine)
    $dataMount = @($mounts | Where-Object { $_.Destination -eq '/var/lib/postgresql/data' })
    if ($dataMount.Count -ne 1 -or $dataMount[0].Type -ne 'volume' -or $dataMount[0].Name -ne 'ncleancrm-pc-data') {
        throw 'Existing database is not attached to ncleancrm-pc-data. Preserve it and establish the correct update procedure; no containers were changed.'
    }
}

Push-Location $root
try {
    Invoke-Docker -Arguments @('info','--format','{{.ServerVersion}}')
    Invoke-Docker -Arguments @('compose','version')
    if ($Action -in 'Init','Reconnect') {
        $present = @('postgres-admin-password','postgres-password','application-local.properties') |
            Where-Object { Test-Path -LiteralPath (Join-Path $root ('.local/' + $_)) }
        if (@($present).Count -gt 0 -and @($present).Count -lt 3) {
            throw 'Incomplete local configuration. Restore the original secrets; do not overwrite them.'
        }
        # Listing instead of inspecting: Windows PowerShell 5.1 stops on any redirected error text.
        $volumes = @(& docker volume ls -q)
        if ($LASTEXITCODE -ne 0) { throw 'Cannot list Docker volumes.' }
        $found = $volumes -contains 'ncleancrm-pc-data'
        if (-not $found -and $Action -eq 'Reconnect') { throw 'There is no CRM database on this computer. Run -Action Init, then -Action ImportEmpty with your backup.' }
        if (@($present).Count -eq 0) {
            if ($found -and $Action -eq 'Init') { throw 'A CRM database already exists on this computer. Use the original folder with its .local files. If that folder is gone for good, run -Action Reconnect.' }
            New-Item -ItemType Directory -Force -Path (Join-Path $root '.local') | Out-Null
        }
        Invoke-Compose -Arguments @('build','app','postgres')
        if (@($present).Count -eq 0) {
            Invoke-Compose -Arguments @('--profile','tools','run','--rm','--no-deps','init')
        } else { Write-Host 'Using existing local secrets. No passwords were changed.' }
        Assert-Secrets
        New-Item -ItemType Directory -Force -Path (Join-Path $root '.local/pc-backups') | Out-Null
        if ($Action -eq 'Reconnect') {
            # The data stays where it is. The database only accepts the passwords created a moment ago.
            # Containers left from the deleted folder still hold its files, so each one is created again.
            Invoke-Compose -Arguments @('stop','app','backup')
            Invoke-Compose -Arguments @('up','-d','--no-build','--force-recreate','--wait','--wait-timeout','180','postgres')
            Invoke-Compose -Arguments @('exec','-T','postgres','nclean-new-passwords.sh')
            Invoke-Compose -Arguments @('--profile','tools','run','--rm','ops','backup')
            Invoke-Compose -Arguments @('up','-d','--no-build','--force-recreate','--wait','--wait-timeout','180','app','backup')
            Write-Host 'Your data is back. Log in as local-owner with the new password and copy the backup to another drive.'
            return
        }
        Invoke-Docker -Arguments @('volume','create','ncleancrm-pc-data')
        Write-Host 'Ready. Run .\scripts\CRM-PC.ps1 -Action Start.'
        return
    }
    Assert-Secrets
    New-Item -ItemType Directory -Force -Path (Join-Path $root '.local/pc-backups') | Out-Null
    switch ($Action) {
        'Start' {
            # Starting does not silently build/update code or choose another volume.
            Invoke-Compose -Arguments @('up','-d','--no-build','--wait','--wait-timeout','180')
            Write-Host 'CRM: http://127.0.0.1:8081 (unless CRM_HTTP_PORT was changed). Login: local-owner.'
        }
        'Password' {
            Invoke-Compose -Arguments @('--profile','tools','run','--rm','--no-deps','init','password')
            # A new container, because the running one still reads the old file.
            Invoke-Compose -Arguments @('up','-d','--no-build','--force-recreate','--wait','--wait-timeout','180','app','backup')
            Write-Host 'The new password works now. Login: local-owner. Every device has to log in again.'
        }
        'Stop' { Invoke-Compose -Arguments @('stop') }
        'Status' {
            Invoke-Compose -Arguments @('ps')
            $latest = Get-ChildItem -LiteralPath (Join-Path $root '.local/pc-backups') -Filter '*.dump' | Sort-Object LastWriteTime | Select-Object -Last 1
            if ($latest) { Write-Host "Latest backup: $($latest.Name)" } else { Write-Host 'No backup yet. The first one is made a few minutes after Start.' }
        }
        'Logs' { Invoke-Compose -Arguments @('logs','--tail','100','app','postgres','backup') }
        'Backup' { Invoke-Compose -Arguments @('--profile','tools','run','--rm','ops','backup') }
        'Update' {
            Assert-ExistingDatabaseMount
            # Build failures leave the running installation available. The old container keeps its image ID.
            Invoke-Compose -Arguments @('build','app','postgres')
            $previousIds = @(& docker @composeArgs ps -q app backup)
            if ($LASTEXITCODE -ne 0) { throw 'Cannot determine the currently running app.' }
            $upgradeStarted = $false
            try {
                # A copy running in the background would hold up the migrations.
                Invoke-Compose -Arguments @('stop','app','backup')
                Invoke-Compose -Arguments @('--profile','tools','run','--rm','ops','backup')
                $upgradeStarted = $true
                Invoke-Compose -Arguments @('up','-d','--no-build','--wait','--wait-timeout','180')
            } catch {
                if (-not $upgradeStarted -and $previousIds) {
                    Write-Host 'Update failed before migration. Restarting the previous container without recreation.'
                    & docker start @previousIds
                    if ($LASTEXITCODE -ne 0) { Write-Warning 'Previous app could not be restarted. Data was not removed.' }
                }
                if ($upgradeStarted) { Write-Warning 'Startup/migration began. No automatic rollback of code or schema was attempted. To return, use -Action Rollback with the backup named above: docs/AKTUALIZACJA-KOMPUTERA.md.' }
                throw
            }
            Write-Host 'Update completed. Verify login and your saved orders; copy the backup to another drive.'
        }
        'Rollback' {
            # Data only. The previous code is selected afterwards with git, then built by its own Update.
            Assert-BackupFile
            Assert-ExistingDatabaseMount
            Invoke-Compose -Arguments @('stop','app','backup')
            try {
                Invoke-Compose -Arguments @('--profile','tools','run','--rm','-e',"BACKUP_FILE=$BackupFile",'ops','rollback')
            } catch {
                Write-Warning 'Rollback did not finish. No database was deleted. Run -Action Start to continue with the current version and check your latest orders.'
                throw
            }
            Write-Host 'The CRM is stopped. Recovering lost data: run -Action Start.'
            Write-Host 'Returning after an update: do not start it yet, select the previous version with git switch --detach, then run -Action Update.'
        }
        { $_ -in 'RestoreTest','ImportEmpty' } {
            Assert-BackupFile
            if ($Action -eq 'ImportEmpty') {
                Invoke-Compose -Arguments @('stop','app')
                $operation = 'import-empty'
            } else {
                if ($TargetDatabase -notmatch '^nclean_restore_[a-z0-9_]{1,40}$') { throw 'Provide a new -TargetDatabase starting with nclean_restore_.' }
                $operation = 'restore-test'
            }
            Invoke-Compose -Arguments @('--profile','tools','run','--rm','-e',"BACKUP_FILE=$BackupFile",'-e',"RESTORE_DATABASE=$TargetDatabase",'ops',$operation)
        }
    }
} finally { Pop-Location }
