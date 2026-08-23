export type DurationLabel = "whole" | "half" | "quarter" | "eighth" | "16th" | "32nd" | "64th";

export interface NoteSpec {
  string: number;
  fret: number;
  palmMute?: boolean;
  tremoloPicking?: boolean;
  deadNote?: boolean;
  ghostNote?: boolean;
  slide?: boolean;
  hammer?: boolean;
  letRing?: boolean;
  staccato?: boolean;
  harmonic?: "natural" | "artificial";
  bendSemitones?: number;
}

export interface BeatSpec {
  trackId: string;
  measureIndex: number;
  duration: DurationLabel;
  dotted?: boolean;
  notes: NoteSpec[];
}

export interface TrackSpec {
  id: string;
  name: string;
  tuning: number[];
}

export interface MeasureSpec {
  index: number;
  timeSignature: [number, number];
  tempo?: number;
}

export interface SongState {
  title: string;
  artist: string;
  tracks: TrackSpec[];
  measures: MeasureSpec[];
  beats: BeatSpec[];
}

let state: SongState = emptyState();

function emptyState(): SongState {
  return { title: "", artist: "", tracks: [], measures: [], beats: [] };
}

export function resetSong(title = "", artist = ""): SongState {
  state = { title, artist, tracks: [], measures: [], beats: [] };
  return state;
}

export function getState(): SongState {
  return state;
}

export function setSongInfo(title?: string, artist?: string): SongState {
  if (title !== undefined) state.title = title;
  if (artist !== undefined) state.artist = artist;
  return state;
}

export function createTrack(name: string, tuning: number[]): TrackSpec {
  const track: TrackSpec = { id: `track-${state.tracks.length + 1}`, name, tuning };
  state.tracks.push(track);
  return track;
}

export function findTrack(trackId: string): TrackSpec {
  const track = state.tracks.find((t) => t.id === trackId);
  if (!track) {
    throw new Error(`Unbekannte track_id: ${trackId}`);
  }
  return track;
}

export function setTuning(trackId: string, tuning: number[]): TrackSpec {
  const track = findTrack(trackId);
  track.tuning = tuning;
  return track;
}

export function addMeasure(timeSignature: [number, number], tempo?: number): MeasureSpec {
  const measure: MeasureSpec = { index: state.measures.length, timeSignature, tempo };
  state.measures.push(measure);
  return measure;
}

export function findMeasure(measureIndex: number): MeasureSpec {
  const measure = state.measures.find((m) => m.index === measureIndex);
  if (!measure) {
    throw new Error(`Unbekannter measure_index: ${measureIndex}`);
  }
  return measure;
}

export function setTempo(measureIndex: number, bpm: number): MeasureSpec {
  const measure = findMeasure(measureIndex);
  measure.tempo = bpm;
  return measure;
}

export function setTimeSignature(measureIndex: number, timeSignature: [number, number]): MeasureSpec {
  const measure = findMeasure(measureIndex);
  measure.timeSignature = timeSignature;
  return measure;
}

export function addBeats(
  trackId: string,
  measureIndex: number,
  beats: Array<Omit<BeatSpec, "trackId" | "measureIndex">>
): void {
  const track = findTrack(trackId);
  findMeasure(measureIndex);
  // Erst alles pruefen, dann erst einfuegen: eine Note mit einer Saite ausserhalb der
  // Stimmung wird von TuxGuitar beim Schreiben still verworfen (der ganze Beat fehlt dann
  // in der .gp5-Datei), ohne dass der Java-Prozess einen Fehler meldet.
  for (const beat of beats) {
    for (const note of beat.notes) {
      if (note.string < 1 || note.string > track.tuning.length) {
        throw new Error(
          `Saite ${note.string} existiert nicht im Track ${trackId}: erlaubt sind 1 bis ${track.tuning.length}`
        );
      }
    }
  }
  for (const beat of beats) {
    state.beats.push({ trackId, measureIndex, ...beat });
  }
}

export function clearMeasure(trackId: string, measureIndex: number): void {
  state.beats = state.beats.filter((b) => !(b.trackId === trackId && b.measureIndex === measureIndex));
}
