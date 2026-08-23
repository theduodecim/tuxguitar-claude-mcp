import { describe, it, expect, beforeEach } from "vitest";
import {
  resetSong,
  getState,
  setSongInfo,
  createTrack,
  setTuning,
  addMeasure,
  setTempo,
  setTimeSignature,
  addBeats,
  clearMeasure,
} from "../src/song-state.js";

describe("song-state", () => {
  beforeEach(() => {
    resetSong();
  });

  it("starts with an empty song", () => {
    expect(getState()).toEqual({ title: "", artist: "", tracks: [], measures: [], beats: [] });
  });

  it("sets song info", () => {
    setSongInfo("Riff Sketch", "Claude");
    expect(getState().title).toBe("Riff Sketch");
    expect(getState().artist).toBe("Claude");
  });

  it("creates tracks with sequential ids", () => {
    const t1 = createTrack("Guitar", [64, 59, 55, 50, 45, 40]);
    const t2 = createTrack("Bass", [40, 45, 50, 55]);
    expect(t1.id).toBe("track-1");
    expect(t2.id).toBe("track-2");
    expect(getState().tracks).toHaveLength(2);
  });

  it("updates tuning for an existing track", () => {
    const track = createTrack("Guitar", [64, 59, 55, 50, 45, 40]);
    setTuning(track.id, [62, 59, 55, 50, 45, 40]);
    expect(getState().tracks[0]!.tuning).toEqual([62, 59, 55, 50, 45, 40]);
  });

  it("throws for an unknown track_id", () => {
    expect(() => setTuning("nope", [40])).toThrow("Unbekannte track_id: nope");
  });

  it("adds measures with sequential indices", () => {
    const m1 = addMeasure([4, 4], 180);
    const m2 = addMeasure([6, 8]);
    expect(m1.index).toBe(0);
    expect(m2.index).toBe(1);
    expect(m2.tempo).toBeUndefined();
  });

  it("updates tempo and time signature for an existing measure", () => {
    addMeasure([4, 4], 180);
    setTempo(0, 200);
    setTimeSignature(0, [3, 4]);
    expect(getState().measures[0]).toEqual({ index: 0, timeSignature: [3, 4], tempo: 200 });
  });

  it("throws for an unknown measure_index", () => {
    expect(() => setTempo(5, 120)).toThrow("Unbekannter measure_index: 5");
  });

  it("adds and clears beats scoped to track and measure", () => {
    const track = createTrack("Guitar", [64, 59, 55, 50, 45, 40]);
    addMeasure([4, 4], 180);
    addBeats(track.id, 0, [{ duration: "16th", notes: [{ string: 6, fret: 0 }] }]);
    expect(getState().beats).toHaveLength(1);

    clearMeasure(track.id, 0);
    expect(getState().beats).toHaveLength(0);
  });
});
