package app.tuxguitarmcp.writer;

import app.tuxguitar.io.base.TGSongReaderHandle;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.gtp.GP5InputStream;
import app.tuxguitar.io.gtp.GP5OutputStream;
import app.tuxguitar.io.gtp.GTPSettings;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGDuration;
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
        testMultipleMeasures();
        testNotesAndEffects();
        testRemainingEffects();
        testBeatsAcrossMeasures();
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

    @SuppressWarnings("unchecked")
    private static void testMultipleMeasures() throws Exception {
        String json = "{" +
            "\"title\":\"Multi-Measure Song\",\"artist\":\"Claude\"," +
            "\"tracks\":[{\"id\":\"t1\",\"name\":\"Guitar\",\"tuning\":[64,59,55,50,45,40]}]," +
            "\"measures\":[" +
                "{\"index\":0,\"timeSignature\":[4,4],\"tempo\":180}," +
                "{\"index\":1,\"timeSignature\":[3,4],\"tempo\":120}," +
                "{\"index\":2,\"timeSignature\":[6,8],\"tempo\":90}" +
            "]," +
            "\"beats\":[]" +
            "}";
        TGFactory factory = new TGFactory();
        TGSong song = SongBuilder.build(factory, (Map<String, Object>) Json.parse(json));

        TGFactory readFactory = new TGFactory();
        TGSong readBack = roundTrip(factory, song, readFactory);

        check(readBack.countMeasureHeaders() == 3, "Erwartet 3 Takte, war " + readBack.countMeasureHeaders());

        int[][] expectedTimeSignatures = {{4, 4}, {3, 4}, {6, 8}};
        int[] expectedTempos = {180, 120, 90};
        for (int i = 0; i < 3; i++) {
            TGMeasureHeader header = readBack.getMeasureHeader(i);
            check(header.getTimeSignature().getNumerator() == expectedTimeSignatures[i][0],
                "Takt " + i + ": Taktart-Zaehler falsch: " + header.getTimeSignature().getNumerator());
            check(header.getTimeSignature().getDenominator().getValue() == expectedTimeSignatures[i][1],
                "Takt " + i + ": Taktart-Nenner falsch: " + header.getTimeSignature().getDenominator().getValue());
            check(header.getTempo().getQuarterValue() == expectedTempos[i],
                "Takt " + i + ": Tempo falsch: " + header.getTempo().getQuarterValue());
        }
    }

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
        // GP5 speichert Akkord-Noten nicht in Einfuege-, sondern in Saitenreihenfolge;
        // die Tremolo-Picking-Note wird deshalb ueber ihre Saitennummer gesucht statt per Index 0.
        app.tuxguitar.song.models.TGNote tremoloNote = null;
        for (int i = 0; i < beat3.getVoice(0).countNotes(); i++) {
            app.tuxguitar.song.models.TGNote candidate = beat3.getVoice(0).getNote(i);
            if (candidate.getString() == 6) {
                tremoloNote = candidate;
            }
        }
        check(tremoloNote != null && tremoloNote.getEffect().isTremoloPicking(), "Tremolo-Picking nicht erhalten");
    }

    // Deckt die restlichen Effekt-Flags ab, die testNotesAndEffects nicht prueft:
    // ghostNote, slide, hammer, letRing, staccato, harmonic (natural/artificial), bendSemitones.
    // Jeweils ein Beat mit genau einer Note, damit kein Akkord-Reihenfolge-Effekt (siehe
    // testNotesAndEffects) die Zuordnung verfaelschen kann.
    @SuppressWarnings("unchecked")
    private static void testRemainingEffects() throws Exception {
        String json = "{" +
            "\"title\":\"Riff 2\",\"artist\":\"\"," +
            "\"tracks\":[{\"id\":\"t1\",\"name\":\"Guitar\",\"tuning\":[64,59,55,50,45,40]}]," +
            "\"measures\":[{\"index\":0,\"timeSignature\":[4,4],\"tempo\":180}]," +
            "\"beats\":[" +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":5,\"ghostNote\":true}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":5,\"slide\":true}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":5,\"hammer\":true}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":5,\"letRing\":true}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":5,\"staccato\":true}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":12,\"harmonic\":\"natural\"}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":5,\"harmonic\":\"artificial\"}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"eighth\",\"notes\":[{\"string\":6,\"fret\":5,\"bendSemitones\":2}]}" +
            "]}";
        TGFactory factory = new TGFactory();
        TGSong song = SongBuilder.build(factory, (Map<String, Object>) Json.parse(json));
        TGFactory readFactory = new TGFactory();
        TGSong readBack = roundTrip(factory, song, readFactory);

        TGTrack track = readBack.getTrack(0);
        app.tuxguitar.song.models.TGMeasure measure = track.getMeasure(0);
        check(measure.countBeats() == 8, "Erwartet 8 Beats, war " + measure.countBeats());

        app.tuxguitar.song.models.TGNoteEffect ghostEffect = measure.getBeat(0).getVoice(0).getNote(0).getEffect();
        check(ghostEffect.isGhostNote(), "Ghost-Note nicht erhalten");

        app.tuxguitar.song.models.TGNoteEffect slideEffect = measure.getBeat(1).getVoice(0).getNote(0).getEffect();
        check(slideEffect.isSlide(), "Slide nicht erhalten");

        app.tuxguitar.song.models.TGNoteEffect hammerEffect = measure.getBeat(2).getVoice(0).getNote(0).getEffect();
        check(hammerEffect.isHammer(), "Hammer nicht erhalten");

        app.tuxguitar.song.models.TGNoteEffect letRingEffect = measure.getBeat(3).getVoice(0).getNote(0).getEffect();
        check(letRingEffect.isLetRing(), "Let-Ring nicht erhalten");

        app.tuxguitar.song.models.TGNoteEffect staccatoEffect = measure.getBeat(4).getVoice(0).getNote(0).getEffect();
        check(staccatoEffect.isStaccato(), "Staccato nicht erhalten");

        app.tuxguitar.song.models.TGNoteEffect naturalHarmonicEffect = measure.getBeat(5).getVoice(0).getNote(0).getEffect();
        check(naturalHarmonicEffect.isHarmonic() && naturalHarmonicEffect.getHarmonic().isNatural(),
            "Natuerliches Flageolett nicht erhalten");

        app.tuxguitar.song.models.TGNoteEffect artificialHarmonicEffect = measure.getBeat(6).getVoice(0).getNote(0).getEffect();
        check(artificialHarmonicEffect.isHarmonic() && artificialHarmonicEffect.getHarmonic().isArtificial(),
            "Kuenstliches Flageolett nicht erhalten");

        app.tuxguitar.song.models.TGNoteEffect bendEffect = measure.getBeat(7).getVoice(0).getNote(0).getEffect();
        check(bendEffect.isBend(), "Bend nicht erhalten");
        java.util.List<app.tuxguitar.song.models.effects.TGEffectBend.BendPoint> bendPoints = bendEffect.getBend().getPoints();
        check(bendPoints.size() == 2, "Erwartet 2 Bend-Punkte, war " + bendPoints.size());
        check(bendPoints.get(bendPoints.size() - 1).getValue() == 2, "Bend-Wert falsch: " + bendPoints.get(bendPoints.size() - 1).getValue());
    }

    // Regressionstest fuer die Beat-Platzierung jenseits von Takt 0. Zwei Fehler konnten sich
    // hier gegenseitig verstecken: addNewMeasure legt in jedem Takt ab Index 1 auf jeder Spur
    // bereits einen ganztaktigen Pausen-Beat an, und der Tick-Cursor startete pro Takt bei 0,
    // obwohl setPreciseStart/getPreciseStart eine ueber den ganzen Song absolute Skala sind.
    // Der Test prueft deshalb nicht nur, dass Noten irgendwo ankommen, sondern den exakten
    // Beat-Count je Takt und den exakten Start-Tick jedes Beats in Takt 1.
    @SuppressWarnings("unchecked")
    private static void testBeatsAcrossMeasures() throws Exception {
        String json = "{" +
            "\"title\":\"Two Bars\",\"artist\":\"\"," +
            "\"tracks\":[{\"id\":\"t1\",\"name\":\"Guitar\",\"tuning\":[64,59,55,50,45,40]}]," +
            "\"measures\":[" +
                "{\"index\":0,\"timeSignature\":[4,4],\"tempo\":120}," +
                "{\"index\":1,\"timeSignature\":[4,4],\"tempo\":120}" +
            "]," +
            "\"beats\":[" +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"quarter\",\"notes\":[{\"string\":6,\"fret\":1}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"quarter\",\"notes\":[{\"string\":6,\"fret\":2}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"quarter\",\"notes\":[{\"string\":6,\"fret\":3}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":0,\"duration\":\"quarter\",\"notes\":[{\"string\":6,\"fret\":4}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":1,\"duration\":\"quarter\",\"notes\":[{\"string\":5,\"fret\":5}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":1,\"duration\":\"quarter\",\"notes\":[{\"string\":5,\"fret\":6}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":1,\"duration\":\"quarter\",\"notes\":[{\"string\":5,\"fret\":7}]}," +
                "{\"trackId\":\"t1\",\"measureIndex\":1,\"duration\":\"quarter\",\"notes\":[{\"string\":5,\"fret\":8}]}" +
            "]}";
        TGFactory factory = new TGFactory();
        TGSong song = SongBuilder.build(factory, (Map<String, Object>) Json.parse(json));
        TGFactory readFactory = new TGFactory();
        TGSong readBack = roundTrip(factory, song, readFactory);

        TGTrack track = readBack.getTrack(0);
        check(track.countMeasures() == 2, "Erwartet 2 Takte, war " + track.countMeasures());

        app.tuxguitar.song.models.TGMeasure measure0 = track.getMeasure(0);
        app.tuxguitar.song.models.TGMeasure measure1 = track.getMeasure(1);
        check(measure0.countBeats() == 4, "Takt 0: erwartet 4 Beats, war " + measure0.countBeats());
        check(measure1.countBeats() == 4, "Takt 1: erwartet 4 Beats, war " + measure1.countBeats());
        if (measure0.countBeats() < 4 || measure1.countBeats() < 4) {
            return;
        }

        // Auf der Lese-Seite wird bewusst die getStart()-Skala geprueft statt getPreciseStart():
        // GP5InputStream setzt an den eingelesenen Beats nur setStart(), getPreciseStart()
        // liefert dort null (der Rueckgabetyp ist Long, nicht long).
        TGDuration quarter = readFactory.newDuration();
        quarter.setValue(TGDuration.QUARTER);
        long quarterTicks = quarter.getTime();

        // Takt 1 muss exakt eine volle Taktlaenge nach Takt 0 beginnen.
        check(measure1.getStart() == measure0.getStart() + measure0.getLength(),
            "Takt 1 startet nicht direkt nach Takt 0: " + measure1.getStart()
                + " statt " + (measure0.getStart() + measure0.getLength()));

        for (int i = 0; i < 4; i++) {
            long expected0 = measure0.getStart() + i * quarterTicks;
            app.tuxguitar.song.models.TGBeat beat0 = measure0.getBeat(i);
            check(beat0.getStart() == expected0,
                "Takt 0, Beat " + i + ": Start-Tick " + beat0.getStart() + " statt " + expected0);
            checkSingleNote("Takt 0, Beat " + i, beat0, 6, i + 1);

            long expected1 = measure1.getStart() + i * quarterTicks;
            app.tuxguitar.song.models.TGBeat beat1 = measure1.getBeat(i);
            check(beat1.getStart() == expected1,
                "Takt 1, Beat " + i + ": Start-Tick " + beat1.getStart() + " statt " + expected1);
            checkSingleNote("Takt 1, Beat " + i, beat1, 5, i + 5);
        }
    }

    private static void checkSingleNote(String label, app.tuxguitar.song.models.TGBeat beat, int expectedString, int expectedFret) {
        int noteCount = beat.getVoice(0).countNotes();
        check(noteCount == 1, label + ": erwartet 1 Note, war " + noteCount);
        if (noteCount != 1) {
            return;
        }
        app.tuxguitar.song.models.TGNote note = beat.getVoice(0).getNote(0);
        check(note.getString() == expectedString && note.getValue() == expectedFret,
            label + ": falsche Note string=" + note.getString() + " fret=" + note.getValue()
                + " (erwartet string=" + expectedString + " fret=" + expectedFret + ")");
    }
}
