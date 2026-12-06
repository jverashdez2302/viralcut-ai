import test from "node:test";
import assert from "node:assert/strict";
import {
  analyzeTranscriptLocal, scoreWindowText, adjustForLoudness,
  applyRealityAdjustment, REALITY_MARKERS,
} from "../lib/local-analysis.js";

const TRANSCRIPT = {
  text: "No me digas eso. Yo te dije la verdad desde el principio. Te tengo que confesar algo que nunca le dije a nadie. Jajaja, qué risa, loco. ¿En serio? No lo puedo creer.",
  words: [
    { word: "No", start: 0, end: 0.4 }, { word: "me", start: 0.4, end: 0.6 },
    { word: "digas", start: 0.6, end: 0.9 }, { word: "eso.", start: 0.9, end: 1.2 },
    { word: "Yo", start: 2, end: 2.2 }, { word: "te", start: 2.2, end: 2.4 },
    { word: "dije", start: 2.4, end: 2.7 }, { word: "la", start: 2.7, end: 2.9 },
    { word: "verdad", start: 2.9, end: 3.3 }, { word: "desde", start: 3.3, end: 3.6 },
    { word: "el", start: 3.6, end: 3.8 }, { word: "principio.", start: 3.8, end: 4.3 },
    { word: "Te", start: 5, end: 5.2 }, { word: "tengo", start: 5.2, end: 5.5 },
    { word: "que", start: 5.5, end: 5.7 }, { word: "confesar", start: 5.7, end: 6.2 },
    { word: "algo", start: 6.2, end: 6.5 }, { word: "que", start: 6.5, end: 6.7 },
    { word: "nunca", start: 6.7, end: 7 }, { word: "le", start: 7, end: 7.2 },
    { word: "dije", start: 7.2, end: 7.5 }, { word: "a", start: 7.5, end: 7.6 },
    { word: "nadie.", start: 7.6, end: 8.1 },
    { word: "Jajaja,", start: 9, end: 9.5 }, { word: "qué", start: 9.5, end: 9.7 },
    { word: "risa,", start: 9.7, end: 10 }, { word: "loco.", start: 10, end: 10.4 },
    { word: "¿En", start: 11, end: 11.3 }, { word: "serio?", start: 11.3, end: 11.7 },
    { word: "No", start: 12, end: 12.2 }, { word: "lo", start: 12.2, end: 12.4 },
    { word: "puedo", start: 12.4, end: 12.7 }, { word: "creer.", start: 12.7, end: 13.1 },
  ],
  segments: [
    { text: "No me digas eso. Yo te dije la verdad desde el principio.", start: 0, end: 4.3 },
    { text: "Te tengo que confesar algo que nunca le dije a nadie.", start: 5, end: 8.1 },
    { text: "Jajaja, qué risa, loco.", start: 9, end: 10.4 },
    { text: "¿En serio? No lo puedo creer.", start: 11, end: 13.1 },
  ],
};

test("scoreWindowText respeta los pesos de Juan (25/25/20/15/10/5)", () => {
  const b = scoreWindowText("No me digas eso. Yo te dije la verdad desde el principio. ¿Tú crees que pasó de verdad?");
  assert.ok(b.hook >= 0 && b.hook <= 25);
  assert.ok(b.retention >= 0 && b.retention <= 25);
  assert.ok(b.emotion >= 0 && b.emotion <= 20);
  assert.ok(b.surprise >= 0 && b.surprise <= 15);
  assert.ok(b.interaction >= 0 && b.interaction <= 10);
  assert.ok(b.clarity >= 0 && b.clarity <= 5);
  // Una discusión con pregunta y sorpresa debe puntuar más que texto plano.
  const plain = scoreWindowText("El video muestra una casa grande con un jardín y una puerta de madera.");
  assert.ok(b.hook + b.surprise > plain.hook + plain.surprise);
});

test("analyzeTranscriptLocal detecta clips con desglose y motivo, sin GPT", () => {
  const clips = analyzeTranscriptLocal(TRANSCRIPT, 42, "auto");
  assert.ok(clips.length >= 1);
  for (const c of clips) {
    assert.equal(c.score, Object.values(c.scoreBreakdown).reduce((a, v) => a + v, 0));
    assert.ok(c.score >= 0 && c.score <= 100);
    assert.match(c.reason, /Modo local/);
    assert.ok(c.title.length > 0 && c.description.length > 0);
    assert.ok(c.end > c.start);
  }
  // Ordenados de mayor a menor.
  for (let i = 1; i < clips.length; i++) assert.ok(clips[i - 1].score >= clips[i].score);
});

test("analyzeTranscriptLocal sin diálogo lanza error honesto", () => {
  assert.throws(
    () => analyzeTranscriptLocal({ text: "   ", words: [], segments: [] }, 30, "auto"),
    /No se detectó diálogo/
  );
});

test("adjustForLoudness no premia un grito sin contenido", () => {
  const base = { hook: 10, retention: 10, emotion: 18, surprise: 12, interaction: 5, clarity: 3 };
  const out = adjustForLoudness(base, -10, false);
  assert.ok(out.emotion <= 5 && out.surprise <= 5);
  const withContent = adjustForLoudness(base, -10, true);
  assert.equal(withContent.emotion, 20); // refuerzo con tope
});

// --- Modo reality ---------------------------------------------------------

