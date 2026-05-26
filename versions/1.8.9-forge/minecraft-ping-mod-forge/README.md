# SimpleMultiplayerPing Forge 1.8.9 (MVP)
Diese Version ist ein erster Forge-1.8.9-Port zum Testen.
## Enthalten
- Lokaler Ping per `Middle Mouse Button`
- Weltmarker (3D-Kreuz) im World-Render
- Ping-Sound mit Distanz-Daempfung
- Directional Audio (Welt-Sound) plus kleiner UI-Floor
## Build
```powershell
.\gradlew.bat build
```
## Deploy in Lunar
```powershell
.\install-mod.ps1
```
## Hinweis
- Das ist bewusst ein MVP. Party/Relay/WebSocket-Funktionen sind noch nicht portiert.
- Ziel ist ein stabiler 1.8.9-Client-Start mit Ping-Grundfunktion fuer schnelles Testen.
