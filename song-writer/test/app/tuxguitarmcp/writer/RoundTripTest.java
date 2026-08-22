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