// Construye una transcripción sintética: cada frase es un segmento (turno
// de palabra) con palabras de 0,3 s y pausas de 0,8 s entre segmentos.
function buildTranscript(sentences) {
  const words = [];
  const segments = [];
  let t = 0;
  for (const s of sentences) {
    const start = +t.toFixed(2);
    for (const w of s.split(/\s+/)) {
      words.push({ word: w, start: +t.toFixed(2), end: +(t + 0.3).toFixed(2) });
      t += 0.35;
    }
    segments.push({ text: s, start, end: +t.toFixed(2) });
    t += 0.8;
  }
  return { text: sentences.join(" "), words, segments };
}

// Misma estructura (5 turnos, misma duración aproximada): una con
// marcadores dominicanos y de reality, otra neutra sin ellos.
const REALITY_SENTENCES = [
  "No me digas, qué lo que, tiguere, dime a ver qué fue lo que pasó anoche en la casa.",
  "Te lo dije, eso no es así, tú no sabes lo que estás diciendo.",
  "¿Tú crees que yo me voy a quedar callado con esa vaina?",
  "Te reto a que lo digas otra vez delante de todo el mundo, jajaja, qué risa.",
  "No me jodas, eso es mentira, todo el mundo lo vio.",
];
const NEUTRAL_SENTENCES = [
  "Dime qué ocurrió anoche en la casa con todos.",
  "Eso no es correcto, no tienes la información completa.",
  "¿Crees que yo me voy a quedar en silencio con esa situación?",
  "Te pido que lo repitas otra vez delante de todo el mundo, por favor.",
  "No es verdad, eso es mentira, todo el mundo lo vio.",
];

test("applyRealityAdjustment premia marcadores reales y no cambia texto sin ellos", () => {
  const base = { hook: 10, retention: 10, emotion: 10, surprise: 5, interaction: 5, clarity: 3 };
  const text = "Qué lo que, tiguere. Dime a ver, ¿tú crees que eso pasó? Te reto a que lo digas otra vez. Jajaja, qué risa. No me jodas, eso no es así.";
  const out = applyRealityAdjustment(base, text, 3);
  assert.ok(out.hook > base.hook, "jerga en la primera frase → gancho");
  assert.ok(out.emotion > base.emotion, "jerga + risa → emoción");
  assert.ok(out.interaction > base.interaction, "pregunta + reto con turnos → interacción");
  assert.ok(out.retention > base.retention, "3 turnos → retención");
  assert.ok(out.surprise > base.surprise, "enfrentamiento → sorpresa");
  assert.equal(out.clarity, base.clarity, "claridad no es componente reality");
  const total = Object.values(out).reduce((a, b) => a + b, 0);
  assert.ok(total <= 100);
  // Texto sin marcadores: sin cambios.
  const plain = applyRealityAdjustment(base, "El video muestra una casa grande con un jardín y una puerta de madera.", 1);
  assert.deepEqual(plain, base);
  // Con el desglose al máximo, los bonos no superan los pesos canónicos.
  const maxed = { hook: 25, retention: 25, emotion: 20, surprise: 15, interaction: 10, clarity: 5 };
  assert.deepEqual(applyRealityAdjustment(maxed, text, 5), maxed);
  // Las listas de marcadores son explícitas y están en el código.
  assert.ok(REALITY_MARKERS.slang.includes("que lo que"));
  assert.ok(REALITY_MARKERS.slang.includes("tiguere"));
  assert.ok(REALITY_MARKERS.challenge.includes("te reto"));
  assert.ok(REALITY_MARKERS.laughter.includes("jaja"));
});

test("analyzeTranscriptLocal con mode=reality puntúa igual o mejor que standard y lo declara", () => {
  const tx = buildTranscript(REALITY_SENTENCES);
  const std = analyzeTranscriptLocal(tx, 60, "auto");
  const rea = analyzeTranscriptLocal(tx, 60, "auto", null, "reality");
  assert.ok(rea.length >= 1);
  assert.ok(rea[0].score >= std[0].score, "reality no baja la puntuación del mismo texto");
  assert.equal(rea[0].mode, "reality");
  assert.equal(std[0].mode, "standard");
  assert.match(rea[0].reason, /reality/);
  assert.match(std[0].reason, /Modo local/);
  for (const c of rea) {
    assert.ok(c.score >= 0 && c.score <= 100);
    assert.equal(c.score, Object.values(c.scoreBreakdown).reduce((a, v) => a + v, 0));
  }
});

test("en modo reality, la transcripción con marcadores puntúa igual o mejor que la misma sin ellos", () => {
  const withMarkers = analyzeTranscriptLocal(buildTranscript(REALITY_SENTENCES), 60, "auto", null, "reality");
  const neutral = analyzeTranscriptLocal(buildTranscript(NEUTRAL_SENTENCES), 60, "auto", null, "reality");
  assert.ok(withMarkers.length >= 1 && neutral.length >= 1);
  assert.ok(withMarkers[0].score >= neutral[0].score, "con marcadores ≥ sin marcadores en total");
  assert.ok(withMarkers[0].scoreBreakdown.hook >= neutral[0].scoreBreakdown.hook, "gancho con jerga dominicana al inicio");
  assert.ok(withMarkers[0].scoreBreakdown.emotion >= neutral[0].scoreBreakdown.emotion, "emoción con jerga y risa");
});

test("analyzeTranscriptLocal con mode inválido se normaliza a standard", () => {
  const tx = buildTranscript(REALITY_SENTENCES);
  const clips = analyzeTranscriptLocal(tx, 60, "auto", null, "turbo");
  assert.equal(clips[0].mode, "standard");
  assert.doesNotMatch(clips[0].reason, /reality/);
});
