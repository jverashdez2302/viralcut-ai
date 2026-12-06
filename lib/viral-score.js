// ViralCut AI — puntuación viral pura (sin dependencias, testeable).
// Fórmula de Juan: gancho 25 + retención 25 + emocional 20 +
// sorpresa/controversia 15 + interacción 10 + claridad 5 = 100.
// La puntuación es una estimación editorial, nunca una garantía de viralidad.

export const SCORE_WEIGHTS = Object.freeze({
  hook: 25,
  retention: 25,
  emotion: 20,
  surprise: 15,
  interaction: 10,
  clarity: 5,
});

export const SCORE_MAX = 100;

export const CLIP_DURATIONS = Object.freeze({
  "30": 30,
  "60": 60,
  "90": 90,
  auto: null,
});

export function normalizeClipDuration(value) {
  const v = String(value ?? "auto").trim();
  if (v === "30" || v === "60" || v === "90" || v === "auto") return v;
  return "auto";
}

// Modos de trabajo: "standard" (por defecto) o "reality" (reality show /
// español dominicano y caribeño; la app Android envía mode=reality).
// DECISIÓN DE VALIDACIÓN: un valor ausente o desconocido se NORMALIZA a
// "standard", no se rechaza con 400. Misma convención que
// normalizeClipDuration (desconocido → "auto"): no se rompe a clientes que
// envíen un modo nuevo o con un typo, y el modo efectivo siempre queda
// registrado en la respuesta del trabajo.
export const JOB_MODES = Object.freeze(["standard", "reality"]);

export function normalizeJobMode(value) {
  const v = String(value ?? "standard").trim().toLowerCase();
  return v === "reality" ? "reality" : "standard";
}

export function targetDurationSeconds(clipDuration) {
  return CLIP_DURATIONS[normalizeClipDuration(clipDuration)] ?? null;
}

// Normaliza el desglose que devuelve la IA: recorta cada componente a su
// peso máximo, redondea y recomputa score = suma. Si la IA no devuelve
// desglose, reparte el score total de forma proporcional a los pesos
// (marcado como estimado) en vez de inventar un desglose preciso.
export function normalizeScoreBreakdown(raw = {}, fallbackScore = 0) {
  const breakdown = {};
  let sum = 0;
  for (const [key, max] of Object.entries(SCORE_WEIGHTS)) {
    const n = Number(raw?.[key]);
    const v = Number.isFinite(n) ? Math.max(0, Math.min(max, Math.round(n))) : null;
    breakdown[key] = v;
    if (v !== null) sum += v;
  }
  const hasAny = Object.values(breakdown).some((v) => v !== null);
  if (!hasAny) {
    const total = Math.max(0, Math.min(100, Math.round(Number(fallbackScore) || 0)));
    let remaining = total;
    for (const [key, max] of Object.entries(SCORE_WEIGHTS)) {
      const v = Math.min(max, remaining);
      breakdown[key] = v;
      remaining -= v;
    }
    breakdown.estimated = true;
    return { breakdown, score: total };
  }
  // Componentes ausentes = 0, no se inventan.
  for (const key of Object.keys(SCORE_WEIGHTS)) {
    if (breakdown[key] === null) breakdown[key] = 0;
  }
  return { breakdown, score: sum };
}

export function computeScore(breakdown) {
  return Object.entries(SCORE_WEIGHTS).reduce(
    (sum, [key, max]) => sum + Math.max(0, Math.min(max, Number(breakdown?.[key]) || 0)),
    0
  );
}

// Regla anti-gritos: un clip no puede puntuar alto solo por volumen/exclamación.
// Si el texto del clip es casi todo exclamaciones / mayúsculas / interjecciones
// sin contexto (pocas palabras con contenido), se marca como sospechoso para
// que el prompt y la revisión lo penalicen; la decisión final sigue siendo
// contextual, no un veto automático por gritar.
export function isShoutOnlyClip(clip) {
  const text = `${clip?.title || ""} ${clip?.description || ""} ${clip?.hook || ""}`.trim();
  const words = text.split(/\s+/).filter(Boolean);
  if (words.length < 4) return true;
  const exclamations = (text.match(/!/g) || []).length;
  const upperWords = words.filter((w) => w.length > 2 && w === w.toUpperCase()).length;
  return exclamations >= words.length * 0.5 || upperWords / words.length > 0.6;
}

function tokens(text) {
  return new Set(
    String(text || "")
      .toLowerCase()
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .split(/[^a-z0-9ñ]+/)
      .filter((w) => w.length > 3)
  );
}

function jaccard(a, b) {
  if (!a.size || !b.size) return 0;
  let inter = 0;
  for (const w of a) if (b.has(w)) inter++;
  return inter / (a.size + b.size - inter);
}

export function clipsOverlap(a, b) {
  const overlap = Math.max(0, Math.min(a.end, b.end) - Math.max(a.start, b.start));
  const shorter = Math.min(a.end - a.start, b.end - b.start);
  return shorter > 0 && overlap / shorter > 0.5;
}

// Deduplicación: elimina el de menor score cuando dos clips se solapan
// >50% del más corto o cuando su texto es muy similar (Jaccard > 0.6).
export function dedupeClips(clips) {
  const sorted = [...clips].sort((a, b) => (b.score || 0) - (a.score || 0));
  const kept = [];
  for (const clip of sorted) {
    const clipTokens = tokens(`${clip.title} ${clip.description} ${clip.hook}`);
    const duplicate = kept.some(
      (k) =>
        clipsOverlap(k, clip) ||
        jaccard(tokens(`${k.title} ${k.description} ${k.hook}`), clipTokens) > 0.6
    );
    if (!duplicate) kept.push(clip);
  }
  return kept;
}

// Filtra por duración elegida. Tolerancia ±10 s para 30/60/90 (la IA debe
// anclar a límites de palabra, así que un corte exacto al segundo es irreal);
// en "auto" acepta 18–60 s. Si nada pasa el filtro, devuelve los más cercanos
// a la duración objetivo en vez de quedarse vacío.
export function filterByDuration(clips, clipDuration) {
  const target = targetDurationSeconds(clipDuration);
  if (target === null) {
    const ok = clips.filter((c) => c.end - c.start >= 18 && c.end - c.start <= 60);
    return ok.length ? ok : clips;
  }
  const ok = clips.filter((c) => Math.abs(c.end - c.start - target) <= 10);
  if (ok.length) return ok;
  return [...clips].sort(
    (a, b) => Math.abs(a.end - a.start - target) - Math.abs(b.end - b.start - target)
  ).slice(0, Math.min(6, clips.length));
}

// Ajusta inicio/fin a límites de palabra de la transcripción para no cortar
// frases por la mitad: inicio a la palabra que empieza en o antes, fin a la
// palabra que termina en o después (tolerancia máxima 1,5 s por lado).
export function snapToWords(start, end, words = []) {
  if (!words.length) return { start, end };
  let s = start;
  let e = end;
  const before = words.filter((w) => w.start <= start).at(-1);
  if (before && start - before.start <= 1.5) s = before.start;
  const after = words.filter((w) => w.end >= end).at(0);
  if (after && after.end - end <= 1.5) e = after.end;
  if (e - s < 3) return { start, end };
  return { start: Math.max(0, s), end: e };
}

export function sortClips(clips) {
  return [...clips].sort((a, b) => (b.score || 0) - (a.score || 0));
}
