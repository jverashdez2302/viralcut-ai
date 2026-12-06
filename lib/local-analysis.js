// ViralCut AI — análisis LOCAL y gratuito (sin OpenAI, sin GPT).
// Reglas deterministas sobre la transcripción real + volumen de audio.
// NO simula a GPT: cada clip trae su desglose real por reglas y su motivo,
// y la puntuación es una estimación editorial, nunca una garantía de viralidad.
// Fórmula de Juan: gancho 25 + retención 25 + emocional 20 +
// sorpresa/controversia 15 + interacción 10 + claridad 5 = 100.

import {
  SCORE_WEIGHTS, normalizeScoreBreakdown, dedupeClips, filterByDuration,
  snapToWords, sortClips, targetDurationSeconds, isShoutOnlyClip,
  normalizeJobMode,
} from "./viral-score.js";

export const LOCAL_MODE_LABEL = "local (gratuito)";

// --- MODO REALITY (español dominicano / realities) ------------------------
// Heurística SOLO sobre el texto de la transcripción real. Listas explícitas
// de marcadores verificables en el texto; todo ajuste es determinista y
// reproducible a partir de la transcripción. NO es detección de acento por
// audio: el audio no se analiza para acento ni para identificar el origen
// del hablante. La lista de jerga es deliberadamente conservadora: solo
// expresiones fuertemente asociadas al español dominicano, para no inflar
// el español genérico. Las frases de enfrentamiento/reto son español
// genérico: son señal de reality (discusión), no de origen.
// PENDIENTE (no simulado): detección de sarcasmo/ironía (requeriría un
// modelo de lenguaje con contexto pragmático) y detección de acento por
// audio (requeriría análisis acústico). Ninguno de los dos se finge con
// estas listas.
export const REALITY_MARKERS = Object.freeze({
  // Jerga/expresiones dominicanas frecuentes en realities.
  slang: ["que lo que", "klk", "dime a ver", "tiguere", "vaina", "bacano", "jevi", "chamaquito", "el diablo", "coño", "tato"],
  // Enfrentamiento directo (discusión en la casa).
  confrontation: ["no me jodas", "callate", "tu no sabes", "respetame", "eso no es asi", "tu ta loco", "ta loco", "no te metas", "te lo dije"],
  // Retos/apuestas explícitos en el diálogo.
  challenge: ["te reto", "te apuesto", "a que no", "atrevete", "apostamos", "te atreves"],
  // Risa literal transcrita.
  laughter: ["jaja", "jeje", "jiji", "risa", "risas"],
});

// Bonos máximos del ajuste Reality por componente. Acotados y documentados:
// el gancho premia la voz dominicana en la primera frase; la emoción, la
// jerga (2+ marcadores distintos) o la risa; la interacción, pregunta/reto
// con intercambio entre hablantes; la retención, el ida y vuelta de varios
// turnos de palabra; la sorpresa, el enfrentamiento directo. Cada
// componente sigue topado por su peso canónico, así que el total nunca
// supera 100. El bono se suma UNA vez por componente aunque haya varios
// marcadores (no se "farmea" repitiendo la misma frase).
const REALITY_BONUS = Object.freeze({ hook: 2, emotion: 2, interaction: 2, retention: 2, surprise: 1 });

function countDistinctHits(text, phrases) {
  let hits = 0;
  for (const p of phrases) if (text.includes(p)) hits++;
  return hits;
}

