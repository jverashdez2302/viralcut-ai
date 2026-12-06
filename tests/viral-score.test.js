import test from "node:test";
import assert from "node:assert/strict";
import {
  SCORE_WEIGHTS, normalizeScoreBreakdown, computeScore, dedupeClips,
  filterByDuration, snapToWords, sortClips, normalizeClipDuration,
  normalizeJobMode, targetDurationSeconds, isShoutOnlyClip,
} from "../lib/viral-score.js";

test("los pesos de la fórmula suman 100", () => {
  const total = Object.values(SCORE_WEIGHTS).reduce((a, b) => a + b, 0);
  assert.equal(total, 100);
  assert.deepEqual(SCORE_WEIGHTS, { hook: 25, retention: 25, emotion: 20, surprise: 15, interaction: 10, clarity: 5 });
});

test("normalizeScoreBreakdown recorta a los pesos y score = suma", () => {
  const { breakdown, score } = normalizeScoreBreakdown({ hook: 99, retention: 25, emotion: 20, surprise: 15, interaction: 10, clarity: 5 });
  assert.equal(breakdown.hook, 25);
  assert.equal(score, 100);
  assert.equal(score, computeScore(breakdown));
});

test("normalizeScoreBreakdown sin desglose reparte el score sin inventar precisión", () => {
  const { breakdown, score } = normalizeScoreBreakdown({}, 74);
  assert.equal(score, 74);
  assert.equal(breakdown.estimated, true);
  assert.equal(computeScore(breakdown), 74);
});

test("dedupeClips elimina solapados y similares, conserva el de mayor score", () => {
  const clips = [
    { id: "a", start: 10, end: 40, score: 90, title: "La discusión en la casa", description: "pelea fuerte", hook: "" },
    { id: "b", start: 12, end: 38, score: 70, title: "La discusión en la casa", description: "pelea fuerte", hook: "" },
    { id: "c", start: 200, end: 230, score: 80, title: "Una confesión inesperada", description: "revela un secreto", hook: "" },
  ];
  const kept = dedupeClips(clips);
  assert.deepEqual(kept.map((c) => c.id), ["a", "c"]);
});

test("filterByDuration respeta 30/60/90 con tolerancia y auto 18-60", () => {
  const clips = [
    { start: 0, end: 30 }, { start: 0, end: 55 }, { start: 0, end: 90 }, { start: 0, end: 20 },
  ];
  assert.deepEqual(filterByDuration(clips, "30").map((c) => c.end), [30, 20]);
  assert.deepEqual(filterByDuration(clips, "60").map((c) => c.end), [55]);
  assert.deepEqual(filterByDuration(clips, "90").map((c) => c.end), [90]);
  assert.deepEqual(filterByDuration(clips, "auto").map((c) => c.end), [30, 55, 20]);
  assert.equal(normalizeClipDuration("45"), "auto");
  assert.equal(targetDurationSeconds("60"), 60);
  assert.equal(targetDurationSeconds("auto"), null);
});

test("normalizeJobMode acepta reality/standard y normaliza lo demás a standard (no 400)", () => {
  assert.equal(normalizeJobMode("reality"), "reality");
  assert.equal(normalizeJobMode("Reality"), "reality");
  assert.equal(normalizeJobMode("  reality  "), "reality");
  assert.equal(normalizeJobMode("standard"), "standard");
  assert.equal(normalizeJobMode(undefined), "standard");
  assert.equal(normalizeJobMode(null), "standard");
  assert.equal(normalizeJobMode(""), "standard");
  // Valor desconocido: se normaliza, no se rechaza (convención igual que
  // normalizeClipDuration → "auto").
  assert.equal(normalizeJobMode("turbo"), "standard");
  assert.equal(normalizeJobMode("reality-show"), "standard");
});

test("snapToWords no corta frases por la mitad", () => {
  const words = [
    { word: "hola", start: 10.0, end: 10.4 },
    { word: "mundo", start: 10.5, end: 11.0 },
    { word: "esto", start: 40.0, end: 40.4 },
  ];
  assert.deepEqual(snapToWords(10.2, 39.8, words), { start: 10.0, end: 40.4 });
});

test("sortClips ordena de mayor a menor score", () => {
  assert.deepEqual(sortClips([{ score: 10 }, { score: 90 }, { score: 50 }]).map((c) => c.score), [90, 50, 10]);
});

test("isShoutOnlyClip marca clips que son solo gritos sin contexto", () => {
  assert.equal(isShoutOnlyClip({ title: "¡¡¡AHHH!!!", description: "!!!", hook: "!!!" }), true);
  assert.equal(isShoutOnlyClip({ title: "La confesión que cambió la casa", description: "Revela un secreto guardado por años", hook: "Nadie esperaba esto" }), false);
});
