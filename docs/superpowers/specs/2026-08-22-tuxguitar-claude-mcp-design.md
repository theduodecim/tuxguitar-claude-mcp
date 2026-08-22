# tuxguitar-claude-mcp — Design (Phase 1: dateibasiert)

## Zweck

Ein MCP-Server, der Claude Code erlaubt, Gitarren-/Bass-Tabs für TuxGuitar zu erzeugen und zu bearbeiten — als Notations-Pendant zur bestehenden MIDI-Komposition in Reaper (`reaper-claude-mcp`), aber mit Tab-spezifischen Konzepten (Saite/Bund, Tuning, Palm-Mute, Tremolo-Picking, etc.), die reines MIDI nicht abbildet.

Zielbild ist Live-Steuerung wie bei Reaper (Änderungen sofort in der laufenden TuxGuitar-App sichtbar). TuxGuitar hat aber — anders als Reaper — keine eingebaute Scripting-/Netzwerk-API. Dieses Dokument beschreibt **Phase 1**: das Song-Datenmodell und die dateibasierte `.gp5`-Erzeugung. Phase 2 (Live-Plugin) baut auf demselben Tool-Schema auf und wird separat spezifiziert, sobald Phase 1 sich bewährt hat.

## Architektur (Phase 1)

```
Claude Code
  └─ node dist/index.js               (MCP-Server, stdio-Transport zu Claude)
       └─ hält Song-Zustand in song.json (Projektordner)
       └─ bei save_song:
            spawnt: java -cp "<tuxguitar-install>/lib/tuxguitar-lib.jar;tuxguitar-song-writer.jar" \
                    App song.json output.gp5

tuxguitar-song-writer.jar            (kleines Java-Tool, gegen tuxguitar-lib.jar gebaut)
  └─ liest song.json
  └─ baut TGSong/TGTrack/TGMeasure/TGBeat/TGNote-Objekte (TuxGuitars eigenes Modell)
  └─ schreibt .gp5 über TuxGuitars eigenen GP5-Format-Writer
  └─ (Testing) liest zur Verifikation mit demselben Format-Reader zurück
```

