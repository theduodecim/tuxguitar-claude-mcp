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
