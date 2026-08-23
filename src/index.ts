import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { mkdirSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { BridgeClient } from "./bridge-client.js";
import { registerSongTools } from "./tools/song.js";
import { registerTrackTools } from "./tools/tracks.js";
import { registerMeasureTools } from "./tools/measures.js";
import { registerNoteTools } from "./tools/notes.js";
import { registerUtilityTools } from "./tools/utility.js";

const TUXGUITAR_HOME = process.env.TUXGUITAR_HOME ?? "C:\\Program Files\\tuxguitar";
const moduleDir = path.dirname(fileURLToPath(import.meta.url));

const workDir = path.join(os.tmpdir(), "tuxguitar-mcp");
mkdirSync(workDir, { recursive: true });

const bridge = new BridgeClient({
  javaBin: path.join(TUXGUITAR_HOME, "jre", "bin", "java.exe"),
  writerJar: path.join(moduleDir, "..", "song-writer", "dist", "tuxguitar-song-writer.jar"),
  tuxguitarLib: path.join(TUXGUITAR_HOME, "lib", "tuxguitar-lib.jar"),
  tuxguitarGtpPlugin: path.join(TUXGUITAR_HOME, "share", "plugins", "tuxguitar-gtp.jar"),
  tuxguitarGmUtils: path.join(TUXGUITAR_HOME, "lib", "tuxguitar-gm-utils.jar"),
  workDir,
});

const server = new McpServer({ name: "tuxguitar-claude-mcp", version: "0.1.0" });

registerSongTools(server, bridge);
registerTrackTools(server);
registerMeasureTools(server);
registerNoteTools(server);
registerUtilityTools(server, bridge);

async function main(): Promise<void> {
  const transport = new StdioServerTransport();
  await server.connect(transport);
}

main().catch((err) => {
  console.error("tuxguitar-claude-mcp failed to start:", err);
  process.exit(1);
});
