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
