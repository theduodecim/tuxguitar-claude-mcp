import { describe, it, expect, vi, beforeEach } from "vitest";

const mocks = vi.hoisted(() => ({
  execFile: vi.fn(),
  writeFile: vi.fn(),
  mkdir: vi.fn(),
}));

vi.mock("node:child_process", () => ({ execFile: mocks.execFile }));
vi.mock("node:fs/promises", () => ({ writeFile: mocks.writeFile, mkdir: mocks.mkdir }));

import { BridgeClient } from "../src/bridge-client.js";

describe("BridgeClient", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.writeFile.mockResolvedValue(undefined);
    mocks.mkdir.mockResolvedValue(undefined);
  });

  const options = {
    javaBin: "C:\\fake\\java.exe",
    writerJar: "C:\\fake\\writer.jar",
    tuxguitarLib: "C:\\fake\\tuxguitar-lib.jar",
    tuxguitarGtpPlugin: "C:\\fake\\tuxguitar-gtp.jar",
    tuxguitarGmUtils: "C:\\fake\\tuxguitar-gm-utils.jar",
    workDir: "C:\\fake\\work",
  };

  it("pings by invoking Main with --ping", async () => {
    mocks.execFile.mockImplementation((_bin: string, _args: string[], cb: any) => {
      cb(null, "ok\n", "");
    });

    const client = new BridgeClient(options);
    const result = await client.ping();

    expect(result).toBe("ok");
    expect(mocks.execFile).toHaveBeenCalledWith(
      options.javaBin,
      [
        "-cp",
        [options.writerJar, options.tuxguitarLib, options.tuxguitarGtpPlugin, options.tuxguitarGmUtils].join(";"),
        "app.tuxguitarmcp.writer.Main",
        "--ping",
      ],
      expect.any(Function)
    );
  });

  it("writes song.json and invokes Main with input/output paths", async () => {
    mocks.execFile.mockImplementation((_bin: string, _args: string[], cb: any) => {
      cb(null, "written: out.gp5\n", "");
    });

    const client = new BridgeClient(options);
    const result = await client.saveSong({ title: "X" }, "out.gp5");

    expect(result).toBe("written: out.gp5");
    expect(mocks.writeFile).toHaveBeenCalledWith(
      "C:\\fake\\work\\song.json",
      JSON.stringify({ title: "X" }),
      "utf-8"
    );
  });

  it("creates the output directory before invoking Main", async () => {
    mocks.execFile.mockImplementation((_bin: string, _args: string[], cb: any) => {
      cb(null, "written\n", "");
    });

    const client = new BridgeClient(options);
    await client.saveSong({ title: "X" }, "C:\\fake\\out\\nested\\song.gp5");

    expect(mocks.mkdir).toHaveBeenCalledWith("C:\\fake\\out\\nested", { recursive: true });
  });

  it("rejects with stderr text when the process fails", async () => {
    mocks.execFile.mockImplementation((_bin: string, _args: string[], cb: any) => {
      cb(new Error("exit 1"), "", "java.lang.IllegalArgumentException: Unbekannte Dauer: bogus\n");
    });

    const client = new BridgeClient(options);
    await expect(client.ping()).rejects.toThrow("Unbekannte Dauer: bogus");
  });
});
