import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { textResult } from "../mcp-result.js";
import { addBeats, clearMeasure } from "../song-state.js";

const durationSchema = z.enum(["whole", "half", "quarter", "eighth", "16th", "32nd", "64th"]);

const noteSchema = z.object({
  string: z.number().int().positive(),
  fret: z.number().int().nonnegative(),
  palmMute: z.boolean().optional(),
  tremoloPicking: z.boolean().optional(),
  deadNote: z.boolean().optional(),
  ghostNote: z.boolean().optional(),
  slide: z.boolean().optional(),
  hammer: z.boolean().optional(),
  letRing: z.boolean().optional(),
  staccato: z.boolean().optional(),
  harmonic: z.enum(["natural", "artificial"]).optional(),
  bendSemitones: z.number().int().optional(),
});

const beatSchema = z.object({
  duration: durationSchema,
  dotted: z.boolean().optional(),
  notes: z.array(noteSchema),
});

export function registerNoteTools(server: McpServer): void {
  server.registerTool(
    "add_beats",
    {
      description: "Fuegt eine geordnete Liste von Beats (rhythmische Slots mit Noten) in einen Takt eines Tracks ein.",
      inputSchema: {
        track_id: z.string(),
        measure_index: z.number().int().nonnegative(),
        beats: z.array(beatSchema),
      },
    },
    async ({ track_id, measure_index, beats }) => {
      addBeats(track_id, measure_index, beats);
      return textResult({ added: beats.length });
    }
  );

  server.registerTool(
    "clear_measure",
    {
      description: "Entfernt alle Beats eines Tracks in einem bestimmten Takt.",
      inputSchema: { track_id: z.string(), measure_index: z.number().int().nonnegative() },
    },
    async ({ track_id, measure_index }) => {
      clearMeasure(track_id, measure_index);
      return textResult({ cleared: true });
    }
  );
}
