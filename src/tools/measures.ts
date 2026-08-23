import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { textResult } from "../mcp-result.js";
import { addMeasure, setTempo, setTimeSignature } from "../song-state.js";

const timeSignatureSchema = z.tuple([z.number().int().positive(), z.number().int().positive()]);

export function registerMeasureTools(server: McpServer): void {
  server.registerTool(
    "add_measure",
    {
      description: "Fuegt einen neuen Takt am Ende des Songs hinzu (Song-weit, gilt fuer alle Tracks).",
      inputSchema: { time_signature: timeSignatureSchema, tempo: z.number().int().positive().optional() },
    },
    async ({ time_signature, tempo }) => textResult(addMeasure(time_signature, tempo))
  );

  server.registerTool(
    "set_tempo",
    {
      description: "Setzt das Tempo (BPM) eines bestehenden Takts.",
      inputSchema: { measure_index: z.number().int().nonnegative(), bpm: z.number().int().positive() },
    },
    async ({ measure_index, bpm }) => textResult(setTempo(measure_index, bpm))
  );

  server.registerTool(
    "set_time_signature",
    {
      description: "Setzt die Taktart eines bestehenden Takts.",
      inputSchema: { measure_index: z.number().int().nonnegative(), time_signature: timeSignatureSchema },
    },
    async ({ measure_index, time_signature }) => textResult(setTimeSignature(measure_index, time_signature))
  );
}
