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
