import { execFile } from "node:child_process";
import { mkdir, writeFile } from "node:fs/promises";
import path from "node:path";

export interface BridgeClientOptions {
  javaBin: string;
  writerJar: string;
  tuxguitarLib: string;
  tuxguitarGtpPlugin: string;
  tuxguitarGmUtils: string;
  workDir: string;
}

export class BridgeClient {
  constructor(private readonly options: BridgeClientOptions) {}

  async ping(): Promise<string> {
    return this.run(["--ping"]);
  }

  async saveSong(song: unknown, outputPath: string): Promise<string> {
    const jsonPath = path.join(this.options.workDir, "song.json");
    await writeFile(jsonPath, JSON.stringify(song), "utf-8");
    // Sonst schlaegt der FileOutputStream in Main.java mit einer rohen
    // java.io.FileNotFoundException auf, die als Stacktrace beim MCP-Aufrufer landet.
    await mkdir(path.dirname(outputPath), { recursive: true });
    return this.run([jsonPath, outputPath]);
  }

  private classpath(): string {
    const { writerJar, tuxguitarLib, tuxguitarGtpPlugin, tuxguitarGmUtils } = this.options;
    return [writerJar, tuxguitarLib, tuxguitarGtpPlugin, tuxguitarGmUtils].join(";");
  }

  private run(args: string[]): Promise<string> {
    return new Promise((resolve, reject) => {
      execFile(
        this.options.javaBin,
        ["-cp", this.classpath(), "app.tuxguitarmcp.writer.Main", ...args],
        (error, stdout, stderr) => {
          if (error) {
            reject(new Error(stderr.trim() || error.message));
            return;
          }
          resolve(stdout.trim());
        }
      );
    });
  }
}
