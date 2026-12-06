import test from "node:test";
import assert from "node:assert/strict";
import {
  analyzeTranscriptLocal, scoreWindowText, adjustForLoudness,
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
