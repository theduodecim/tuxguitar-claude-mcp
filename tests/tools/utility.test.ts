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
