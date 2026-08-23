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
