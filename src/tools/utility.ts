import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import type { BridgeClient } from "../bridge-client.js";
import { textResult } from "../mcp-result.js";

export function registerUtilityTools(server: McpServer, bridge: BridgeClient): void {
  server.registerTool(
    "tuxguitar_ping",
    {
      description: "Prueft, ob Java und das song-writer-Tool erreichbar sind.",
      inputSchema: {},
    },
    async () => textResult(await bridge.ping())
  );
}
