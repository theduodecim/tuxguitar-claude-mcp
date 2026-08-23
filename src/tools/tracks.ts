import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { textResult } from "../mcp-result.js";
import { createTrack, setTuning, getState } from "../song-state.js";

export function registerTrackTools(server: McpServer): void {
  server.registerTool(
    "create_track",
    {
      description: "Legt einen neuen Track (Gitarre/Bass) mit Tuning an.",
      inputSchema: { name: z.string(), tuning: z.array(z.number().int()) },
    },
    async ({ name, tuning }) => textResult(createTrack(name, tuning))
  );

  server.registerTool(
    "list_tracks",
    {
      description: "Listet alle Tracks des aktuellen Songs.",
      inputSchema: {},
    },
    async () => textResult(getState().tracks)
  );

  server.registerTool(
    "set_tuning",
    {
      description: "Aendert das Tuning eines bestehenden Tracks.",
      inputSchema: { track_id: z.string(), tuning: z.array(z.number().int()) },
    },
    async ({ track_id, tuning }) => textResult(setTuning(track_id, tuning))
  );
}
