# tuxguitar-claude-mcp

MCP-Server, der Claude Code erlaubt, Gitarren-/Bass-Tabs zu beschreiben und als `.gp5`-Datei
fuer TuxGuitar zu schreiben (Phase 1: dateibasiert, kein Live-Zugriff auf eine laufende
TuxGuitar-Instanz — siehe `docs/superpowers/specs/2026-08-22-tuxguitar-claude-mcp-design.md`).

## Setup

### 1. Java-Song-Writer bauen

Voraussetzung: Eclipse Temurin JDK 21 unter
`C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot` (bereits installiert).

```powershell
powershell -ExecutionPolicy Bypass -File song-writer\build.ps1
```

Tests fuer den Song-Writer:

```powershell
powershell -ExecutionPolicy Bypass -File song-writer\test.ps1
```

### 2. MCP-Server bauen

```bash
npm install
npm run build
npm run test
```

### 3. In Claude Code registrieren

Global in `~/.claude.json` unter `mcpServers` eintragen (wie `reaper`):

```json
"tuxguitar": {
  "type": "stdio",
  "command": "node",
  "args": ["C:\\Users\\dgugg\\Music\\Claude-TuxGuitar-Projekte\\tuxguitar-claude-mcp\\dist\\index.js"],
  "env": {}
}
```

## Manueller Integrationstest

1. `tuxguitar_ping` aufrufen — erwartet `"ok"`.
2. `new_song`, `create_track`, `add_measure`, `add_beats`, `save_song` in Folge aufrufen.
3. Die erzeugte `.gp5`-Datei in der echten TuxGuitar-App oeffnen und gegenlesen/gegenhoeren.

## Troubleshooting

- **"Unbekannte track_id" / "Unbekannter measure_index"**: Reihenfolge pruefen — Tracks und
  Takte muessen angelegt sein, bevor `add_beats` sie referenziert.
- **`tuxguitar_ping` schlaegt fehl**: pruefen, ob `song-writer\dist\tuxguitar-song-writer.jar`
  existiert (`build.ps1` erneut ausfuehren) und ob die TuxGuitar-Installation noch unter
  `C:\Program Files\tuxguitar` liegt.
