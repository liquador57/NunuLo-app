// Tests for the identify gate. Run with: node --test supabase/functions/identify/gate.test.ts
import { test } from "node:test";
import assert from "node:assert/strict";
import { classify } from "./gate.ts";

test("binaryFalseIsNotPlant", () => assert.equal(classify({ probability: 0.9, binary: false }, 0.9), "not_plant"));
test("lowProbabilityWithoutBinaryIsNotPlant", () => assert.equal(classify({ probability: 0.49 }, 0.9), "not_plant"));
test("plantProbabilityAtThresholdPasses", () => assert.equal(classify({ probability: 0.5 }, 0.9), "identified"));
test("binaryTrueWinsOverProbability", () => assert.equal(classify({ probability: 0.3, binary: true }, 0.9), "identified"));
test("missingIsPlantUsesConfidenceOnly", () => {
  assert.equal(classify(null, 0.9), "identified");
  assert.equal(classify(undefined, 0.05), "unsure");
});
// The two requests from 5 Nov 2026 (a photo of a microphone) had these top confidences.
test("microphonePhotosAreGated", () => {
  assert.equal(classify({ binary: true }, 0.0442), "unsure");
  assert.equal(classify({ binary: true }, 0.0248), "unsure");
});
test("confidenceAtFloorPasses", () => assert.equal(classify({ binary: true }, 0.2), "identified"));
test("justUnderFloorIsUnsure", () => assert.equal(classify({ binary: true }, 0.1999), "unsure"));
test("noSuggestionsIsUnsure", () => assert.equal(classify({ binary: true }, null), "unsure"));
test("notPlantIsCheckedBeforeConfidence", () => assert.equal(classify({ binary: false }, null), "not_plant"));
