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
    env: { ...process.env, PORT: String(PORT), NODE_ENV: "development", APP_USERNAME: "", APP_PASSWORD: "" },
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
