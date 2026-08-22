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
        for (int i = 0; i < tracksJson.size(); i++) {
            buildTrack(factory, songManager, song, i, (Map<String, Object>) tracksJson.get(i));
        }

        List<Object> measuresJson = (List<Object>) songJson.getOrDefault("measures", List.of());
        for (int i = 0; i < measuresJson.size(); i++) {
            buildMeasure(factory, songManager, song, i, (Map<String, Object>) measuresJson.get(i));
        }

        List<Object> beatsJson = (List<Object>) songJson.getOrDefault("beats", List.of());
        NoteBuilder.applyBeats(factory, songManager, song, beatsJson);

        return song;
    }

    private static void buildTrack(TGFactory factory, TGSongManager songManager, TGSong song, int index, Map<String, Object> trackJson) {
        // newSong() already creates one default track; reuse it for the first
        // JSON track instead of adding a second one on top of it.
        TGTrack track = (index == 0) ? song.getTrack(0) : songManager.addTrack(song);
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
        // newSong() already creates one default measure header; reuse it for
        // the first JSON measure, appending (cloning the last header) for the rest.
        if (index > 0) {
            songManager.addNewMeasure(song, song.countMeasureHeaders());
        }
        TGMeasureHeader header = song.getMeasureHeader(index);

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
