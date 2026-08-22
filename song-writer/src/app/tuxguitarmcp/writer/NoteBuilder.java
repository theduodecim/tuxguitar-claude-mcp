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
    //
    // Abweichung von der urspruenglichen Annahme im Brief: addNote(TGMeasure, long start, ...)
    // legt KEINEN neuen Beat an, sondern schreibt nur in einen an dieser Position bereits
    // existierenden Beat (siehe TGMeasureManager#addNote(TGMeasure,...) -> getBeatIn(...));
    // bei einem leeren Measure liefert das immer null und die Note geht verloren (per Probe
    // verifiziert: measure.countBeats() blieb 0). Ausserdem loest addNote(TGBeat, TGNote,
    // TGDuration, int) ueber validateDuration(...) editor-typische Nebenwirkungen aus
    // (zusaetzliche/duplizierte Silence-Beats an derselben Position, unsortierte Beat-Liste),
    // wenn man es fuer den direkten Aufbau eines Songs "from scratch" verwendet statt fuer
    // interaktive Bearbeitung. Der tatsaechlich passende Weg zum Neuanlegen eines Beats ist:
    // TGFactory.newBeat() + TGBeat.setPreciseStart(tick) + TGMeasureManager.addBeat(measure, beat),
    // und fuer das Einfuegen der Noten TGMeasureManager.addNoteWithoutControl(...), das ohne
    // die validateDuration-Nebenwirkungen auskommt. Tick-Fortschritt erfolgt ueber
    // TGDuration.getPreciseTime() (nicht getTime()), da setPreciseStart/getPreciseStart die
    // intern verwendete precise-Zeitbasis ist und getTime() (960 Ticks/Viertel) davon leicht
    // abweichen kann.
    //
    // Bewusst KEIN abschliessender autoCompleteSilences(measure)-Aufruf (anders als im Brief
    // skizziert): per Probe verifiziert erzeugt er auf einem nur teilweise befuellten Measure
    // einen zusaetzlichen Rest-Beat, der die restliche Taktlaenge abdeckt (hier: 3 Beats + 1
    // Stille-Beat = 4 statt 3). Das wuerde den vom Roundtrip-Test geforderten exakten
    // Beat-Count von 3 verfehlen. Unvollstaendig befuellte Measures schreiben/lesen sich
    // bereits ohne autoCompleteSilences korrekt durchs GP5-Format (siehe testStructure/
    // testMultipleMeasures mit "beats":[]), daher ist das Weglassen hier unkritisch fuer
    // Task 4; vollstaendiges Auffuellen mit Pausen waere ggf. Aufgabe eines spaeteren Tasks.
    //
    // Weitere per Roundtrip-Probe verifizierte Abweichung: Das GP5-Format speichert die Noten
    // eines Akkord-Beats nicht in Einfuege-Reihenfolge, sondern (beim Wiedereinlesen) sortiert
    // nach Saitennummer aufsteigend. RoundTripTest sucht die Tremolo-Picking-Note deshalb ueber
    // ihre Saitennummer statt per Listenindex 0.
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

            TGBeat beat = factory.newBeat();
            beat.setPreciseStart(tick);
            measureManager.addBeat(measure, beat);

            @SuppressWarnings("unchecked")
            List<Object> notesJson = (List<Object>) beatJson.get("notes");
            for (Object noteObj : notesJson) {
                @SuppressWarnings("unchecked")
                Map<String, Object> noteJson = (Map<String, Object>) noteObj;
                TGNote note = factory.newNote();
                note.setString(((Double) noteJson.get("string")).intValue());
                note.setValue(((Double) noteJson.get("fret")).intValue());

                measureManager.addNoteWithoutControl(beat, note, duration, 0);
                applyEffects(factory, measureManager, note, noteJson);
            }

            tick += duration.getPreciseTime();
            tickCursor.put(cursorKey, tick);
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
