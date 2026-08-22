# tuxguitar-claude-mcp (Phase 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ein MCP-Server, mit dem Claude Code Gitarren-/Bass-Tabs (Tracks, Takte, Noten mit Tab-Effekten wie Palm-Mute/Tremolo-Picking) beschreibt und als `.gp5`-Datei schreibt, die TuxGuitar öffnen kann.

**Architektur:** Ein Node/TypeScript-MCP-Server hält den Song-Zustand im Speicher (`song-state.ts`) und mutiert ihn über MCP-Tools. Bei `save_song` wird der Zustand als JSON an ein kleines Java-Kommandozeilentool (`song-writer`) übergeben, das mit TuxGuitars eigenem Song-Modell (`tuxguitar-lib.jar`) und GP5-Writer (`tuxguitar-gtp.jar`, Plugin-JAR aus der bestehenden Installation) eine echte `.gp5`-Datei schreibt. Kein Socket, keine Live-Verbindung zu einer laufenden TuxGuitar-Instanz (das ist Phase 2, separat spezifiziert).

**Tech Stack:** TypeScript (Node 24, `@modelcontextprotocol/sdk`, `zod`, `vitest`), Java 21 (nur JDK-Klassen, keine Fremdbibliotheken, kein Maven — reines `javac`/`jar` via PowerShell-Skripte), TuxGuitars eigene `tuxguitar-lib.jar`/`tuxguitar-gtp.jar` als Klassenpfad-Abhängigkeit (nicht kopiert, direkt aus der Installation referenziert).

**Spec:** `docs/superpowers/specs/2026-08-22-tuxguitar-claude-mcp-design.md`

## Global Constraints

- Java-Build: Eclipse Temurin JDK 21 unter `C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot` (bereits installiert). Kein Maven, keine Fremd-JARs — nur JDK-Bordmittel (`javac`, `jar`) plus die beiden TuxGuitar-JARs als Klassenpfad.
- Java-Laufzeit (Ausführung des fertigen Tools): TuxGuitars eigene gebündelte JRE unter `C:\Program Files\tuxguitar\jre\bin\java.exe` (OpenJDK 21, exakt kompatibel zur Build-Bytecode-Version) — Endnutzer brauchen zur Laufzeit kein separates JDK.
- TuxGuitar-Installationspfad ist fix: `C:\Program Files\tuxguitar`. Referenzierte JARs: `lib\tuxguitar-lib.jar` (Song-Modell, Manager-Klassen), `share\plugins\tuxguitar-gtp.jar` (GP5-Reader/-Writer) und `lib\tuxguitar-gm-utils.jar` (wird intern von `GP5OutputStream`/`GTPOutputStream` für `GMChannelRouter` benötigt — ohne dieses dritte JAR auf dem **Laufzeit**-Klassenpfad schlägt jeder Schreibvorgang mit `NoClassDefFoundError` fehl; beim reinen Kompilieren mit `javac` wird es nicht gebraucht). Erkenntnis aus Task 3 (Ruling im Ledger).
- Node/TypeScript-Stack exakt wie `reaper-claude-mcp`: `@modelcontextprotocol/sdk` `^1.12.0`, `zod` `^3.23.8`, `typescript` `^5.7.2`, `vitest` `^2.1.8`, `@types/node` `^22.10.0`, ESM (`"type": "module"`), `tsconfig` mit `module`/`moduleResolution: NodeNext`.
- MCP-Tool-Beschreibungen und Fehlermeldungen auf Deutsch (wie bei `reaper-claude-mcp`); Bezeichner/Kommentare im Code auf Englisch.
- Projektwurzel: `C:\Users\dgugg\Music\Claude-TuxGuitar-Projekte\tuxguitar-claude-mcp\` (Git-Repo-Root ist `C:\Users\dgugg\Music\Claude-TuxGuitar-Projekte\`, bereits initialisiert).
- Song-Zustand ist pro laufendem MCP-Server-Prozess ein einzelner In-Memory-Singleton (kein Multi-Song/Session-Handling) — `save_song` baut bei jedem Aufruf den gesamten `TGSong` frisch aus dem aktuellen Zustand auf.
- Reale TuxGuitar-API-Signaturen (per `javap` gegen die installierten JARs verifiziert, keine Vermutungen): siehe Klassen-/Methodenreferenzen in den Tasks unten.

---

## Datei-Übersicht

```
tuxguitar-claude-mcp/
  package.json, tsconfig.json, vitest.config.ts, .gitignore, README.md
  src/
    song-state.ts
    bridge-client.ts
    mcp-result.ts
    index.ts
    tools/
      song.ts
      tracks.ts
      measures.ts
      notes.ts
      utility.ts
  tests/
    song-state.test.ts
    bridge-client.test.ts
    tools/
      song.test.ts
      tracks.test.ts
      measures.test.ts
      notes.test.ts
      utility.test.ts
  song-writer/
    build.ps1
    test.ps1
    src/app/tuxguitarmcp/writer/
      Json.java
      SongBuilder.java
      Main.java
    test/app/tuxguitarmcp/writer/
      JsonTest.java
      RoundTripTest.java
```

---

### Task 1: TypeScript-Projekt-Grundgerüst

**Files:**
- Create: `package.json`
- Create: `tsconfig.json`
- Create: `vitest.config.ts`
- Create: `.gitignore`
- Create: `src/index.ts`

**Interfaces:**
- Produces: ein lauffähiger (werkzeugloser) MCP-Server-Einstiegspunkt `src/index.ts`, den spätere Tasks um Tools erweitern.

- [ ] **Step 1: `package.json` anlegen**

```json
{
  "name": "tuxguitar-claude-mcp",
  "version": "0.1.0",
  "private": true,
  "type": "module",
  "main": "dist/index.js",
  "scripts": {
    "build": "tsc",
    "test": "vitest run"
  },
  "dependencies": {
    "@modelcontextprotocol/sdk": "^1.12.0",
    "zod": "^3.23.8"
  },
  "devDependencies": {
    "@types/node": "^22.10.0",
    "typescript": "^5.7.2",
    "vitest": "^2.1.8"
  }
}
```

- [ ] **Step 2: `tsconfig.json` anlegen**

```json
{
  "compilerOptions": {
    "target": "ES2022",
    "module": "NodeNext",
    "moduleResolution": "NodeNext",
    "outDir": "dist",
    "rootDir": "src",
    "strict": true,
    "esModuleInterop": true,
    "skipLibCheck": true,
    "declaration": false
  },
  "include": ["src/**/*.ts"]
}
```

- [ ] **Step 3: `vitest.config.ts` anlegen**

```ts
import { defineConfig } from "vitest/config";

export default defineConfig({
  test: {
    environment: "node",
  },
});
```

- [ ] **Step 4: `.gitignore` anlegen**

```
node_modules/
dist/
song-writer/classes/
song-writer/test-classes/
song-writer/dist/
```

- [ ] **Step 5: `src/index.ts` (Minimalversion ohne Tools) anlegen**

```ts
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";

const server = new McpServer({ name: "tuxguitar-claude-mcp", version: "0.1.0" });

async function main(): Promise<void> {
  const transport = new StdioServerTransport();
  await server.connect(transport);
}

main().catch((err) => {
  console.error("tuxguitar-claude-mcp failed to start:", err);
  process.exit(1);
});
```

- [ ] **Step 6: Abhängigkeiten installieren und bauen**

Run: `npm install && npm run build`
Expected: `dist/index.js` wird erzeugt, keine Fehler.

- [ ] **Step 7: Commit**

```bash
git add package.json tsconfig.json vitest.config.ts .gitignore src/index.ts package-lock.json
git commit -m "chore: scaffold tuxguitar-claude-mcp TypeScript project"
```

---

### Task 2: Minimaler JSON-Parser für Java (`song-writer`)

Kein JSON gehört zum JDK-Standard; da wir ohne Maven/Fremdbibliotheken arbeiten (Global Constraints), schreiben wir einen kleinen, vollständigen rekursiven JSON-Parser.

**Files:**
- Create: `song-writer/src/app/tuxguitarmcp/writer/Json.java`
- Test: `song-writer/test/app/tuxguitarmcp/writer/JsonTest.java`

**Interfaces:**
- Produces: `Json.parse(String text): Object` — gibt `Map<String,Object>` (Objekte, `LinkedHashMap`), `List<Object>` (Arrays), `String`, `Double` (Zahlen), `Boolean` oder `null` zurück. Wird von `SongBuilder` (Task 3) konsumiert.

- [ ] **Step 1: Testverzeichnis anlegen und `JsonTest.java` schreiben**

```java
package app.tuxguitarmcp.writer;

import java.util.List;
import java.util.Map;

public final class JsonTest {
    private static int failures = 0;

    public static void main(String[] args) {
        testPrimitives();
        testNestedStructure();
        if (failures > 0) {
            System.err.println(failures + " Pruefung(en) fehlgeschlagen.");
            System.exit(1);
        }
        System.out.println("Alle Pruefungen erfolgreich.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            System.err.println("FEHLER: " + message);
            failures++;
        }
    }

    private static void testPrimitives() {
        check(Json.parse("\"hallo\"").equals("hallo"), "String falsch geparst");
        check(Json.parse("42").equals(42.0), "Ganzzahl falsch geparst");
        check(Json.parse("-3.5").equals(-3.5), "Dezimalzahl falsch geparst");
        check(Boolean.TRUE.equals(Json.parse("true")), "true falsch geparst");
        check(Boolean.FALSE.equals(Json.parse("false")), "false falsch geparst");
        check(Json.parse("null") == null, "null falsch geparst");
    }