- Kein Socket, kein Netzwerkzugriff — reiner lokaler Prozess-Spawn + Dateisystem.
- `tuxguitar-lib.jar` liefert Song-Modell + GP5-Reader/-Writer bereits fertig (aus der bestehenden TuxGuitar-Installation unter `C:\Program Files\tuxguitar\lib\`) — das Binärformat wird nicht selbst nachgebaut.
- Node-Server: TypeScript, kompiliert nach `dist/index.js`, nutzt `@modelcontextprotocol/sdk` (wie `reaper-claude-mcp`).

### Warum diese Architektur

- TuxGuitar besitzt kein Pendant zu Reapers Scripting-API — die "Fernsteuerung" muss selbst gebaut werden.
- Statt das GP5-Binärformat zu reimplementieren, wird TuxGuitars eigener Writer (in `tuxguitar-lib.jar`) wiederverwendet → garantiert kompatible Dateien, ein Round-Trip-Test (schreiben → mit demselben Reader zurücklesen) reicht als Verifikation.
- Die JSON-Tool-Schemas sind bewusst backend-agnostisch gehalten: Phase 2 (Live-Plugin mit eingebettetem HTTP-Server, `com.sun.net.httpserver`) tauscht nur den Transport (Datei → HTTP-Call ans laufende Plugin), nicht die Tool-Definitionen.

## Datenmodell (`song.json`)

Spiegelt TuxGuitars eigenes Modell: Song → gemeinsame Takt-Header (Taktart, Tempo, Song-weit) → pro Track eigene Takte → Beats (rhythmischer Wert, inkl. Punktierung/Triolen) → Noten (Saite/Bund + Effekt-Flags).

```json
{
  "title": "string",
  "artist": "string",
  "tracks": [
    { "id": "string", "name": "string", "tuning": [40,45,50,55,59,64], "strings": 6 }
  ],
  "measures": [
    { "index": 0, "timeSignature": [4,4], "tempo": 180 }
  ],
  "beats": [
    {
      "trackId": "string",
      "measureIndex": 0,
      "duration": "16th",
      "notes": [
        { "string": 6, "fret": 0, "palmMute": true }
      ]
    }
  ]
}
```

Note-Effekt-Flags: `palmMute`, `tremoloPicking`, `deadNote`, `ghostNote`, `slide`, `hammerOn`, `pullOff`, `bend`, `letRing`, `staccato`, `naturalHarmonic`, `artificialHarmonic`.

## Tool-Umfang (MCP-Tools)

**Song** (`tools/song.ts`)
- `new_song(title?, artist?)`
- `set_song_info(title?, artist?)`
- `load_song(path)` — bestehende `.gp5` einlesen (über denselben Java-Reader) und als `song.json` übernehmen, für iteratives Weiterarbeiten
- `save_song(path)` — aktuellen Stand als `.gp5` schreiben
- `get_song()` — aktueller Stand als JSON (Debugging/Inspektion)

**Tracks** (`tools/tracks.ts`)
- `create_track(name, tuning: number[], strings?)`
- `list_tracks()`
- `set_tuning(track_id, tuning: number[])`

**Measures** (`tools/measures.ts`)
- `add_measure(time_signature: [number, number], tempo?)`
- `set_tempo(measure_index, bpm)`
- `set_time_signature(measure_index, [num, den])`

**Notes** (`tools/notes.ts`)
- `add_beats(track_id, measure_index, beats: [{duration, notes: [{string, fret, ...effectFlags}]}])`
- `clear_measure(track_id, measure_index)`

**Utility** (`tools/utility.ts`)
- `tuxguitar_ping()` — prüft, dass Java + `tuxguitar-song-writer.jar` erreichbar sind (kein voller Roundtrip nötig)

## Fehlerbehandlung

- `tuxguitar-song-writer.jar` validiert vor dem Schreiben: Bund-Nummer vs. Saitenzahl/Tuning, bekannte Dauer-Werte, Takt-Index-Referenzen. Bei Fehler: strukturierte Meldung auf stderr + Exit-Code ≠ 0, kein Absturz.
- MCP-Server übersetzt Exit-Code ≠ 0 in einen MCP-Tool-Error mit der stderr-Meldung.
- Fehlt Java oder die JAR-Pfade (Installation verschoben/deinstalliert): klare Fehlermeldung ("TuxGuitar-Installation/Java nicht gefunden unter ...").
- Grobe clientseitige Validierung (Node) vor dem Spawn: bekannte `track_id`/`measure_index`, damit offensichtliche Fehler nicht erst im Java-Prozess auffallen.

## Setup

1. `tuxguitar-song-writer.jar` einmalig bauen (gegen `C:\Program Files\tuxguitar\lib\tuxguitar-lib.jar`).
2. `npm install && npm run build` im MCP-Server-Projekt.
3. Globale Registrierung in `~/.claude.json` unter `mcpServers` (wie `reaper`):

```json
"tuxguitar": {
  "type": "stdio",
  "command": "node",
  "args": ["C:\\Users\\dgugg\\Music\\Claude-TuxGuitar-Projekte\\tuxguitar-claude-mcp\\dist\\index.js"],
  "env": {}
}
```

## Testing

- **Unit-Tests (Vitest, Node-Seite)**: pro Tool wird geprüft, dass es den `song.json`-Zustand korrekt mutiert bzw. den Java-Prozess mit den richtigen Argumenten aufruft (Prozess-Spawn gemockt).
- **Round-Trip-Test (Java-Seite)**: `.gp5` schreiben, mit demselben `tuxguitar-lib.jar`-Reader zurücklesen, Noten/Tuning/Tempo/Taktarten auf exakte Übereinstimmung prüfen. Ersetzt manuelles Reverse-Engineering des Binärformats.
- **Manueller Check**: eine erzeugte Datei in der echten TuxGuitar-App öffnen und gegenlesen/gegenhören.

## Nicht im Scope (Phase 1)

- Live-Anzeige in einer laufenden TuxGuitar-Instanz (Phase 2: eigenes Plugin mit `com.sun.net.httpserver`-Server, eigene Spec).
- Playback/Audio-Vorschau über MCP.
- Export als PDF/MusicXML (TuxGuitar kann das selbst nach dem Öffnen der `.gp5`).
- Undo/Redo-Semantik über MCP hinaus — `song.json` ist die alleinige Quelle der Wahrheit pro Session, TuxGuitars eigenes Undo greift erst nach dem Öffnen der Datei.
