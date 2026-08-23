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