    @SuppressWarnings("unchecked")
    private static void testNestedStructure() {
        String json = "{\"title\":\"Test\",\"tags\":[1,2,3],\"nested\":{\"a\":true}}";
        Map<String, Object> result = (Map<String, Object>) Json.parse(json);
        check("Test".equals(result.get("title")), "Verschachtelter String falsch");
        List<Object> tags = (List<Object>) result.get("tags");
        check(tags.size() == 3, "Array-Groesse falsch: " + tags.size());
        check(tags.get(0).equals(1.0), "Array-Element falsch");
        Map<String, Object> nested = (Map<String, Object>) result.get("nested");
        check(Boolean.TRUE.equals(nested.get("a")), "Verschachteltes Objekt falsch");
    }
}
```

- [ ] **Step 2: Kompilieren, um sicherzustellen, dass es (mangels `Json`-Klasse) fehlschlägt**

Run:
```powershell
& "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot\bin\javac.exe" -d song-writer\classes song-writer\test\app\tuxguitarmcp\writer\JsonTest.java
```
Expected: FAIL — `cannot find symbol: class Json`

- [ ] **Step 3: `Json.java` implementieren**

```java
package app.tuxguitarmcp.writer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Json {
    private final String text;
    private int pos;

    private Json(String text) {
        this.text = text;
        this.pos = 0;
    }

    public static Object parse(String text) {
        Json parser = new Json(text);
        parser.skipWhitespace();
        Object value = parser.parseValue();
        parser.skipWhitespace();
        if (parser.pos != parser.text.length()) {
            throw new IllegalArgumentException("Unerwartete Zeichen nach Position " + parser.pos);
        }
        return value;
    }

    private Object parseValue() {
        char c = peek();
        switch (c) {
            case '{': return parseObject();
            case '[': return parseArray();
            case '"': return parseString();
            case 't': expect("true"); return Boolean.TRUE;
            case 'f': expect("false"); return Boolean.FALSE;
            case 'n': expect("null"); return null;
            default: return parseNumber();
        }
    }

    private Map<String, Object> parseObject() {
        Map<String, Object> result = new LinkedHashMap<>();
        pos++;
        skipWhitespace();
        if (peek() == '}') {
            pos++;
            return result;
        }
        while (true) {
            skipWhitespace();
            String key = parseString();
            skipWhitespace();
            if (peek() != ':') {
                throw new IllegalArgumentException("Erwartet ':' bei Position " + pos);
            }
            pos++;
            skipWhitespace();
            Object value = parseValue();
            result.put(key, value);
            skipWhitespace();
            char c = peek();
            if (c == ',') {
                pos++;
                continue;
            }
            if (c == '}') {
                pos++;
                break;
            }
            throw new IllegalArgumentException("Erwartet ',' oder '}' bei Position " + pos);
        }
        return result;
    }

    private List<Object> parseArray() {
        List<Object> result = new ArrayList<>();
        pos++;
        skipWhitespace();
        if (peek() == ']') {
            pos++;
            return result;
        }
        while (true) {
            skipWhitespace();
            result.add(parseValue());
            skipWhitespace();
            char c = peek();
            if (c == ',') {
                pos++;
                continue;
            }
            if (c == ']') {
                pos++;
                break;
            }
            throw new IllegalArgumentException("Erwartet ',' oder ']' bei Position " + pos);
        }
        return result;
    }

    private String parseString() {
        if (peek() != '"') {
            throw new IllegalArgumentException("Erwartet '\"' bei Position " + pos);
        }
        pos++;
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = text.charAt(pos++);
            if (c == '"') {
                break;
            }
            if (c == '\\') {
                char escape = text.charAt(pos++);
                switch (escape) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        String hex = text.substring(pos, pos + 4);
                        sb.append((char) Integer.parseInt(hex, 16));
                        pos += 4;
                        break;
                    default:
                        throw new IllegalArgumentException("Unbekanntes Escape '\\" + escape + "' bei Position " + pos);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private Double parseNumber() {
        int start = pos;
        if (peek() == '-') {
            pos++;
        }
        while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
            pos++;
        }
        if (pos < text.length() && text.charAt(pos) == '.') {
            pos++;
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
                pos++;
            }
        }
        if (pos < text.length() && (text.charAt(pos) == 'e' || text.charAt(pos) == 'E')) {
            pos++;
            if (pos < text.length() && (text.charAt(pos) == '+' || text.charAt(pos) == '-')) {
                pos++;
            }
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
                pos++;
            }
        }
        if (pos == start) {
            throw new IllegalArgumentException("Ungueltige Zahl bei Position " + pos);
        }
        return Double.parseDouble(text.substring(start, pos));
    }

    private void expect(String literal) {
        if (!text.startsWith(literal, pos)) {
            throw new IllegalArgumentException("Erwartet '" + literal + "' bei Position " + pos);
        }
        pos += literal.length();
    }

    private char peek() {
        if (pos >= text.length()) {
            throw new IllegalArgumentException("Unerwartetes Ende der Eingabe");
        }
        return text.charAt(pos);
    }

    private void skipWhitespace() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }
}
```

- [ ] **Step 4: Kompilieren und Test ausführen**

Run:
```powershell
$jdk = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot\bin"
& "$jdk\javac.exe" -d song-writer\classes song-writer\src\app\tuxguitarmcp\writer\Json.java song-writer\test\app\tuxguitarmcp\writer\JsonTest.java
& "$jdk\java.exe" -cp song-writer\classes app.tuxguitarmcp.writer.JsonTest
```
Expected: `Alle Pruefungen erfolgreich.`, Exit-Code 0.

- [ ] **Step 5: Commit**

```bash
git add song-writer/src/app/tuxguitarmcp/writer/Json.java song-writer/test/app/tuxguitarmcp/writer/JsonTest.java
git commit -m "feat(song-writer): add minimal JSON parser"
```

---

### Task 3: `SongBuilder` — Song/Track/Takt-Struktur + Round-Trip-Test

Baut aus dem geparsten JSON ein echtes `TGSong`-Objekt über TuxGuitars eigene Manager-Klassen. Diese Task deckt Titel/Interpret, Tracks (Name + Tuning) und Takte (Taktart + Tempo) ab — noch ohne Noten (Task 4).

Verifizierte APIs (per `javap` gegen `tuxguitar-lib.jar`/`tuxguitar-gtp.jar`):
- `app.tuxguitar.song.factory.TGFactory` — `newDuration()`, `newTimeSignature()`, `newTempo()`
- `app.tuxguitar.song.managers.TGSongManager(TGFactory)` — `newSong()`, `addTrack(TGSong)`, `addNewMeasure(TGSong, int)`, `getMeasureHeader(TGSong, int)`, `getMeasureManager()`, `newString(TGFactory, int number, int value)` (static)
- `app.tuxguitar.song.models.TGDuration` — Konstanten `WHOLE=1, HALF=2, QUARTER=4, EIGHTH=8, SIXTEENTH=16, THIRTY_SECOND=32, SIXTY_FOURTH=64`
- `app.tuxguitar.io.gtp.GP5OutputStream(GTPSettings)` implementiert `write(TGSongWriterHandle)` (von `TGSongWriter`); `app.tuxguitar.io.gtp.GP5InputStream(GTPSettings)` implementiert `read(TGSongReaderHandle)` (von `TGSongReader`) — Ergebnis über `handle.getSong()` nach dem Aufruf.
- `app.tuxguitar.io.base.TGSongWriterHandle`/`TGSongReaderHandle` (beide erben von `TGSongPersistenceHandle`) — `setFactory`, `setSong`/`getSong`, `setOutputStream`/`setInputStream`.

**Files:**
- Create: `song-writer/src/app/tuxguitarmcp/writer/SongBuilder.java`
- Test: `song-writer/test.ps1`
- Test: `song-writer/test/app/tuxguitarmcp/writer/RoundTripTest.java`

**Interfaces:**
- Consumes: `Json.parse` (Task 2).
- Produces: `SongBuilder.build(TGFactory factory, Map<String,Object> songJson): TGSong` — konsumiert von `Main.java` (Task 5) und `RoundTripTest.java` (diese Task, erweitert in Task 4).

- [ ] **Step 1: `song-writer/test.ps1` anlegen (kompiliert + startet beide Java-Testklassen)**

```powershell
$ErrorActionPreference = "Stop"

$jdkBin = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot\bin"
$tuxguitarLib = "C:\Program Files\tuxguitar\lib\tuxguitar-lib.jar"
$tuxguitarGtp = "C:\Program Files\tuxguitar\share\plugins\tuxguitar-gtp.jar"

$root = $PSScriptRoot
$classesDir = Join-Path $root "classes"
$testClassesDir = Join-Path $root "test-classes"

New-Item -ItemType Directory -Force -Path $classesDir | Out-Null
New-Item -ItemType Directory -Force -Path $testClassesDir | Out-Null

$mainSources = Get-ChildItem -Path (Join-Path $root "src") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
$testSources = Get-ChildItem -Path (Join-Path $root "test") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }

& "$jdkBin\javac.exe" -cp "$tuxguitarLib;$tuxguitarGtp" -d $classesDir @mainSources
if ($LASTEXITCODE -ne 0) { throw "javac (src) fehlgeschlagen" }

& "$jdkBin\javac.exe" -cp "$tuxguitarLib;$tuxguitarGtp;$classesDir" -d $testClassesDir @testSources
if ($LASTEXITCODE -ne 0) { throw "javac (test) fehlgeschlagen" }

& "$jdkBin\java.exe" -cp "$tuxguitarLib;$tuxguitarGtp;$classesDir;$testClassesDir" app.tuxguitarmcp.writer.JsonTest
if ($LASTEXITCODE -ne 0) { throw "JsonTest fehlgeschlagen" }

& "$jdkBin\java.exe" -cp "$tuxguitarLib;$tuxguitarGtp;$classesDir;$testClassesDir" app.tuxguitarmcp.writer.RoundTripTest
if ($LASTEXITCODE -ne 0) { throw "RoundTripTest fehlgeschlagen" }

Write-Output "Alle Java-Tests erfolgreich."
```

- [ ] **Step 2: `RoundTripTest.java` mit Struktur-Test schreiben**

```java
package app.tuxguitarmcp.writer;

import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.gtp.GP5InputStream;
import app.tuxguitar.io.gtp.GP5OutputStream;
import app.tuxguitar.io.gtp.GTPSettings;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Map;

public final class RoundTripTest {
    private static int failures = 0;

    public static void main(String[] args) throws Exception {
        testStructure();
        if (failures > 0) {
            System.err.println(failures + " Pruefung(en) fehlgeschlagen.");
            System.exit(1);
        }
        System.out.println("Alle Pruefungen erfolgreich.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            System.err.println("FEHLER: " + message);
            failures++;
        }
    }

