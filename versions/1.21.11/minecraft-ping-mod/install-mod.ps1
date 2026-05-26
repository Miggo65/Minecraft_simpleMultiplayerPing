param(
    [string]$JarPath
)

$ErrorActionPreference = 'Stop'

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path

if ([string]::IsNullOrWhiteSpace($JarPath)) {
    $candidate = Get-ChildItem -Path (Join-Path $scriptDir 'build\\libs\\*.jar') -File |
        Where-Object { $_ .Name -notlike '*-sources.jar' } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1

    if (-not $candidate) {
        throw "Kein Mod-JAR gefunden. Erst bauen (z.B. gradle build) oder -JarPath angeben."
    }

    $JarPath = $candidate.FullName
}

if (-not (Test-Path $JarPath)) {
    throw "JAR nicht gefunden: $JarPath"
}

$profilesRoot = 'C:\\Users\\mikov\\.lunarclient\\profiles'
$targetModsDirs = @()

if (Test-Path $profilesRoot) {
    $targetModsDirs = Get-ChildItem -Path $profilesRoot -Directory -Recurse -ErrorAction SilentlyContinue |
        Where-Object { $_ .Name -ieq 'fabric-1.21.11' -and $_ .FullName -like '*\\mods\\fabric-1.21.11' } |
        Select-Object -ExpandProperty FullName -Unique
}

# Ensure both common profile targets are covered, even if they do not exist yet.
$defaultTargets = @(
    'C:\\Users\\mikov\\.lunarclient\\profiles\\vanilla\\1.21\\mods\\fabric-1.21.11',
    'C:\\Users\\mikov\\.lunarclient\\profiles\\lunar\\1.21\\mods\\fabric-1.21.11'
)

$targetModsDirs = @($targetModsDirs + $defaultTargets | Select-Object -Unique)

foreach ($modsDir in $targetModsDirs) {
    New-Item -ItemType Directory -Path $modsDir -Force | Out-Null
    Get-ChildItem -Path $modsDir -File -Filter 'simple-multiplayer-ping*.jar' -ErrorAction SilentlyContinue |
        Remove-Item -Force -ErrorAction SilentlyContinue
    Copy-Item -Path $JarPath -Destination $modsDir -Force
    Write-Host "Mod installiert: $JarPath -> $modsDir"
}

Write-Host "Starte Minecraft mit Fabric Loader 1.21.11 + Fabric API."
