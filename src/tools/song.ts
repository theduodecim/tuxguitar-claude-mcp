import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import type { BridgeClient } from "../bridge-client.js";
import { textResult } from "../mcp-result.js";
import { resetSong, setSongInfo, getState } from "../song-state.js";

export function registerSongTools(server: McpServer, bridge: BridgeClient): void {
  server.registerTool(
    "new_song",
    {
      description: "Startet einen neuen, leeren Song (verwirft den aktuellen Zustand).",
      inputSchema: { title: z.string().optional(), artist: z.string().optional() },
    },
    async ({ title, artist }) => textResult(resetSong(title, artist))
  );

  server.registerTool(
    "set_song_info",
    {
      description: "Setzt Titel und/oder Interpret des aktuellen Songs.",
      inputSchema: { title: z.string().optional(), artist: z.string().optional() },
    },
    async ({ title, artist }) => textResult(setSongInfo(title, artist))
  );

  server.registerTool(
    "get_song",
    {
      description: "Gibt den aktuellen Song-Zustand als JSON zurueck.",
      inputSchema: {},
    },
    async () => textResult(getState())
  );

  server.registerTool(
    "save_song",
    {
      description: "Schreibt den aktuellen Song-Zustand als .gp5-Datei.",
      inputSchema: { path: z.string() },
    },
    async ({ path: outputPath }) => textResult(await bridge.saveSong(getState(), outputPath))
  );
}
