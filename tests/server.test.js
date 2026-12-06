import test from "node:test";
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.join(__dirname, "..");
const PORT = 3457;
const BASE = `http://127.0.0.1:${PORT}`;

let server;
async function waitForHealth() {
  for (let i = 0; i < 40; i++) {
    try {
      const r = await fetch(`${BASE}/api/health`);
      if (r.status === 200 || r.status === 503) return r;
    } catch { /* aún no arranca */ }
    await new Promise((r) => setTimeout(r, 250));
  }
  throw new Error("el servidor no arrancó");
}

test.before(async () => {
  server = spawn("node", ["server.js"], {
    cwd: ROOT,
    // Sin auth en tests: el .env local trae usuario/contraseña de EJEMPLO y
    // bloquearía /api/health con 401. Los tests prueban la API, no el login.
    // MAX_CONCURRENT_JOBS=10: varios tests crean trabajos seguidos y el
    // límite de 1 trabajo activo (429) falsearía los resultados.
    env: { ...process.env, PORT: String(PORT), NODE_ENV: "development", APP_USERNAME: "", APP_PASSWORD: "", MAX_CONCURRENT_JOBS: "10" },
    stdio: "pipe",
  });
  await waitForHealth();
});

test.after(() => { server?.kill("SIGTERM"); });

test("GET /api/health comprueba dependencias reales (no valores fijos)", async () => {
  const r = await fetch(`${BASE}/api/health`);
  const h = await r.json();
  // ffmpeg/ffprobe existen en esta VM: deben ser true con versión real.
  assert.equal(h.ffmpegConfigured, true);
  assert.match(h.ffmpegVersion || "", /ffmpeg/i);
  assert.equal(h.ffprobeConfigured, true);
  // Sin OPENAI_API_KEY en el entorno de test: aiConfigured debe ser false
  // y el modo activo debe ser "local" (gratuito).
  assert.equal(h.aiConfigured, false);
  assert.equal(h.aiMode, "local");
  assert.equal(h.localMode, true);
  assert.equal(typeof h.localWhisperConfigured, "boolean");
  assert.equal(typeof h.localTtsConfigured, "boolean");
  assert.equal(typeof h.youtubeImporterConfigured, "boolean");
  assert.equal(typeof h.diskFreeBytes, "number");
  assert.ok(h.diskFreeBytes > 0);
});

test("POST /api/jobs/upload sin archivo devuelve 400", async () => {
  const r = await fetch(`${BASE}/api/jobs/upload`, { method: "POST" });
  assert.equal(r.status, 400);
});

test("POST /api/jobs/youtube con URL inválida devuelve 400", async () => {
  const r = await fetch(`${BASE}/api/jobs/youtube`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ url: "https://example.com/video", authorized: true }),
  });
  assert.equal(r.status, 400);
});

test("POST /api/jobs/youtube sin autorización devuelve 400", async () => {
  const r = await fetch(`${BASE}/api/jobs/youtube`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ url: "https://www.youtube.com/watch?v=dQw4w9WgXcQ", authorized: false }),
  });
  assert.equal(r.status, 400);
});

test("GET /api/jobs/:jobId inexistente devuelve 404", async () => {
  const r = await fetch(`${BASE}/api/jobs/no-existe`);
  assert.equal(r.status, 404);
});

test("POST /api/jobs/:jobId/export inexistente devuelve 404", async () => {
  const r = await fetch(`${BASE}/api/jobs/no-existe/export`, { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" });
  assert.equal(r.status, 404);
});

// --- Modo reality ---------------------------------------------------------
// El archivo subido es basura con extensión .mp4: multer lo acepta (el
// filtro solo mira la extensión) y el trabajo falla después en ffprobe,
// pero la respuesta 202 ya salió con el modo persistido. El ID de YouTube
// es falso a propósito: yt-dlp falla rápido y el trabajo queda guardado
// con su modo. En ambos casos solo se comprueba aceptación/persistencia.

test("POST /api/jobs/upload con mode=reality lo acepta, lo persiste y lo devuelve", async () => {
  const form = new FormData();
  form.append("video", new Blob([Buffer.from("no es un video real")], { type: "video/mp4" }), "test.mp4");
  form.append("clipDuration", "auto");
  form.append("mode", "reality");
  const r = await fetch(`${BASE}/api/jobs/upload`, { method: "POST", body: form });
  assert.equal(r.status, 202);
  const body = await r.json();
  assert.equal(body.mode, "reality");
  const job = await (await fetch(`${BASE}/api/jobs/${body.jobId}`)).json();
  assert.equal(job.mode, "reality");
});

test("POST /api/jobs/upload con mode inválido lo normaliza a standard (no 400)", async () => {
  const form = new FormData();
  form.append("video", new Blob([Buffer.from("no es un video real")], { type: "video/mp4" }), "test.mp4");
  form.append("clipDuration", "auto");
  form.append("mode", "turbo");
  const r = await fetch(`${BASE}/api/jobs/upload`, { method: "POST", body: form });
  assert.equal(r.status, 202);
  const body = await r.json();
  assert.equal(body.mode, "standard");
  const job = await (await fetch(`${BASE}/api/jobs/${body.jobId}`)).json();
  assert.equal(job.mode, "standard");
});

test("POST /api/jobs/youtube con mode=reality lo acepta, lo persiste y lo devuelve", async () => {
  const r = await fetch(`${BASE}/api/jobs/youtube`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ url: "https://www.youtube.com/watch?v=00000000000", authorized: true, clipDuration: "auto", mode: "reality" }),
  });
  assert.equal(r.status, 202);
  const body = await r.json();
  assert.equal(body.mode, "reality");
  const job = await (await fetch(`${BASE}/api/jobs/${body.jobId}`)).json();
  assert.equal(job.mode, "reality");
});

test("POST /api/jobs/youtube sin mode usa standard", async () => {
  const r = await fetch(`${BASE}/api/jobs/youtube`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ url: "https://www.youtube.com/watch?v=00000000000", authorized: true, clipDuration: "auto" }),
  });
  assert.equal(r.status, 202);
  const body = await r.json();
  assert.equal(body.mode, "standard");
});