    private static TGSong roundTrip(TGFactory writeFactory, TGSong song, TGFactory readFactory) throws Exception {
        File tmp = File.createTempFile("tuxguitar-roundtrip", ".gp5");
        tmp.deleteOnExit();
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            TGSongWriterHandle writeHandle = new TGSongWriterHandle();
            writeHandle.setFactory(writeFactory);
            writeHandle.setSong(song);
            writeHandle.setOutputStream(out);
            new GP5OutputStream(new GTPSettings()).write(writeHandle);
        }
        try (FileInputStream in = new FileInputStream(tmp)) {
            TGSongReaderHandle readHandle = new TGSongReaderHandle();
            readHandle.setFactory(readFactory);
            readHandle.setInputStream(in);
            new GP5InputStream(new GTPSettings()).read(readHandle);
            return readHandle.getSong();
        }
    }

    @SuppressWarnings("unchecked")
    private static void testStructure() throws Exception {
        String json = "{" +
            "\"title\":\"Test Song\",\"artist\":\"Claude\"," +
            "\"tracks\":[{\"id\":\"t1\",\"name\":\"Guitar\",\"tuning\":[64,59,55,50,45,40]}]," +
            "\"measures\":[{\"index\":0,\"timeSignature\":[4,4],\"tempo\":180}]," +
            "\"beats\":[]" +
            "}";
        TGFactory factory = new TGFactory();
        TGSong song = SongBuilder.build(factory, (Map<String, Object>) Json.parse(json));

        TGFactory readFactory = new TGFactory();
        TGSong readBack = roundTrip(factory, song, readFactory);

        check("Test Song".equals(readBack.getName()), "Songname nicht erhalten: " + readBack.getName());
        check("Claude".equals(readBack.getArtist()), "Interpret nicht erhalten: " + readBack.getArtist());
        check(readBack.countTracks() == 1, "Erwartet 1 Track, war " + readBack.countTracks());

        TGTrack track = readBack.getTrack(0);
        check("Guitar".equals(track.getName()), "Trackname nicht erhalten: " + track.getName());
        check(track.stringCount() == 6, "Erwartet 6 Saiten, war " + track.stringCount());
        check(track.getString(1).getValue() == 64, "Saite 1 falsch gestimmt: " + track.getString(1).getValue());
        check(track.getString(6).getValue() == 40, "Saite 6 falsch gestimmt: " + track.getString(6).getValue());

        check(readBack.countMeasureHeaders() == 1, "Erwartet 1 Takt, war " + readBack.countMeasureHeaders());
        TGMeasureHeader header = readBack.getMeasureHeader(0);
        check(header.getTimeSignature().getNumerator() == 4, "Taktart-Zaehler falsch: " + header.getTimeSignature().getNumerator());
        check(header.getTimeSignature().getDenominator().getValue() == 4, "Taktart-Nenner falsch");
        check(header.getTempo().getQuarterValue() == 180, "Tempo falsch: " + header.getTempo().getQuarterValue());
    }
}
```

- [ ] **Step 3: `test.ps1` ausführen, um Fehlschlag zu bestätigen (fehlende `SongBuilder`-Klasse)**

Run: `powershell -ExecutionPolicy Bypass -File song-writer\test.ps1`
Expected: FAIL — `cannot find symbol: class SongBuilder`

- [ ] **Step 4: `SongBuilder.java` implementieren (Struktur-Teil; Noten folgen in Task 4)**

```java
package app.tuxguitarmcp.writer;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGTempo;
import app.tuxguitar.song.models.TGTimeSignature;
import app.tuxguitar.song.models.TGTrack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class SongBuilder {
    private SongBuilder() {
    }

    @SuppressWarnings("unchecked")
    public static TGSong build(TGFactory factory, Map<String, Object> songJson) {
        TGSongManager songManager = new TGSongManager(factory);
        TGSong song = songManager.newSong();
        song.setName((String) songJson.getOrDefault("title", ""));
        song.setArtist((String) songJson.getOrDefault("artist", ""));

        List<Object> tracksJson = (List<Object>) songJson.getOrDefault("tracks", List.of());
        for (Object trackObj : tracksJson) {
            buildTrack(factory, songManager, song, (Map<String, Object>) trackObj);
        }

        List<Object> measuresJson = (List<Object>) songJson.getOrDefault("measures", List.of());
        for (int i = 0; i < measuresJson.size(); i++) {
            buildMeasure(factory, songManager, song, i, (Map<String, Object>) measuresJson.get(i));
        }

        List<Object> beatsJson = (List<Object>) songJson.getOrDefault("beats", List.of());
        NoteBuilder.applyBeats(factory, songManager, song, beatsJson);

        return song;
    }

    private static void buildTrack(TGFactory factory, TGSongManager songManager, TGSong song, Map<String, Object> trackJson) {
        TGTrack track = songManager.addTrack(song);
        track.setName((String) trackJson.get("name"));

        List<Object> tuning = (List<Object>) trackJson.get("tuning");
        List<TGString> strings = new ArrayList<>();
        for (int i = 0; i < tuning.size(); i++) {
            int pitch = ((Double) tuning.get(i)).intValue();
            strings.add(TGSongManager.newString(factory, i + 1, pitch));
        }
        track.setStrings(strings);
    }

    @SuppressWarnings("unchecked")
    private static void buildMeasure(TGFactory factory, TGSongManager songManager, TGSong song, int index, Map<String, Object> measureJson) {
        songManager.addNewMeasure(song, index);
        TGMeasureHeader header = songManager.getMeasureHeader(song, index);

        List<Object> timeSignature = (List<Object>) measureJson.get("timeSignature");
        int numerator = ((Double) timeSignature.get(0)).intValue();
        int denominator = ((Double) timeSignature.get(1)).intValue();

        TGTimeSignature signature = factory.newTimeSignature();
        signature.setNumerator(numerator);
        TGDuration denom = factory.newDuration();
        denom.setValue(denominator);
        signature.setDenominator(denom);
        header.setTimeSignature(signature);

        Object tempo = measureJson.get("tempo");
        if (tempo instanceof Double) {
            TGTempo tgTempo = factory.newTempo();
            tgTempo.setQuarterValue(((Double) tempo).intValue());
            header.setTempo(tgTempo);
        }
    }
}
```

- [ ] **Step 5: Leere `NoteBuilder`-Hilfsklasse anlegen (wird in Task 4 gefüllt)**

```java
package app.tuxguitarmcp.writer;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGSong;

import java.util.List;

final class NoteBuilder {
    private NoteBuilder() {
    }

    static void applyBeats(TGFactory factory, TGSongManager songManager, TGSong song, List<Object> beatsJson) {
        // Wird in Task 4 implementiert.
    }
}
```

- [ ] **Step 6: `test.ps1` erneut ausführen**

Run: `powershell -ExecutionPolicy Bypass -File song-writer\test.ps1`
Expected: `Alle Java-Tests erfolgreich.`, Exit-Code 0.

- [ ] **Step 7: Commit**

```bash
git add song-writer/src/app/tuxguitarmcp/writer/SongBuilder.java song-writer/src/app/tuxguitarmcp/writer/NoteBuilder.java song-writer/test/app/tuxguitarmcp/writer/RoundTripTest.java song-writer/test.ps1
git commit -m "feat(song-writer): build song/track/measure structure via TuxGuitar's own model"
```

---

### Task 4: Noten, Beats und Tab-Effekte

Erweitert `NoteBuilder` um das Platzieren von Noten (mit Saite/Bund, Akkorden im selben Beat) und die Effekt-Flags, die für Black-Metal-Gitarre/Bass relevant sind.

Verifizierte APIs:
- `app.tuxguitar.song.managers.TGMeasureManager` — `addNote(TGMeasure, long start, TGNote, TGDuration, int voice)`, `addNote(TGBeat, TGNote, TGDuration, int voice)`, `getBeat(TGMeasure, long start)`, `autoCompleteSilences(TGMeasure)`, `setPalmMute`, `setDeadNote`, `setGhostNote`, `setSlideNote`, `setHammerNote`, `setLetRing`, `setStaccato`, `setTremoloPicking(TGNote, TGEffectTremoloPicking)`, `setHarmonicNote(TGNote, TGEffectHarmonic)`, `setBendNote(TGNote, TGEffectBend)`.
- `app.tuxguitar.song.models.TGDuration.getTime(): long` (Ticklänge, `QUARTER_TIME = 960`).
- `app.tuxguitar.song.models.effects.TGEffectHarmonic` — Konstanten `TYPE_NATURAL=1`, `TYPE_ARTIFICIAL=2`.
- `app.tuxguitar.song.models.effects.TGEffectBend` — `addPoint(int position, int value)`, Konstanten `SEMITONE_LENGTH=1`, `MAX_POSITION_LENGTH=12`.
- Note: TuxGuitars Modell kennt nur ein einziges `hammer`-Flag (`TGNoteEffect.setHammer(boolean)`) für Hammer-on **und** Pull-off — kein separates Paar.

**Files:**
- Modify: `song-writer/src/app/tuxguitarmcp/writer/NoteBuilder.java`
- Modify: `song-writer/src/app/tuxguitarmcp/writer/SongBuilder.java`
- Modify: `song-writer/test/app/tuxguitarmcp/writer/RoundTripTest.java`

**Interfaces:**
- Consumes: `TGSongManager`, `TGFactory` (aus `SongBuilder.build`).
- Produces: `NoteBuilder.applyBeats(...)` bleibt intern zu `SongBuilder` — keine neuen öffentlichen Schnittstellen für andere Tasks.

Beat-JSON-Form (aus dem Song-Zustand, siehe Task 6): `{ "trackId": "t1", "measureIndex": 0, "duration": "16th", "dotted": false, "notes": [{ "string": 6, "fret": 0, "palmMute": true, ... }] }`.

- [ ] **Step 1: `RoundTripTest.java` um Noten-/Effekt-Test erweitern**

```java
    public static void main(String[] args) throws Exception {
        testStructure();
        testNotesAndEffects();
        if (failures > 0) {
            System.err.println(failures + " Pruefung(en) fehlgeschlagen.");
            System.exit(1);
        }
        System.out.println("Alle Pruefungen erfolgreich.");
    }
