// The identify gate: decides whether a Plant.id answer may be shown as a species at all.
// It is a pure function with no Deno or network code, so the same file runs in the Edge Function and in the
// Node tests (gate.test.ts). The server is the only place this decision is made.

/** Below this "is it a plant?" probability the photo is treated as not a plant (when Plant.id sends no yes/no). */
export const PLANT_THRESHOLD = 0.5;
/** Below this confidence for the best suggestion, no species is named. Tuned only from the photo test set. */
export const MIN_CONFIDENCE = 0.2;

/** What the server tells the app: a species list, "not a plant", or "a plant, but too unclear to name". */
export type Outcome = "identified" | "not_plant" | "unsure";

/** Plant.id's `result.is_plant` object. Either field may be missing. */
export interface IsPlant {
  probability?: number | null;
  binary?: boolean | null;
}

/**
 * Checks, in order: is it a plant, then is the best suggestion confident enough.
 * [topProbability] is the first suggestion's probability, or null when Plant.id suggested nothing.
 */
export function classify(isPlant: IsPlant | null | undefined, topProbability: number | null): Outcome {
  // Plant.id's own yes/no answer wins; its probability is only used when that answer is missing.
  if (typeof isPlant?.binary === "boolean") {
    if (!isPlant.binary) return "not_plant";
  } else if (typeof isPlant?.probability === "number" && isPlant.probability < PLANT_THRESHOLD) {
    return "not_plant";
  }
  if (topProbability === null || topProbability < MIN_CONFIDENCE) return "unsure";
  return "identified";
}
