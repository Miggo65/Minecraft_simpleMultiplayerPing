param(
    [string]$JarPath
)
$ErrorActionPreference = 'Stop'
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
if ([string]::IsNullOrWhiteSpace($JarPath)) {
    $candidate = Get-ChildItem -Path (Join-Path $scriptDir 'build\libs\*.jar') -File |
        Where-Object { $_.Name -notlike '*-sources.jar' } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if (-not $candidate) { throw 'Kein Mod-JAR gefunden. Erst build ausfuehren oder -JarPath angeben.' }
    $JarPath = $candidate.FullName
}
if (-not (Test-Path $JarPath)) { throw "JAR nicht gefunden: $JarPath" }
$profilesRoot = 'C:\Users\mikov\.lunarclient\profiles'
$targets = @()
if (Test-Path $profilesRoot) {
    $targets = Get-ChildItem -Path $profilesRoot -Directory -Recurse -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -ieq 'forge-1.8.9' -and $_.FullName -like '*\mods\forge-1.8.9' } |
        Select-Object -ExpandProperty FullName -Unique
}
if (-not $targets -or $targets.Count -eq 0) {
    $targets = @('C:\Users\mikov\.lunarclient\profiles\vanilla\1.8\mods\forge-1.8.9')
}
foreach ($modsDir in $targets) {
    New-Item -ItemType Directory -Path $modsDir -Force | Out-Null
    Get-ChildItem -Path $modsDir -File -Filter 'simple-multiplayer-ping*.jar' -ErrorAction SilentlyContinue |
        Remove-Item -Force -ErrorAction SilentlyContinue
    Copy-Item -Path $JarPath -Destination $modsDir -Force
    Write-Host "Mod installiert: $JarPath -> $modsDir"
}
Write-Host 'Starte Lunar mit Forge 1.8.9 zum Testen.'