```

Neue Methode in derselben Datei ergänzen:

```java
    @SuppressWarnings("unchecked")
    private static void testNotesAndEffects() throws Exception {
        String json = "{" +
            "\"title\":\"Riff\",\"artist\":\"\"," +
            "\"tracks\":[{\"id\":\"t1\",\"name\":\"Guitar\",\"tuning\":[64,59,55,50,45,40]}]," +
            "\"measures\":[{\"index\":0,\"timeSignature\":[4,4],\"tempo\":180}]," +
            "\"beats\":[" +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"16th\",\"notes\":[{\"string\":6,\"fret\":0,\"palmMute\":true}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"16th\",\"notes\":[{\"string\":6,\"fret\":0,\"deadNote\":true}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":3,\"tremoloPicking\":true},{\"string\":5,\"fret\":5}]}" +
            "]}";
        TGFactory factory = new TGFactory();
        TGSong song = SongBuilder.build(factory, (Map<String, Object>) Json.parse(json));
        TGFactory readFactory = new TGFactory();
        TGSong readBack = roundTrip(factory, song, readFactory);

        TGTrack track = readBack.getTrack(0);
        app.tuxguitar.song.models.TGMeasure measure = track.getMeasure(0);
        check(measure.countBeats() == 3, "Erwartet 3 Beats, war " + measure.countBeats());

        app.tuxguitar.song.models.TGBeat beat1 = measure.getBeat(0);
        app.tuxguitar.song.models.TGNote note1 = beat1.getVoice(0).getNote(0);
        check(note1.getString() == 6 && note1.getValue() == 0, "Note 1 falsch: string=" + note1.getString() + " value=" + note1.getValue());
        check(note1.getEffect().isPalmMute(), "Palm-Mute nicht erhalten");

        app.tuxguitar.song.models.TGBeat beat2 = measure.getBeat(1);
        app.tuxguitar.song.models.TGNote note2 = beat2.getVoice(0).getNote(0);
        check(note2.getEffect().isDeadNote(), "Dead-Note nicht erhalten");

        app.tuxguitar.song.models.TGBeat beat3 = measure.getBeat(2);
        check(beat3.getVoice(0).countNotes() == 2, "Erwartet 2 Noten im Akkord-Beat, war " + beat3.getVoice(0).countNotes());
        check(beat3.getVoice(0).getNote(0).getEffect().isTremoloPicking(), "Tremolo-Picking nicht erhalten");
    }
```

- [ ] **Step 2: `test.ps1` ausführen, um Fehlschlag zu bestätigen**

Run: `powershell -ExecutionPolicy Bypass -File song-writer\test.ps1`
Expected: FAIL (Assertion-Fehler in `testNotesAndEffects`, z. B. `Erwartet 3 Beats, war 0`), da `NoteBuilder.applyBeats` noch leer ist.

- [ ] **Step 3: `NoteBuilder.java` vollständig implementieren**

```java
package app.tuxguitarmcp.writer;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGMeasureManager;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;
import app.tuxguitar.song.models.effects.TGEffectTremoloPicking;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class NoteBuilder {
    private NoteBuilder() {
    }

    // Track-JSON-IDs (z. B. "t1") liegen nicht im TGTrack-Modell selbst; SongBuilder.build
    // sammelt die Zuordnung id -> TGTrack beim Anlegen der Tracks und uebergibt sie hier durch.
    static void applyBeats(TGFactory factory, TGSongManager songManager, TGSong song, List<Object> beatsJson, Map<String, TGTrack> tracksById) {
        TGMeasureManager measureManager = songManager.getMeasureManager();
        Map<String, Long> tickCursor = new HashMap<>();

        for (Object beatObj : beatsJson) {
            @SuppressWarnings("unchecked")
            Map<String, Object> beatJson = (Map<String, Object>) beatObj;
            String trackId = (String) beatJson.get("trackId");
            int measureIndex = ((Double) beatJson.get("measureIndex")).intValue();
            String cursorKey = trackId + "#" + measureIndex;
            long tick = tickCursor.getOrDefault(cursorKey, 0L);

            TGTrack track = tracksById.get(trackId);
            TGMeasure measure = track.getMeasure(measureIndex);

            TGDuration duration = factory.newDuration();
            duration.setValue(durationValue((String) beatJson.get("duration")));
            duration.setDotted(Boolean.TRUE.equals(beatJson.get("dotted")));

            @SuppressWarnings("unchecked")
            List<Object> notesJson = (List<Object>) beatJson.get("notes");
            TGBeat beat = null;
            boolean first = true;
            for (Object noteObj : notesJson) {
                @SuppressWarnings("unchecked")
                Map<String, Object> noteJson = (Map<String, Object>) noteObj;
                TGNote note = factory.newNote();
                note.setString(((Double) noteJson.get("string")).intValue());
                note.setValue(((Double) noteJson.get("fret")).intValue());

                if (first) {
                    measureManager.addNote(measure, tick, note, duration, 0);
                    beat = measureManager.getBeat(measure, tick);
                    first = false;
                } else {
                    measureManager.addNote(beat, note, duration, 0);
                }
                applyEffects(factory, measureManager, note, noteJson);
            }

            tick += duration.getTime();
            tickCursor.put(cursorKey, tick);
        }

        for (TGTrack track : tracksById.values()) {
            var it = track.getMeasures();
            while (it.hasNext()) {
                measureManager.autoCompleteSilences(it.next());
            }
        }
    }

    private static void applyEffects(TGFactory factory, TGMeasureManager measureManager, TGNote note, Map<String, Object> noteJson) {
        if (Boolean.TRUE.equals(noteJson.get("palmMute"))) {
            measureManager.setPalmMute(note, true);
        }
        if (Boolean.TRUE.equals(noteJson.get("deadNote"))) {
            measureManager.setDeadNote(note, true);
        }
        if (Boolean.TRUE.equals(noteJson.get("ghostNote"))) {
            measureManager.setGhostNote(note, true);
        }
        if (Boolean.TRUE.equals(noteJson.get("slide"))) {
            measureManager.setSlideNote(note, true);
        }
        if (Boolean.TRUE.equals(noteJson.get("hammer"))) {
            measureManager.setHammerNote(note, true);
        }
        if (Boolean.TRUE.equals(noteJson.get("letRing"))) {
            measureManager.setLetRing(note, true);
        }
        if (Boolean.TRUE.equals(noteJson.get("staccato"))) {
            measureManager.setStaccato(note, true);
        }
        if (Boolean.TRUE.equals(noteJson.get("tremoloPicking"))) {
            TGEffectTremoloPicking tremoloPicking = factory.newEffectTremoloPicking();
            TGDuration tremoloDuration = factory.newDuration();
            tremoloDuration.setValue(TGDuration.SIXTEENTH);
            tremoloPicking.setDuration(tremoloDuration);
            measureManager.setTremoloPicking(note, tremoloPicking);
        }
        Object harmonic = noteJson.get("harmonic");
        if ("natural".equals(harmonic) || "artificial".equals(harmonic)) {
            TGEffectHarmonic effect = factory.newEffectHarmonic();
            effect.setType("natural".equals(harmonic) ? TGEffectHarmonic.TYPE_NATURAL : TGEffectHarmonic.TYPE_ARTIFICIAL);
            measureManager.setHarmonicNote(note, effect);
        }
        Object bendSemitones = noteJson.get("bendSemitones");
        if (bendSemitones instanceof Double) {
            int semitones = ((Double) bendSemitones).intValue();
            TGEffectBend bend = factory.newEffectBend();
            bend.addPoint(0, 0);
            bend.addPoint(TGEffectBend.MAX_POSITION_LENGTH, semitones * TGEffectBend.SEMITONE_LENGTH);
            measureManager.setBendNote(note, bend);
        }
    }

    private static int durationValue(String label) {
        switch (label) {
            case "whole": return TGDuration.WHOLE;
            case "half": return TGDuration.HALF;
            case "quarter": return TGDuration.QUARTER;
            case "eighth": return TGDuration.EIGHTH;
            case "16th": return TGDuration.SIXTEENTH;
            case "32nd": return TGDuration.THIRTY_SECOND;
            case "64th": return TGDuration.SIXTY_FOURTH;
            default: throw new IllegalArgumentException("Unbekannte Dauer: " + label);
        }
    }
}
```

- [ ] **Step 4: `SongBuilder.build` anpassen, damit es die Track-ID-Zuordnung sammelt und die neue `applyBeats`-Signatur nutzt**

In `SongBuilder.java`, `build(...)` und `buildTrack(...)` anpassen:

```java
    @SuppressWarnings("unchecked")
    public static TGSong build(TGFactory factory, Map<String, Object> songJson) {
        TGSongManager songManager = new TGSongManager(factory);
        TGSong song = songManager.newSong();
        song.setName((String) songJson.getOrDefault("title", ""));
        song.setArtist((String) songJson.getOrDefault("artist", ""));

        Map<String, TGTrack> tracksById = new java.util.HashMap<>();
        List<Object> tracksJson = (List<Object>) songJson.getOrDefault("tracks", List.of());
        for (Object trackObj : tracksJson) {
            Map<String, Object> trackJson = (Map<String, Object>) trackObj;
            TGTrack track = buildTrack(factory, songManager, song, trackJson);
            tracksById.put((String) trackJson.get("id"), track);
        }

        List<Object> measuresJson = (List<Object>) songJson.getOrDefault("measures", List.of());
        for (int i = 0; i < measuresJson.size(); i++) {
            buildMeasure(factory, songManager, song, i, (Map<String, Object>) measuresJson.get(i));
        }

        List<Object> beatsJson = (List<Object>) songJson.getOrDefault("beats", List.of());
        NoteBuilder.applyBeats(factory, songManager, song, beatsJson, tracksById);

        return song;
    }

    private static TGTrack buildTrack(TGFactory factory, TGSongManager songManager, TGSong song, Map<String, Object> trackJson) {
        TGTrack track = songManager.addTrack(song);
        track.setName((String) trackJson.get("name"));

        List<Object> tuning = (List<Object>) trackJson.get("tuning");
        List<TGString> strings = new ArrayList<>();
        for (int i = 0; i < tuning.size(); i++) {
            int pitch = ((Double) tuning.get(i)).intValue();
            strings.add(TGSongManager.newString(factory, i + 1, pitch));
        }
        track.setStrings(strings);
        return track;
    }