// Ajuste Reality sobre un desglose ya calculado. `text` es el texto real de
// la ventana y `segmentCount` el número de segmentos (turnos de palabra)
// que caen en ella. Devuelve un desglose nuevo; nunca supera los pesos.
export function applyRealityAdjustment(breakdown, text, segmentCount = 0) {
  const t = normalize(text);
  const out = { ...breakdown };
  const firstSentence = t.split(/[.!?]+/)[0] || "";
  const slangHits = countDistinctHits(t, REALITY_MARKERS.slang);
  const slangInHook = countDistinctHits(firstSentence, REALITY_MARKERS.slang);
  const confrontationHits = countHits(t, REALITY_MARKERS.confrontation);
  const challengeHits = countHits(t, REALITY_MARKERS.challenge);
  const laughterHits = countHits(t, REALITY_MARKERS.laughter);
  const questions = countChar(t, "?");
  const turns = Math.max(0, Number(segmentCount) || 0);

  if (slangInHook > 0) out.hook = Math.min(SCORE_WEIGHTS.hook, (out.hook || 0) + REALITY_BONUS.hook);
  if (slangHits >= 2 || laughterHits >= 1) out.emotion = Math.min(SCORE_WEIGHTS.emotion, (out.emotion || 0) + REALITY_BONUS.emotion);
  if ((questions >= 2 || challengeHits >= 1) && turns >= 2) out.interaction = Math.min(SCORE_WEIGHTS.interaction, (out.interaction || 0) + REALITY_BONUS.interaction);
  if (turns >= 3) out.retention = Math.min(SCORE_WEIGHTS.retention, (out.retention || 0) + REALITY_BONUS.retention);
  if (confrontationHits >= 1) out.surprise = Math.min(SCORE_WEIGHTS.surprise, (out.surprise || 0) + REALITY_BONUS.surprise);
  return out;
}

// Léxicos en español (con variantes dominicanas). Se comparan sobre texto
// normalizado sin tildes, así "tú" y "tu" coinciden.
const LEXICON = {
  discussion: ["no me digas", "mentira", "discutiendo", "discusion", "pelea", "tu crees", "no aceptas", "todo el mundo lo vio", "que hiciste", "no me escuchaste"],
  confession: ["te tengo que confesar", "confesar", "nunca le dije", "la verdad es", "secreto", "tenia miedo", "perdoname", "perdon", "no queria"],
  humor: ["jaja", "risa", "que risa", "loco", "no se lo cree", "me muero"],
  romance: ["te quiero", "amor", "beso", "novio", "novia", "me gustas", "entre nosotros"],
  surprise: ["no lo puedo creer", "en serio", "increible", "de verdad", "nunca", "nadie", "que paso", "eso paso"],
  emotion: ["quiero", "miedo", "dano", "risa", "loco", "verdad", "por favor", "te quiero", "perdon"],
  controversy: ["mentira", "verdad", "traicion", "discusion", "pelea", "tu crees", "no aceptas"],
};