```

- [ ] **Step 5: `test.ps1` erneut ausführen**

Run: `powershell -ExecutionPolicy Bypass -File song-writer\test.ps1`
Expected: `Alle Java-Tests erfolgreich.`, Exit-Code 0.

- [ ] **Step 6: Commit**

```bash
git add song-writer/src/app/tuxguitarmcp/writer/NoteBuilder.java song-writer/src/app/tuxguitarmcp/writer/SongBuilder.java song-writer/test/app/tuxguitarmcp/writer/RoundTripTest.java
git commit -m "feat(song-writer): place notes, chords and tab effects (palm mute, tremolo picking, etc.)"
```

---

### Task 5: `Main.java` (CLI-Einstiegspunkt) + Build-Skript

**Files:**
- Create: `song-writer/src/app/tuxguitarmcp/writer/Main.java`
- Create: `song-writer/build.ps1`

**Interfaces:**
- Consumes: `SongBuilder.build` (Task 3/4).
- Produces: CLI-Vertrag, den `bridge-client.ts` (Task 7) aufruft: `java -cp "<jar>;<tuxguitar-lib.jar>;<tuxguitar-gtp.jar>;<tuxguitar-gm-utils.jar>" app.tuxguitarmcp.writer.Main --ping` → druckt `ok`, Exit 0. `... Main <song.json> <output.gp5>` → schreibt Datei, druckt `written: <pfad>`, Exit 0; bei Fehler nicht abgefangene Exception mit Stacktrace auf stderr, Exit ≠ 0. (Das dritte JAR ist zur Laufzeit nötig — siehe Global Constraints / Task 3.)

- [ ] **Step 1: `Main.java` implementieren**

```java
package app.tuxguitarmcp.writer;

import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.gtp.GP5OutputStream;
import app.tuxguitar.io.gtp.GTPSettings;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGSong;

import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;

public final class Main {
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && "--ping".equals(args[0])) {
            System.out.println("ok");
            return;
        }
        if (args.length != 2) {
            System.err.println("Usage: Main <song.json> <output.gp5>");
            System.exit(1);
            return;
        }

        String jsonText = new String(Files.readAllBytes(Paths.get(args[0])), "UTF-8");
        @SuppressWarnings("unchecked")
        Map<String, Object> songJson = (Map<String, Object>) Json.parse(jsonText);

        TGFactory factory = new TGFactory();
        TGSong song = SongBuilder.build(factory, songJson);

        try (FileOutputStream out = new FileOutputStream(args[1])) {
            TGSongWriterHandle handle = new TGSongWriterHandle();
            handle.setFactory(factory);
            handle.setSong(song);
            handle.setOutputStream(out);
            new GP5OutputStream(new GTPSettings()).write(handle);
        }
        System.out.println("written: " + args[1]);
    }
}
```

- [ ] **Step 2: `build.ps1` implementieren**

```powershell
$ErrorActionPreference = "Stop"

$jdkBin = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot\bin"
$tuxguitarLib = "C:\Program Files\tuxguitar\lib\tuxguitar-lib.jar"
$tuxguitarGtp = "C:\Program Files\tuxguitar\share\plugins\tuxguitar-gtp.jar"

$root = $PSScriptRoot
$classesDir = Join-Path $root "classes"
$distDir = Join-Path $root "dist"

New-Item -ItemType Directory -Force -Path $classesDir | Out-Null
New-Item -ItemType Directory -Force -Path $distDir | Out-Null

$sources = Get-ChildItem -Path (Join-Path $root "src") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }

& "$jdkBin\javac.exe" -cp "$tuxguitarLib;$tuxguitarGtp" -d $classesDir @sources
if ($LASTEXITCODE -ne 0) { throw "javac fehlgeschlagen" }

$jarPath = Join-Path $distDir "tuxguitar-song-writer.jar"
& "$jdkBin\jar.exe" cf $jarPath -C $classesDir .
if ($LASTEXITCODE -ne 0) { throw "jar-Erstellung fehlgeschlagen" }