function normalize(text) {
  return String(text || "")
    .toLowerCase()
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .replace(/[^a-z0-9ñ\s?!¡]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function countHits(text, phrases) {
  let hits = 0;
  for (const p of phrases) {
    let idx = text.indexOf(p);
    while (idx !== -1) { hits++; idx = text.indexOf(p, idx + p.length); }
  }
  return hits;
}

function countChar(text, ch) {
  return (text.match(new RegExp(`\\${ch}`, "g")) || []).length;
}

// Puntúa una ventana de texto con reglas. Devuelve el desglose real
// (cada componente es el resultado de contar señales, no un número aleatorio).
export function scoreWindowText(text) {
  const t = normalize(text);
  const words = t.split(/\s+/).filter(Boolean);
  const wordCount = words.length;
  const sentences = t.split(/[.!?]+/).map((s) => s.trim()).filter(Boolean);
  const firstSentence = sentences[0] || "";
  const firstWords = firstSentence.split(/\s+/).slice(0, 10).join(" ");

  const questions = countChar(t, "?");
  const exclamations = countChar(t, "!");
  const hookHits = countHits(firstWords, [...LEXICON.discussion, ...LEXICON.confession, ...LEXICON.surprise, "mira", "escucha"])
    + (/\?/.test(firstSentence) ? 1 : 0) + (exclamations > 0 ? 1 : 0);
  const hook = Math.min(25, Math.round(6 + hookHits * 5 + Math.min(6, wordCount / 12)));

  const complete = sentences.length >= 2 && wordCount >= 20;
  const retention = Math.min(25, Math.round(
    (complete ? 12 : 4) + Math.min(8, wordCount / 10) + Math.min(5, sentences.length)
  ));

  const emotionHits = countHits(t, LEXICON.emotion) + exclamations * 2 + countHits(t, ["jaja"]);
  const emotion = Math.min(20, Math.round(3 + emotionHits * 2.5 + Math.min(4, questions)));

  const surpriseHits = countHits(t, LEXICON.surprise);
  const surprise = Math.min(15, Math.round(surpriseHits * 4 + (exclamations >= 2 ? 3 : 0)));

  const interactionHits = countHits(t, LEXICON.controversy) + questions * 2 + countHits(t, ["tu", "ustedes", "mira"]);
  const interaction = Math.min(10, Math.round(Math.min(10, interactionHits * 1.5)));

  const clarity = Math.min(5, Math.round(
    (wordCount >= 20 ? 2 : 0) + (sentences.length >= 2 ? 2 : 0) + (/[.!?]$/.test(t) ? 1 : 0)
  ));

  return { hook, retention, emotion, surprise, interaction, clarity };
}

export function strongestCategory(breakdown) {
  const labels = {
    hook: "gancho inicial", retention: "retención", emotion: "intensidad emocional",
    surprise: "sorpresa o controversia", interaction: "potencial de comentarios",
    clarity: "claridad del contexto",
  };
  let best = "hook";
  for (const key of Object.keys(SCORE_WEIGHTS)) {
    if ((breakdown[key] || 0) / SCORE_WEIGHTS[key] > (breakdown[best] || 0) / SCORE_WEIGHTS[best]) best = key;
  }
  return { key: best, label: labels[best], value: breakdown[best] || 0, max: SCORE_WEIGHTS[best] };
}

function clipCategory(text) {
  const t = normalize(text);
  if (countHits(t, LEXICON.confession) > 0) return "Confesión";
  if (countHits(t, LEXICON.discussion) > 0) return "Discusión";
  if (countHits(t, LEXICON.humor) > 0) return "Humor";
  if (countHits(t, LEXICON.romance) > 0) return "Romance";
  if (countHits(t, LEXICON.surprise) > 0) return "Sorpresa";
  return "Momento destacado";
}

function hashtagsFor(text) {
  const t = normalize(text);
  const tags = ["#MomentoViral"];
  if (countHits(t, LEXICON.discussion)) tags.push("#Discusión");
  if (countHits(t, LEXICON.confession)) tags.push("#Confesión");
  if (countHits(t, LEXICON.humor)) tags.push("#Humor");
  if (countHits(t, LEXICON.romance)) tags.push("#Amor");
  if (countHits(t, LEXICON.surprise)) tags.push("#Sorpresa");
  tags.push("#Reels");
  return tags.slice(0, 6);
}

// Ajuste por volumen real (dB medios del clip, medidos con ffmpeg).
// Solo refuerza lo que el texto ya dice: un pico sin frase memorable no
// sube la puntuación, y un grito sin contenido la baja (regla anti-gritos).
export function adjustForLoudness(breakdown, meanVolumeDb, hasContent) {
  const out = { ...breakdown };
  if (meanVolumeDb === null || meanVolumeDb === undefined) return out;
  if (!hasContent) {
    out.emotion = Math.min(out.emotion, 5);
    out.surprise = Math.min(out.surprise, 5);
    return out;
  }
  if (meanVolumeDb > -18) out.emotion = Math.min(SCORE_WEIGHTS.emotion, out.emotion + 2);
  if (meanVolumeDb < -32) out.emotion = Math.max(0, out.emotion - 2);
  return out;
}

// Construye ventanas candidatas ancladas a límites de segmento (nunca a
// mitad de frase) y las puntúa por reglas. Devuelve clips ya normalizados,
// con desglose, motivo y categoría; sin loudnessFn no se ajusta por volumen.
// `mode`: "standard" o "reality" (normalizado con normalizeJobMode). En
// modo reality se aplica el ajuste acotado de applyRealityAdjustment sobre
// el texto real de cada ventana; en standard no se aplica nada.
export function analyzeTranscriptLocal(transcript, duration, clipDuration = "auto", loudnessByWindow = null, mode = "standard") {
  const jobMode = normalizeJobMode(mode);
  const segments = (transcript?.segments || []).filter((s) => s.end > s.start);
  if (!segments.length || !String(transcript?.text || "").trim()) {
    throw new Error("No se detectó diálogo suficiente para analizar el video.");
  }
  const target = targetDurationSeconds(clipDuration);
  const windowLen = target || 30;
  const starts = new Set();
  for (const s of segments) starts.add(Number(s.start.toFixed(1)));
  // Ventanas deslizantes cada 10 s para no perder momentos entre segmentos.
  for (let t = 0; t < duration; t += 10) starts.add(Number(t.toFixed(1)));

  const clips = [];
  for (const start of [...starts].sort((a, b) => a - b)) {
    const end = Math.min(duration, start + windowLen);
    if (end - start < 8) continue;
    const inWindow = segments.filter((s) => s.end > start && s.start < end);
    if (!inWindow.length) continue;
    const text = inWindow.map((s) => s.text).join(" ").trim();
    const wordsInWindow = (transcript.words || []).filter((w) => w.end > start && w.start < end);
    if (wordsInWindow.length < 10) continue;

    let breakdown = scoreWindowText(text);
    const hasContent = wordsInWindow.length >= 15;
    if (loudnessByWindow) {
      const db = loudnessByWindow(start, end);
      breakdown = adjustForLoudness(breakdown, db, hasContent);
    }
    if (jobMode === "reality") {
      breakdown = applyRealityAdjustment(breakdown, text, inWindow.length);
    }
    const { breakdown: norm, score } = normalizeScoreBreakdown(breakdown, 0);
    const snapped = snapToWords(start, end, transcript.words || []);
    const category = clipCategory(text);
    const firstSentence = text.split(/[.!?]+/)[0]?.trim() || text.slice(0, 80);
    const strongest = strongestCategory(norm);
    const clip = {
      start: snapped.start,
      end: snapped.end,
      title: `${category}: ${firstSentence.slice(0, 80)}${firstSentence.length > 80 ? "…" : ""}`.slice(0, 120),
      description: text.slice(0, 500),
      hook: firstSentence.slice(0, 180),
      platform: "Instagram Reels",
      hashtags: hashtagsFor(text),
      scoreBreakdown: norm,
      score,
      mode: jobMode,
      reason: jobMode === "reality"
        ? `Modo local + reality: ${category.toLowerCase()} detectada por reglas sobre la transcripción real (marcadores dominicanos e intercambio entre hablantes). Lo más fuerte es ${strongest.label} (${strongest.value}/${strongest.max}).`
        : `Modo local: ${category.toLowerCase()} detectada por reglas sobre la transcripción real. Lo más fuerte es ${strongest.label} (${strongest.value}/${strongest.max}).`,
      shoutOnly: isShoutOnlyClip({ title: category, description: text, hook: firstSentence }),
      video: null,
      rendered: false,
    };
    // Regla anti-gritos: un clip que es solo grito no puede puntuar alto.
    if (clip.shoutOnly) {
      clip.scoreBreakdown.emotion = Math.min(clip.scoreBreakdown.emotion, 5);
      clip.scoreBreakdown.surprise = Math.min(clip.scoreBreakdown.surprise, 5);
      clip.score = Object.values(clip.scoreBreakdown).reduce((a, b) => a + (typeof b === "number" ? b : 0), 0);
    }
    clips.push(clip);
  }
  if (!clips.length) throw new Error("La IA local no encontró fragmentos adecuados. Prueba con otro video o revisa la calidad del audio.");
  let out = filterByDuration(clips, clipDuration);
  out = dedupeClips(out);
  return sortClips(out).slice(0, 12);
}