Write-Output "OK: $jarPath"
```

- [ ] **Step 3: Bauen und manuell testen**

Run:
```powershell
powershell -ExecutionPolicy Bypass -File song-writer\build.ps1
$lib = "C:\Program Files\tuxguitar\lib\tuxguitar-lib.jar"
$gtp = "C:\Program Files\tuxguitar\share\plugins\tuxguitar-gtp.jar"
$gm = "C:\Program Files\tuxguitar\lib\tuxguitar-gm-utils.jar"
$jre = "C:\Program Files\tuxguitar\jre\bin\java.exe"
& $jre -cp "song-writer\dist\tuxguitar-song-writer.jar;$lib;$gtp;$gm" app.tuxguitarmcp.writer.Main --ping
```
Expected: `ok`, Exit-Code 0 — bestätigt, dass die mit dem Temurin-JDK gebaute Klasse mit TuxGuitars gebündelter JRE läuft. `tuxguitar-gm-utils.jar` ist zur Laufzeit erforderlich (siehe Global Constraints — Task 3 hat das per echtem Debugging verifiziert, `GTPOutputStream` braucht intern `GMChannelRouter`); ohne dieses dritte JAR schlägt das Schreiben mit `NoClassDefFoundError` fehl.

Zusätzlich mit einer Beispieldatei aus Task 4 testen:
```powershell
'{"title":"Smoke Test","artist":"Claude","tracks":[{"id":"t1","name":"Guitar","tuning":[64,59,55,50,45,40]}],"measures":[{"index":0,"timeSignature":[4,4],"tempo":180}],"beats":[{"trackId":"t1","measureIndex":0,"duration":"quarter","notes":[{"string":6,"fret":0,"palmMute":true}]}]}' | Out-File -Encoding utf8 song.json
& $jre -cp "song-writer\dist\tuxguitar-song-writer.jar;$lib;$gtp;$gm" app.tuxguitarmcp.writer.Main song.json smoke.gp5
```
Expected: `written: smoke.gp5`, Datei `smoke.gp5` existiert.

- [ ] **Step 4: Commit**

```bash
git add song-writer/src/app/tuxguitarmcp/writer/Main.java song-writer/build.ps1
git commit -m "feat(song-writer): add CLI entrypoint and build script"
```

---

### Task 6: `song-state.ts` — In-Memory-Song-Zustand

**Files:**
- Create: `src/song-state.ts`
- Test: `tests/song-state.test.ts`

**Interfaces:**
- Produces: `SongState`, `TrackSpec`, `MeasureSpec`, `BeatSpec`, `NoteSpec`, `DurationLabel` Typen; Funktionen `resetSong`, `getState`, `setSongInfo`, `createTrack`, `setTuning`, `addMeasure`, `setTempo`, `setTimeSignature`, `addBeats`, `clearMeasure`. Konsumiert von allen `tools/*.ts` (Tasks 8/9).

- [ ] **Step 1: Test schreiben**

```ts
import { describe, it, expect, beforeEach } from "vitest";
import {
  resetSong,
  getState,
  setSongInfo,
  createTrack,
  setTuning,
  addMeasure,
  setTempo,
  setTimeSignature,
  addBeats,
  clearMeasure,
} from "../src/song-state.js";

describe("song-state", () => {
  beforeEach(() => {
    resetSong();
  });

  it("starts with an empty song", () => {
    expect(getState()).toEqual({ title: "", artist: "", tracks: [], measures: [], beats: [] });
  });

  it("sets song info", () => {
    setSongInfo("Riff Sketch", "Claude");
    expect(getState().title).toBe("Riff Sketch");
    expect(getState().artist).toBe("Claude");
  });

  it("creates tracks with sequential ids", () => {
    const t1 = createTrack("Guitar", [64, 59, 55, 50, 45, 40]);
    const t2 = createTrack("Bass", [40, 45, 50, 55]);
    expect(t1.id).toBe("track-1");
    expect(t2.id).toBe("track-2");
    expect(getState().tracks).toHaveLength(2);
  });

  it("updates tuning for an existing track", () => {
    const track = createTrack("Guitar", [64, 59, 55, 50, 45, 40]);
    setTuning(track.id, [62, 59, 55, 50, 45, 40]);
    expect(getState().tracks[0]!.tuning).toEqual([62, 59, 55, 50, 45, 40]);
  });

  it("throws for an unknown track_id", () => {
    expect(() => setTuning("nope", [40])).toThrow("Unbekannte track_id: nope");
  });

  it("adds measures with sequential indices", () => {
    const m1 = addMeasure([4, 4], 180);
    const m2 = addMeasure([6, 8]);
    expect(m1.index).toBe(0);
    expect(m2.index).toBe(1);
    expect(m2.tempo).toBeUndefined();
  });

  it("updates tempo and time signature for an existing measure", () => {
    addMeasure([4, 4], 180);
    setTempo(0, 200);
    setTimeSignature(0, [3, 4]);
    expect(getState().measures[0]).toEqual({ index: 0, timeSignature: [3, 4], tempo: 200 });
  });

  it("throws for an unknown measure_index", () => {
    expect(() => setTempo(5, 120)).toThrow("Unbekannter measure_index: 5");
  });

  it("adds and clears beats scoped to track and measure", () => {
    const track = createTrack("Guitar", [64, 59, 55, 50, 45, 40]);
    addMeasure([4, 4], 180);
    addBeats(track.id, 0, [{ duration: "16th", notes: [{ string: 6, fret: 0 }] }]);
    expect(getState().beats).toHaveLength(1);

    clearMeasure(track.id, 0);
    expect(getState().beats).toHaveLength(0);
  });
});
```

- [ ] **Step 2: Test ausführen, Fehlschlag bestätigen**

Run: `npm run test`
Expected: FAIL — `Cannot find module '../src/song-state.js'`

- [ ] **Step 3: `song-state.ts` implementieren**

```ts
export type DurationLabel = "whole" | "half" | "quarter" | "eighth" | "16th" | "32nd" | "64th";

export interface NoteSpec {
  string: number;
  fret: number;
  palmMute?: boolean;
  tremoloPicking?: boolean;
  deadNote?: boolean;
  ghostNote?: boolean;
  slide?: boolean;
  hammer?: boolean;
  letRing?: boolean;
  staccato?: boolean;
  harmonic?: "natural" | "artificial";
  bendSemitones?: number;
}

export interface BeatSpec {
  trackId: string;
  measureIndex: number;
  duration: DurationLabel;
  dotted?: boolean;
  notes: NoteSpec[];
}

export interface TrackSpec {
  id: string;
  name: string;
  tuning: number[];
}

export interface MeasureSpec {
  index: number;
  timeSignature: [number, number];
  tempo?: number;
}

export interface SongState {
  title: string;
  artist: string;
  tracks: TrackSpec[];
  measures: MeasureSpec[];
  beats: BeatSpec[];
}

let state: SongState = emptyState();

function emptyState(): SongState {
  return { title: "", artist: "", tracks: [], measures: [], beats: [] };
}

export function resetSong(title = "", artist = ""): SongState {
  state = { title, artist, tracks: [], measures: [], beats: [] };
  return state;
}

export function getState(): SongState {
  return state;
}

export function setSongInfo(title?: string, artist?: string): SongState {
  if (title !== undefined) state.title = title;
  if (artist !== undefined) state.artist = artist;
  return state;
}

export function createTrack(name: string, tuning: number[]): TrackSpec {
  const track: TrackSpec = { id: `track-${state.tracks.length + 1}`, name, tuning };
  state.tracks.push(track);
  return track;
}

export function findTrack(trackId: string): TrackSpec {
  const track = state.tracks.find((t) => t.id === trackId);
  if (!track) {
    throw new Error(`Unbekannte track_id: ${trackId}`);
  }
  return track;
}

export function setTuning(trackId: string, tuning: number[]): TrackSpec {
  const track = findTrack(trackId);
  track.tuning = tuning;
  return track;
}

export function addMeasure(timeSignature: [number, number], tempo?: number): MeasureSpec {
  const measure: MeasureSpec = { index: state.measures.length, timeSignature, tempo };
  state.measures.push(measure);
  return measure;
}

export function findMeasure(measureIndex: number): MeasureSpec {
  const measure = state.measures.find((m) => m.index === measureIndex);
  if (!measure) {
    throw new Error(`Unbekannter measure_index: ${measureIndex}`);
  }
  return measure;
}

export function setTempo(measureIndex: number, bpm: number): MeasureSpec {
  const measure = findMeasure(measureIndex);
  measure.tempo = bpm;
  return measure;
}

export function setTimeSignature(measureIndex: number, timeSignature: [number, number]): MeasureSpec {
  const measure = findMeasure(measureIndex);
  measure.timeSignature = timeSignature;
  return measure;
}

export function addBeats(
  trackId: string,
  measureIndex: number,
  beats: Array<Omit<BeatSpec, "trackId" | "measureIndex">>
): void {
  findTrack(trackId);
  findMeasure(measureIndex);
  for (const beat of beats) {
    state.beats.push({ trackId, measureIndex, ...beat });
  }
}

export function clearMeasure(trackId: string, measureIndex: number): void {
  state.beats = state.beats.filter((b) => !(b.trackId === trackId && b.measureIndex === measureIndex));
}
```

- [ ] **Step 4: Test ausführen, Erfolg bestätigen**

Run: `npm run test`
Expected: alle Tests in `tests/song-state.test.ts` grün.

- [ ] **Step 5: Commit**

```bash
git add src/song-state.ts tests/song-state.test.ts
git commit -m "feat: add in-memory song state"
```

---

### Task 7: `bridge-client.ts` — Java-Prozess-Aufruf

**Files:**
- Create: `src/bridge-client.ts`
- Test: `tests/bridge-client.test.ts`

**Interfaces:**
- Consumes: keine (reines Node-`child_process`).
- Produces: `BridgeClient` mit `ping(): Promise<string>`, `saveSong(song: unknown, outputPath: string): Promise<string>`. Konsumiert von `tools/song.ts` und `tools/utility.ts` (Task 8/9) sowie `index.ts`.

- [ ] **Step 1: Test schreiben**

```ts
import { describe, it, expect, vi, beforeEach } from "vitest";

const mocks = vi.hoisted(() => ({
  execFile: vi.fn(),
  writeFile: vi.fn(),
}));

vi.mock("node:child_process", () => ({ execFile: mocks.execFile }));
vi.mock("node:fs/promises", () => ({ writeFile: mocks.writeFile }));

import { BridgeClient } from "../src/bridge-client.js";

describe("BridgeClient", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.writeFile.mockResolvedValue(undefined);
  });

  const options = {
    javaBin: "C:\\fake\\java.exe",
    writerJar: "C:\\fake\\writer.jar",
    tuxguitarLib: "C:\\fake\\tuxguitar-lib.jar",
    tuxguitarGtpPlugin: "C:\\fake\\tuxguitar-gtp.jar",
    tuxguitarGmUtils: "C:\\fake\\tuxguitar-gm-utils.jar",
    workDir: "C:\\fake\\work",
  };

  it("pings by invoking Main with --ping", async () => {
    mocks.execFile.mockImplementation((_bin: string, _args: string[], cb: any) => {
      cb(null, "ok\n", "");
    });

    const client = new BridgeClient(options);
    const result = await client.ping();

    expect(result).toBe("ok");
    expect(mocks.execFile).toHaveBeenCalledWith(
      options.javaBin,
      [
        "-cp",
        [options.writerJar, options.tuxguitarLib, options.tuxguitarGtpPlugin, options.tuxguitarGmUtils].join(";"),
        "app.tuxguitarmcp.writer.Main",
        "--ping",
      ],
      expect.any(Function)
    );
  });

  it("writes song.json and invokes Main with input/output paths", async () => {
    mocks.execFile.mockImplementation((_bin: string, _args: string[], cb: any) => {
      cb(null, "written: out.gp5\n", "");
    });

    const client = new BridgeClient(options);
    const result = await client.saveSong({ title: "X" }, "out.gp5");

    expect(result).toBe("written: out.gp5");
    expect(mocks.writeFile).toHaveBeenCalledWith(
      "C:\\fake\\work\\song.json",
      JSON.stringify({ title: "X" }),
      "utf-8"
    );
  });

  it("rejects with stderr text when the process fails", async () => {
    mocks.execFile.mockImplementation((_bin: string, _args: string[], cb: any) => {
      cb(new Error("exit 1"), "", "java.lang.IllegalArgumentException: Unbekannte Dauer: bogus\n");
    });

    const client = new BridgeClient(options);
    await expect(client.ping()).rejects.toThrow("Unbekannte Dauer: bogus");
  });
});
```

- [ ] **Step 2: Test ausführen, Fehlschlag bestätigen**

Run: `npm run test`
Expected: FAIL — `Cannot find module '../src/bridge-client.js'`

- [ ] **Step 3: `bridge-client.ts` implementieren**

```ts
import { execFile } from "node:child_process";
import { writeFile } from "node:fs/promises";
import path from "node:path";

export interface BridgeClientOptions {
  javaBin: string;
  writerJar: string;
  tuxguitarLib: string;
  tuxguitarGtpPlugin: string;
  tuxguitarGmUtils: string;
  workDir: string;
}

export class BridgeClient {
  constructor(private readonly options: BridgeClientOptions) {}

  async ping(): Promise<string> {
    return this.run(["--ping"]);
  }

  async saveSong(song: unknown, outputPath: string): Promise<string> {
    const jsonPath = path.join(this.options.workDir, "song.json");
    await writeFile(jsonPath, JSON.stringify(song), "utf-8");
    return this.run([jsonPath, outputPath]);
  }

  private classpath(): string {
    const { writerJar, tuxguitarLib, tuxguitarGtpPlugin, tuxguitarGmUtils } = this.options;
    return [writerJar, tuxguitarLib, tuxguitarGtpPlugin, tuxguitarGmUtils].join(";");
  }

  private run(args: string[]): Promise<string> {
    return new Promise((resolve, reject) => {
      execFile(
        this.options.javaBin,
        ["-cp", this.classpath(), "app.tuxguitarmcp.writer.Main", ...args],
        (error, stdout, stderr) => {
          if (error) {
            reject(new Error(stderr.trim() || error.message));
            return;
          }
          resolve(stdout.trim());
        }
      );
    });
  }
}
```

- [ ] **Step 4: Test ausführen, Erfolg bestätigen**

Run: `npm run test`
Expected: alle Tests in `tests/bridge-client.test.ts` grün.

- [ ] **Step 5: Commit**

```bash
git add src/bridge-client.ts tests/bridge-client.test.ts
git commit -m "feat: add bridge client that spawns the Java song-writer"
```

---

### Task 8: MCP-Tools — Song, Tracks, Takte

**Files:**
- Create: `src/mcp-result.ts`
- Create: `src/tools/song.ts`
- Create: `src/tools/tracks.ts`
- Create: `src/tools/measures.ts`
- Test: `tests/tools/song.test.ts`
- Test: `tests/tools/tracks.test.ts`
- Test: `tests/tools/measures.test.ts`

**Interfaces:**
- Consumes: `song-state.ts` (Task 6), `BridgeClient` (Task 7).
- Produces: `registerSongTools(server, bridge)`, `registerTrackTools(server)`, `registerMeasureTools(server)` — konsumiert von `index.ts` (Task 9).

- [ ] **Step 1: `mcp-result.ts` anlegen**

```ts
export function textResult(result: unknown): { content: [{ type: "text"; text: string }] } {
  return { content: [{ type: "text", text: JSON.stringify(result) }] };
}
```

- [ ] **Step 2: Testhelfer + Tests für alle drei Tool-Dateien schreiben**

`tests/tools/song.test.ts`:
```ts
import { describe, it, expect, vi, beforeEach } from "vitest";
import { registerSongTools } from "../../src/tools/song.js";
import { resetSong } from "../../src/song-state.js";

function createFakeServer() {
  const registered: Record<string, { handler: (...args: any[]) => any }> = {};
  return {
    registerTool: vi.fn((name: string, _config: unknown, handler: any) => {
      registered[name] = { handler };
    }),
    registered,
  };
}

describe("registerSongTools", () => {
  beforeEach(() => {
    resetSong();
  });

  it("registers all song tools", () => {
    const server = createFakeServer();
    const bridge = { saveSong: vi.fn(), ping: vi.fn() };
    registerSongTools(server as any, bridge as any);
    expect(Object.keys(server.registered).sort()).toEqual(
      ["new_song", "set_song_info", "get_song", "save_song"].sort()
    );
  });

  it("new_song resets state with title/artist", async () => {
    const server = createFakeServer();
    const bridge = { saveSong: vi.fn(), ping: vi.fn() };
    registerSongTools(server as any, bridge as any);

    await server.registered["new_song"]!.handler({ title: "Riff", artist: "Claude" });
    const result = await server.registered["get_song"]!.handler({});
    const state = JSON.parse(result.content[0].text);
    expect(state.title).toBe("Riff");
    expect(state.artist).toBe("Claude");
  });

  it("save_song forwards the current state to the bridge", async () => {
    const server = createFakeServer();
    const bridge = { saveSong: vi.fn().mockResolvedValue("written: out.gp5"), ping: vi.fn() };
    registerSongTools(server as any, bridge as any);

    await server.registered["new_song"]!.handler({ title: "Riff" });
    const result = await server.registered["save_song"]!.handler({ path: "out.gp5" });

    expect(bridge.saveSong).toHaveBeenCalledWith(expect.objectContaining({ title: "Riff" }), "out.gp5");
    expect(JSON.parse(result.content[0].text)).toBe("written: out.gp5");
  });
});
```

`tests/tools/tracks.test.ts`:
```ts
import { describe, it, expect, vi, beforeEach } from "vitest";
import { registerTrackTools } from "../../src/tools/tracks.js";
import { resetSong } from "../../src/song-state.js";

function createFakeServer() {
  const registered: Record<string, { handler: (...args: any[]) => any }> = {};
  return {
    registerTool: vi.fn((name: string, _config: unknown, handler: any) => {
      registered[name] = { handler };
    }),
    registered,
  };
}

describe("registerTrackTools", () => {
  beforeEach(() => {
    resetSong();
  });

  it("registers all track tools", () => {
    const server = createFakeServer();
    registerTrackTools(server as any);
    expect(Object.keys(server.registered).sort()).toEqual(
      ["create_track", "list_tracks", "set_tuning"].sort()
    );
  });

  it("creates and lists tracks", async () => {
    const server = createFakeServer();
    registerTrackTools(server as any);

    await server.registered["create_track"]!.handler({ name: "Guitar", tuning: [64, 59, 55, 50, 45, 40] });
    const result = await server.registered["list_tracks"]!.handler({});
    const tracks = JSON.parse(result.content[0].text);

    expect(tracks).toEqual([{ id: "track-1", name: "Guitar", tuning: [64, 59, 55, 50, 45, 40] }]);
  });

  it("updates tuning for an existing track", async () => {
    const server = createFakeServer();
    registerTrackTools(server as any);

    await server.registered["create_track"]!.handler({ name: "Guitar", tuning: [64, 59, 55, 50, 45, 40] });
    await server.registered["set_tuning"]!.handler({ track_id: "track-1", tuning: [62, 59, 55, 50, 45, 40] });
    const result = await server.registered["list_tracks"]!.handler({});
    const tracks = JSON.parse(result.content[0].text);

    expect(tracks[0].tuning).toEqual([62, 59, 55, 50, 45, 40]);
  });
});
```

`tests/tools/measures.test.ts`:
```ts
import { describe, it, expect, beforeEach, vi } from "vitest";
import { registerMeasureTools } from "../../src/tools/measures.js";
import { resetSong } from "../../src/song-state.js";

function createFakeServer() {
  const registered: Record<string, { handler: (...args: any[]) => any }> = {};
  return {
    registerTool: vi.fn((name: string, _config: unknown, handler: any) => {
      registered[name] = { handler };
    }),
    registered,
  };
}

describe("registerMeasureTools", () => {
  beforeEach(() => {
    resetSong();
  });

  it("registers all measure tools", () => {
    const server = createFakeServer();
    registerMeasureTools(server as any);
    expect(Object.keys(server.registered).sort()).toEqual(
      ["add_measure", "set_tempo", "set_time_signature"].sort()
    );
  });

  it("adds a measure and updates tempo/time signature", async () => {
    const server = createFakeServer();
    registerMeasureTools(server as any);

    const addResult = await server.registered["add_measure"]!.handler({ time_signature: [4, 4], tempo: 180 });
    expect(JSON.parse(addResult.content[0].text)).toEqual({ index: 0, timeSignature: [4, 4], tempo: 180 });

    await server.registered["set_tempo"]!.handler({ measure_index: 0, bpm: 200 });
    await server.registered["set_time_signature"]!.handler({ measure_index: 0, time_signature: [3, 4] });
    const result = await server.registered["set_tempo"]!.handler({ measure_index: 0, bpm: 200 });
    expect(JSON.parse(result.content[0].text)).toEqual({ index: 0, timeSignature: [3, 4], tempo: 200 });
  });
});
```

- [ ] **Step 3: Tests ausführen, Fehlschlag bestätigen**

Run: `npm run test`
Expected: FAIL — Module `../../src/tools/song.js` etc. nicht gefunden.

- [ ] **Step 4: `src/tools/song.ts` implementieren**

```ts
import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import type { BridgeClient } from "../bridge-client.js";
import { textResult } from "../mcp-result.js";
import { resetSong, setSongInfo, getState } from "../song-state.js";

export function registerSongTools(server: McpServer, bridge: BridgeClient): void {
  server.registerTool(
    "new_song",
    {
      description: "Startet einen neuen, leeren Song (verwirft den aktuellen Zustand).",
      inputSchema: { title: z.string().optional(), artist: z.string().optional() },
    },
    async ({ title, artist }) => textResult(resetSong(title, artist))
  );

  server.registerTool(
    "set_song_info",
    {
      description: "Setzt Titel und/oder Interpret des aktuellen Songs.",
      inputSchema: { title: z.string().optional(), artist: z.string().optional() },
    },
    async ({ title, artist }) => textResult(setSongInfo(title, artist))
  );

  server.registerTool(
    "get_song",
    {
      description: "Gibt den aktuellen Song-Zustand als JSON zurueck.",
      inputSchema: {},
    },
    async () => textResult(getState())
  );

  server.registerTool(
    "save_song",
    {
      description: "Schreibt den aktuellen Song-Zustand als .gp5-Datei.",
      inputSchema: { path: z.string() },
    },
    async ({ path: outputPath }) => textResult(await bridge.saveSong(getState(), outputPath))
  );
}
```

- [ ] **Step 5: `src/tools/tracks.ts` implementieren**

```ts
import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { textResult } from "../mcp-result.js";
import { createTrack, setTuning, getState } from "../song-state.js";

export function registerTrackTools(server: McpServer): void {
  server.registerTool(
    "create_track",
    {
      description: "Legt einen neuen Track (Gitarre/Bass) mit Tuning an.",
      inputSchema: { name: z.string(), tuning: z.array(z.number().int()) },
    },
    async ({ name, tuning }) => textResult(createTrack(name, tuning))
  );

  server.registerTool(
    "list_tracks",
    {
      description: "Listet alle Tracks des aktuellen Songs.",
      inputSchema: {},
    },
    async () => textResult(getState().tracks)
  );

  server.registerTool(
    "set_tuning",
    {
      description: "Aendert das Tuning eines bestehenden Tracks.",
      inputSchema: { track_id: z.string(), tuning: z.array(z.number().int()) },
    },
    async ({ track_id, tuning }) => textResult(setTuning(track_id, tuning))
  );
}
```

- [ ] **Step 6: `src/tools/measures.ts` implementieren**

```ts
import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { textResult } from "../mcp-result.js";
import { addMeasure, setTempo, setTimeSignature } from "../song-state.js";

const timeSignatureSchema = z.tuple([z.number().int().positive(), z.number().int().positive()]);

export function registerMeasureTools(server: McpServer): void {
  server.registerTool(
    "add_measure",
    {
      description: "Fuegt einen neuen Takt am Ende des Songs hinzu (Song-weit, gilt fuer alle Tracks).",
      inputSchema: { time_signature: timeSignatureSchema, tempo: z.number().int().positive().optional() },
    },
    async ({ time_signature, tempo }) => textResult(addMeasure(time_signature, tempo))
  );

  server.registerTool(
    "set_tempo",
    {
      description: "Setzt das Tempo (BPM) eines bestehenden Takts.",
      inputSchema: { measure_index: z.number().int().nonnegative(), bpm: z.number().int().positive() },
    },
    async ({ measure_index, bpm }) => textResult(setTempo(measure_index, bpm))
  );

  server.registerTool(
    "set_time_signature",
    {
      description: "Setzt die Taktart eines bestehenden Takts.",
      inputSchema: { measure_index: z.number().int().nonnegative(), time_signature: timeSignatureSchema },
    },
    async ({ measure_index, time_signature }) => textResult(setTimeSignature(measure_index, time_signature))
  );
}
```

- [ ] **Step 7: Tests ausführen, Erfolg bestätigen**

Run: `npm run test`
Expected: alle Tests in `tests/tools/song.test.ts`, `tests/tools/tracks.test.ts`, `tests/tools/measures.test.ts` grün.

- [ ] **Step 8: Commit**

```bash
git add src/mcp-result.ts src/tools/song.ts src/tools/tracks.ts src/tools/measures.ts tests/tools/song.test.ts tests/tools/tracks.test.ts tests/tools/measures.test.ts
git commit -m "feat: add song/track/measure MCP tools"
```

---

### Task 9: MCP-Tools — Noten + Utility, `index.ts`-Verdrahtung

**Files:**
- Create: `src/tools/notes.ts`
- Create: `src/tools/utility.ts`
- Modify: `src/index.ts`
- Test: `tests/tools/notes.test.ts`
- Test: `tests/tools/utility.test.ts`

**Interfaces:**
- Consumes: `song-state.ts` (Task 6), `BridgeClient` (Task 7), `registerSongTools`/`registerTrackTools`/`registerMeasureTools` (Task 8).
- Produces: vollständiger, lauffähiger MCP-Server mit allen Tools registriert.

- [ ] **Step 1: Tests schreiben**

`tests/tools/notes.test.ts`:
```ts
import { describe, it, expect, vi, beforeEach } from "vitest";
import { registerNoteTools } from "../../src/tools/notes.js";
import { registerTrackTools } from "../../src/tools/tracks.js";
import { registerMeasureTools } from "../../src/tools/measures.js";
import { resetSong, getState } from "../../src/song-state.js";

function createFakeServer() {
  const registered: Record<string, { handler: (...args: any[]) => any }> = {};
  return {
    registerTool: vi.fn((name: string, _config: unknown, handler: any) => {
      registered[name] = { handler };
    }),
    registered,
  };
}

describe("registerNoteTools", () => {
  beforeEach(() => {
    resetSong();
  });

  it("registers all note tools", () => {
    const server = createFakeServer();
    registerNoteTools(server as any);
    expect(Object.keys(server.registered).sort()).toEqual(["add_beats", "clear_measure"].sort());
  });

  it("adds beats scoped to track and measure, then clears them", async () => {
    const server = createFakeServer();
    registerTrackTools(server as any);
    registerMeasureTools(server as any);
    registerNoteTools(server as any);

    await server.registered["create_track"]!.handler({ name: "Guitar", tuning: [64, 59, 55, 50, 45, 40] });
    await server.registered["add_measure"]!.handler({ time_signature: [4, 4], tempo: 180 });

    await server.registered["add_beats"]!.handler({
      track_id: "track-1",
      measure_index: 0,
      beats: [{ duration: "16th", notes: [{ string: 6, fret: 0, palmMute: true }] }],
    });
    expect(getState().beats).toHaveLength(1);

    await server.registered["clear_measure"]!.handler({ track_id: "track-1", measure_index: 0 });
    expect(getState().beats).toHaveLength(0);
  });

  it("rejects beats for an unknown track_id", async () => {
    const server = createFakeServer();
    registerMeasureTools(server as any);
    registerNoteTools(server as any);

    await server.registered["add_measure"]!.handler({ time_signature: [4, 4] });
    await expect(
      server.registered["add_beats"]!.handler({
        track_id: "nope",
        measure_index: 0,
        beats: [{ duration: "quarter", notes: [{ string: 6, fret: 0 }] }],
      })
    ).rejects.toThrow("Unbekannte track_id: nope");
  });
});
```

`tests/tools/utility.test.ts`:
```ts
import { describe, it, expect, vi } from "vitest";
import { registerUtilityTools } from "../../src/tools/utility.js";

function createFakeServer() {
  const registered: Record<string, { handler: (...args: any[]) => any }> = {};
  return {
    registerTool: vi.fn((name: string, _config: unknown, handler: any) => {
      registered[name] = { handler };
    }),
    registered,
  };
}

describe("registerUtilityTools", () => {
  it("forwards tuxguitar_ping to the bridge", async () => {
    const server = createFakeServer();
    const bridge = { ping: vi.fn().mockResolvedValue("ok") };
    registerUtilityTools(server as any, bridge as any);

    const result = await server.registered["tuxguitar_ping"]!.handler({});
    expect(bridge.ping).toHaveBeenCalled();
    expect(JSON.parse(result.content[0].text)).toBe("ok");
  });
});
```

- [ ] **Step 2: Tests ausführen, Fehlschlag bestätigen**

Run: `npm run test`
Expected: FAIL — Module `../../src/tools/notes.js` und `.../utility.js` nicht gefunden.

- [ ] **Step 3: `src/tools/notes.ts` implementieren**

```ts
import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { textResult } from "../mcp-result.js";
import { addBeats, clearMeasure } from "../song-state.js";

const durationSchema = z.enum(["whole", "half", "quarter", "eighth", "16th", "32nd", "64th"]);

const noteSchema = z.object({
  string: z.number().int().positive(),
  fret: z.number().int().nonnegative(),
  palmMute: z.boolean().optional(),
  tremoloPicking: z.boolean().optional(),
  deadNote: z.boolean().optional(),
  ghostNote: z.boolean().optional(),
  slide: z.boolean().optional(),
  hammer: z.boolean().optional(),
  letRing: z.boolean().optional(),
  staccato: z.boolean().optional(),
  harmonic: z.enum(["natural", "artificial"]).optional(),
  bendSemitones: z.number().int().optional(),
});

const beatSchema = z.object({
  duration: durationSchema,
  dotted: z.boolean().optional(),
  notes: z.array(noteSchema),
});

export function registerNoteTools(server: McpServer): void {
  server.registerTool(
    "add_beats",
    {
      description: "Fuegt eine geordnete Liste von Beats (rhythmische Slots mit Noten) in einen Takt eines Tracks ein.",
      inputSchema: {
        track_id: z.string(),
        measure_index: z.number().int().nonnegative(),
        beats: z.array(beatSchema),
      },
    },
    async ({ track_id, measure_index, beats }) => {
      addBeats(track_id, measure_index, beats);
      return textResult({ added: beats.length });
    }
  );

  server.registerTool(
    "clear_measure",
    {
      description: "Entfernt alle Beats eines Tracks in einem bestimmten Takt.",
      inputSchema: { track_id: z.string(), measure_index: z.number().int().nonnegative() },
    },
    async ({ track_id, measure_index }) => {
      clearMeasure(track_id, measure_index);
      return textResult({ cleared: true });
    }
  );
}
```

- [ ] **Step 4: `src/tools/utility.ts` implementieren**

```ts
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import type { BridgeClient } from "../bridge-client.js";
import { textResult } from "../mcp-result.js";

export function registerUtilityTools(server: McpServer, bridge: BridgeClient): void {
  server.registerTool(
    "tuxguitar_ping",
    {
      description: "Prueft, ob Java und das song-writer-Tool erreichbar sind.",
      inputSchema: {},
    },
    async () => textResult(await bridge.ping())
  );
}
```

- [ ] **Step 5: Tests ausführen, Erfolg bestätigen**

Run: `npm run test`
Expected: alle Tests in `tests/tools/notes.test.ts` und `tests/tools/utility.test.ts` grün.

- [ ] **Step 6: `src/index.ts` vollständig verdrahten**

```ts
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { mkdirSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { BridgeClient } from "./bridge-client.js";
import { registerSongTools } from "./tools/song.js";
import { registerTrackTools } from "./tools/tracks.js";
import { registerMeasureTools } from "./tools/measures.js";
import { registerNoteTools } from "./tools/notes.js";
import { registerUtilityTools } from "./tools/utility.js";

const TUXGUITAR_HOME = "C:\\Program Files\\tuxguitar";
const moduleDir = path.dirname(fileURLToPath(import.meta.url));

const workDir = path.join(os.tmpdir(), "tuxguitar-mcp");
mkdirSync(workDir, { recursive: true });

const bridge = new BridgeClient({
  javaBin: path.join(TUXGUITAR_HOME, "jre", "bin", "java.exe"),
  writerJar: path.join(moduleDir, "..", "song-writer", "dist", "tuxguitar-song-writer.jar"),
  tuxguitarLib: path.join(TUXGUITAR_HOME, "lib", "tuxguitar-lib.jar"),
  tuxguitarGtpPlugin: path.join(TUXGUITAR_HOME, "share", "plugins", "tuxguitar-gtp.jar"),
  tuxguitarGmUtils: path.join(TUXGUITAR_HOME, "lib", "tuxguitar-gm-utils.jar"),
  workDir,
});

const server = new McpServer({ name: "tuxguitar-claude-mcp", version: "0.1.0" });

registerSongTools(server, bridge);
registerTrackTools(server);
registerMeasureTools(server);
registerNoteTools(server);
registerUtilityTools(server, bridge);

async function main(): Promise<void> {
  const transport = new StdioServerTransport();
  await server.connect(transport);
}

main().catch((err) => {
  console.error("tuxguitar-claude-mcp failed to start:", err);
  process.exit(1);
});
```

- [ ] **Step 7: Vollständigen Build prüfen**

Run: `npm run build && npm run test`
Expected: `dist/index.js` wird erzeugt, alle Vitest-Tests grün.

- [ ] **Step 8: Commit**

```bash
git add src/tools/notes.ts src/tools/utility.ts src/index.ts tests/tools/notes.test.ts tests/tools/utility.test.ts
git commit -m "feat: add note/utility MCP tools and wire up the full server"
```

---

### Task 10: Registrierung, README, manueller Integrationstest

**Files:**
- Modify: `~/.claude.json` (global, außerhalb des Repos)
- Create: `README.md`

- [ ] **Step 1: `README.md` schreiben**

```markdown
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
```

- [ ] **Step 2: `~/.claude.json` global registrieren**

In `C:\Users\dgugg\.claude.json` unter `mcpServers` (neben `reaper`) ergänzen:

```json
"tuxguitar": {
  "type": "stdio",
  "command": "node",
  "args": ["C:\\Users\\dgugg\\Music\\Claude-TuxGuitar-Projekte\\tuxguitar-claude-mcp\\dist\\index.js"],
  "env": {}
}
```

- [ ] **Step 3: Manuellen Integrationstest gemäß README durchführen**

Claude Code neu starten (damit der neue MCP-Server geladen wird), dann:
1. `tuxguitar_ping` aufrufen.
2. Einen kleinen Beispiel-Song bauen (`new_song` → `create_track` → `add_measure` → `add_beats` → `save_song`).
3. Die erzeugte `.gp5`-Datei in TuxGuitar öffnen und die Noten/Tuning/Tempo/Effekte visuell verifizieren.

- [ ] **Step 4: Commit**

```bash
git add README.md
git commit -m "docs: add setup and integration test instructions"
```

---

## Nicht im Scope (Phase 1)

- `load_song` (bestehende `.gp5` zurück in den Song-Zustand einlesen) — verschoben, da es einen zweiten Java-Codepfad (JSON-Export aus dem `TGSong`-Modell) erfordern würde. Kann als eigene Folge-Task ergänzt werden, sobald Phase 1 sich bewährt hat.
- Live-Anzeige in einer laufenden TuxGuitar-Instanz (Phase 2, eigenes Plugin mit `com.sun.net.httpserver`).
- Playback/Audio-Vorschau, PDF/MusicXML-Export (TuxGuitar kann das nach dem Öffnen der `.gp5` selbst).
