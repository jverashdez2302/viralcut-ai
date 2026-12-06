# ViralCut AI — Informe de finalización parcial (rama `dev/viralcut-ai-fixes`)

Fecha: 2026-12-06. Base: `main` v1.1.0. **No se hizo push a GitHub ni despliegue a Render.**
Todo el trabajo es local, en la rama `dev/viralcut-ai-fixes`.

## Archivos creados
- `lib/viral-score.js` — fórmula viral pura y testeable (gancho 25, retención 25,
  emocional 20, sorpresa 15, interacción 10, claridad 5 = 100), deduplicación,
  filtro por duración, anclaje a límites de palabra y regla anti-gritos.
- `.env.example` — las 18 variables (incluye `YT_MAX_DURATION_MINUTES`), sin valores reales.
- `render.yaml` — servicio Docker en Render con disco persistente y variables.
- `.gitignore` — `node_modules/`, `.env`, `uploads/`, `outputs/`, el ZIP duplicado.
- `tests/viral-score.test.js` y `tests/server.test.js` — 14 pruebas con `node --test`.
- `.github/workflows/ci.yml` — CI con Node 20, ffmpeg, `npm ci` y `npm test`.
- `package-lock.json` — generado por `npm install` (builds reproducibles).

## Archivos modificados
- `Dockerfile` — instala `git` (resuelve `spawn git ENOENT`) y fija
  `yt-dlp==2026.12.6` (versión verificada instalada en esta VM).
- `package.json` — script `test`.
- `server.js`
  - `/api/health` REAL: ejecuta `ffmpeg -version`, `ffprobe -version`,
    `yt-dlp --version` con timeout de 5 s y devuelve versión o error exacto;
    además comprueba presencia de `OPENAI_API_KEY` (solo booleano, nunca la expone)
    y espacio libre en disco. Devuelve 503 si ffmpeg/ffprobe fallan.
  - Motor viral: el prompt exige desglose `{hook, retention, emotion, surprise,
    interaction, clarity}` con los pesos de Juan; el código recorta cada
    componente a su máximo, recomputa `score = suma`, ancla inicio/fin a límites
    de palabra (no cortar frases), filtra por duración elegida (30/60/90/auto,
    tolerancia ±10 s), deduplica por solapamiento >50% y similitud de texto,
    ordena de mayor a menor e incluye `reason` y `scoreBreakdown` por clip.
    Regla anti-gritos en prompt y en código (`isShoutOnlyClip`).
  - Render bajo demanda: `processJob` ya NO renderiza los 12 clips antes de
    completar; el trabajo termina tras el análisis y cada clip se renderiza
    solo al pedirlo (`POST /clips/:clipId/render`).
  - YouTube: `--match-filter duration <= YT_MAX_DURATION_MINUTES*60` rechaza
    ANTES de descargar; 1 reintento de yt-dlp.
  - Transcripción/análisis/TTS con reintentos con backoff (`fetchWithRetry`).
    La transcripción ya troceaba en partes ≤22 MB, así que no se lee un video
    largo entero a memoria.
  - Export ZIP: valida antes de enviar, devuelve 400 si no hay archivos reales
    y cabeceras `X-Exported-Count` / `X-Skipped-Count`.
  - `clipDuration` (30/60/90/auto) en upload y YouTube, visible en `GET /job`.
- `public/index.html` / `app.js` / `styles.css` — selector de duración,
  envío de `clipDuration`, muestra de `reason` y desglose por clip, y botón
  "Renderizar clip" para el render bajo demanda.

## Pruebas reales que PASARON (sin OPENAI_API_KEY)
- `npm test`: **14/14** (fórmula, deduplicación, duración, anclaje, anti-gritos,
  health real, validaciones 400/404).
- Arranque del servidor en puerto 3458 y `/api/health` real:
  ffmpeg 8.1.2 ✅, ffprobe 8.1.2 ✅, yt-dlp 2026.12.06 ✅ (con
  `PYTHONNOUSERSITE=0` y `YT_DLP_PATH` en esta VM; sin eso el entorno local
  bloquea el user-site de Python y yt-dlp daba `spawn yt-dlp ENOENT`),
  `aiConfigured: false`, disco libre ~129 GB.
- Subida de video de prueba local (5 s, 640×360, con audio, generado con ffmpeg):
  aceptada, `clipDuration: "30"` guardada, `probeVideo` correcto
  (duración 5, audio sí). El trabajo llegó a `error` con el mensaje exacto
  "Falta OPENAI_API_KEY…" — comportamiento correcto y honesto, no simulado.
- YouTube con video inexistente: yt-dlp corre y el trabajo queda en `error`
  con "This video is unavailable" — la ruta de importación funciona.
- Export sin clips renderizados → 400 con mensaje claro; render de clip
  inexistente → 404.

## Qué quedó PENDIENTE y por qué
1. **OPENAI_API_KEY con facturación** — sin ella no hay transcripción (Whisper),
   análisis (GPT-4o-mini) ni TTS reales. No se inventó ni expuso ninguna clave.
   Juan debe crearla en platform.openai.com y guardarla en `.env` / Render.
   Costo: pay-per-use de OpenAI según duración.
2. **Pruebas de transcripción, detección, render MP4 y ZIP** — imposibles sin
   la clave; quedan marcadas como pendientes, NO como verificadas.
3. **Push / PR y despliegue en Render** — no hechos, a propósito, hasta que
   Juan lo confirme. Para publicar: `git push origin dev/viralcut-ai-fixes`,
   abrir el PR a `main`, y en Render conectar el repo con `render.yaml`
   (plan Standard o superior; el gratuito no aguanta videos largos).
4. **Live Radar y seguimiento facial** — no implementados: son módulos nuevos
   grandes (MediaPipe/OpenCV, chat de YouTube autorizado), no ajustes.
   Quedan para una fase propia.
5. **Formatos 1:1/16:9, 720p/60 fps** — no implementados; solo 9:16 1080×1920 30 fps.
6. **Jobs solo en memoria** — al reiniciar el servidor se pierde el estado;
   la persistencia en disco/base de datos queda pendiente.
7. **Docker no disponible en esta VM** — el Dockerfile se corrigió por lectura
   y el pin de yt-dlp se verificó con pip, pero la imagen Docker no se construyó aquí.

## Sesión de configuración (2026-12-06, sin credenciales de Juan)

Se configuró todo lo configurable sin claves de Juan, en la misma rama
`dev/viralcut-ai-fixes`. Sin push ni despliegue.

- **`.env` creado** (gitignorado, no se sube): PORT=3000, NODE_ENV=development,
  modelos OpenAI (whisper-1, gpt-4o-mini, gpt-4o-mini, tts-1, alloy),
  FFMPEG_PATH=/usr/bin/ffmpeg, FFPROBE_PATH=/usr/bin/ffprobe,
  YT_DLP_PATH=/home/hatch/.local/bin/yt-dlp, PYTHONNOUSERSITE=0,
  MAX_UPLOAD_GB=2, MAX_CONCURRENT_JOBS=1, JOB_TTL_HOURS=24,
  YT_MAX_DURATION_MINUTES=120, y APP_USERNAME/APP_PASSWORD de EJEMPLO
  (`usuario-ejemplo-CAMBIAR` / `contrasena-ejemplo-CAMBIAR`, hay que cambiarlos).
  OPENAI_API_KEY queda vacía a propósito: pendiente de Juan.
- **`server.js`**: UPLOAD_DIR/OUTPUT_DIR ahora aceptan `UPLOADS_DIR`/`OUTPUTS_DIR`
  por variable de entorno (por defecto ./uploads y ./outputs). Además `run()`
  fuerza `PYTHONNOUSERSITE=0` solo en los hijos de yt-dlp: el entorno de esta
  máquina trae esa variable en 1 y dotenv no puede sobreescribirla, por eso
  `/api/health` reportaba yt-dlp con error aunque el `.env` la pusiera en 0.
- **`render.yaml` corregido**: el disco se montaba en /app/data pero el servidor
  escribía en /app/uploads y /app/outputs, así que nada persistía. Ahora el
  disco sigue en /app/data y se fijan UPLOADS_DIR=/app/data/uploads y
  OUTPUTS_DIR=/app/data/outputs. Se quitó el PORT fijo (Render lo inyecta).
  Plan Standard, disco 10 GB, healthCheck /api/health.
- **`.env.example`**: añadidas PYTHONNOUSERSITE, UPLOADS_DIR y OUTPUTS_DIR.
- **`tests/server.test.js`**: los tests levantan el servidor sin auth
  (APP_USERNAME/PASSWORD vacíos), porque el `.env` local ahora trae las
  credenciales de ejemplo y /api/health devolvería 401 en los tests.

Verificado tras estos cambios: `npm test` 14/14; servidor en puerto 3000 con
el `.env` nuevo: sin auth → 401, con auth de ejemplo → 200 con ffmpeg 8.1.2,
ffprobe 8.1.2, yt-dlp 2026.12.06, `aiConfigured: false`, disco ~128,8 GB libres;
subida de video de prueba (5 s, 640×360, con audio, clipDuration 30) aceptada
y el trabajo termina en `error` con el mensaje exacto de que falta
OPENAI_API_KEY. Sin clave no hay transcripción, análisis ni TTS: pendiente.

## Cómo lo prueba Juan después
```bash
git checkout dev/viralcut-ai-fixes
cp .env.example .env   # completar OPENAI_API_KEY, APP_USERNAME, APP_PASSWORD
npm install
npm test               # 14 pruebas
npm start              # http://localhost:3000
```
Luego subir un video corto propio, elegir 30 s, y comprobar que los clips
traen desglose, motivo, y que cada uno se renderiza solo al pedirlo.

## Sesión modo LOCAL gratuito (2026-12-06, sin credenciales de Juan)

Juan pidió: "Hazlo tú y termínalo todo". Se implementó una ruta 100% local y
gratuita para que TODAS las funciones ejecuten de principio a fin SIN
OPENAI_API_KEY. Sin push, sin despliegue, sin cuentas creadas, sin claves
inventadas. Rama `dev/viralcut-ai-fixes`.

### Qué se creó
- `lib/local-analysis.js` — detección viral por REGLAS sobre la transcripción
  real + volumen de audio medido con ffmpeg. Léxicos en español (discusión,
  confesión, humor, romance, sorpresa, controversia) y fórmula de Juan
  (gancho 25, retención 25, emocional 20, sorpresa 15, interacción 10,
  claridad 5 = 100). Cada clip trae desglose real, motivo ("Modo local: …")
  y categoría. Regla anti-gritos: un pico de volumen sin frase memorable no
  sube la puntuación. NO simula a GPT: el motivo y la UI dicen "Modo local".
- `scripts/transcribe_local.py` — transcripción local con faster-whisper
  (modelo tiny, ~75 MB, descarga de Hugging Face la primera vez, caché local).
  Devuelve la misma forma {text, words, segments} que la API de OpenAI.
- `scripts/tts_local.py` — voz local con Piper (modelo es_ES-davefx-medium
  en español, ~61 MB, en `models/piper/`, gitignorado).
- `requirements-local.txt` — faster-whisper==1.2.1, av==12.3.0, piper-tts==1.9.0.
  **av se fija en 12.3.0 porque faster-whisper 1.2.1 es incompatible con
  PyAV 14+** (falla con "open() got an unexpected keyword argument
  'metadata_errors'"); se encontró y corrigió en pruebas.
- `.venv/` — entorno virtual con faster-whisper 1.2.1 + piper-tts 1.9.0
  instalados en esta VM (gitignorado, no se sube; en Render/Docker se
  instalan en el build).

### Qué se modificó en server.js
- `AI_MODE`: `auto` (por defecto: OpenAI si hay clave, si no local),
  `openai` (exige clave) o `local` (siempre local). El modo queda guardado
  por trabajo (`job.aiMode`) y se muestra en la API y en la UI.
- `processJob`: en modo local transcribe con faster-whisper, salta los
  fotogramas para GPT y analiza con `analyzeTranscriptLocalJob` (reglas +
  volumen medio real medido con ffmpeg en los 6 mejores candidatos).
- `renderClip`: si hay `voiceoverText` y el modo es local, usa Piper;
  si es OpenAI, usa la API de OpenAI. Nunca usa la API de pago en silencio.
- `/api/health`: añade `aiMode`, `localMode`, `localWhisperConfigured`,
  `localWhisperModel`, `localTtsConfigured` (+ errores exactos). Sigue
  devolviendo 503 si ffmpeg/ffprobe fallan.
- `.env` / `.env.example`: `AI_MODE`, `LOCAL_WHISPER_MODEL=tiny`,
  `LOCAL_WHISPER_PYTHON`, `LOCAL_TTS_MODEL`. `Dockerfile` instala las
  dependencias locales y pre-descarga el modelo tiny y la voz Piper en el
  build; `render.yaml` fija las variables locales. UI (`app.js`): muestra
  "Modo local gratuito activo" o "Modo OpenAI" y el modo en cada resultado.

### Pruebas REALES que pasaron (modo local, sin OPENAI_API_KEY)
- `npm test`: **18/18** (14 anteriores + 4 nuevas de análisis local).
- `/api/health`: `aiMode: "local"`, `localWhisperConfigured: true`,
  `localTtsConfigured: true`, ffmpeg 8.1.2, ffprobe 8.1.2, yt-dlp 2026.12.06.
- Video de prueba real (42 s, 640×360, diálogo en español dominicano
  generado con Piper: discusión + confesión + humor + sorpresa):
  subida aceptada → transcripción local (156 palabras, ~12 s de proceso,
  modelo tiny) → **1 clip detectado, 0–30,34 s, score 77**
  (gancho 17/25, retención 13/25, emocional 20/20, sorpresa 15/15,
  interacción 10/10, claridad 2/5; la suma es exactamente 77).
- Render 30 s: **200 OK**, MP4 verificado con ffprobe: **H.264 1080×1920,
  30 fps, AAC, 30,37 s**. Fotograma verificado visualmente: subtítulos
  karaoke quemados ("te dije la verdad desde", palabra resaltada).
- Render con voz local (Piper, "Mira lo que pasó en la casa…"): **200 OK**,
  MP4 con voz mezclada (voiceover.mp4, 6,0 MB).
- Descarga MP4 por `/media/`: 6,0 MB. Export ZIP: **200, 6,2 MB, ZIP válido**
  (1 archivo, testzip sin errores).
- YouTube (video real "Me at the zoo", 19 s, autorizado): descarga con
  yt-dlp OK → transcripción local → **1 clip detectado, trabajo completed
  en modo local**. El filtro `--match-filter duration <= 120` rechazó antes
  de descargar un video de 10 min (comportamiento correcto).

### Limitaciones honestas del modo local
- La transcripción tiny comete errores de palabras ("hiciste" → "piziste",
  "a noche"); el modelo `base` es más preciso (LOCAL_WHISPER_MODEL=base)
  pero más lento y pesado (~145 MB).
- La detección por reglas no entiende sarcasmo, indirectas ni contexto
  visual como GPT: puntúa lo que el texto y el volumen dicen, nada más.
  Por eso el motivo siempre dice "Modo local" y nunca se presenta como GPT.
- La voz Piper tiene una sola voz en español (davefx); no hay voces
  masculina/femenina a elegir como en OpenAI TTS.
- Whisper local en CPU es lento en videos largos (42 s ≈ 12 s; una hora
  puede tardar varios minutos). En Render Standard será más lento que aquí.
- Siguen pendientes (no son configuración): Live Radar, seguimiento facial,
  formatos 1:1/16:9, 720p/60 fps, persistencia de jobs en memoria, y la
  imagen Docker (Docker no disponible en esta VM; el Dockerfile se corrigió
  por lectura, no se construyó aquí).

### Lo ÚNICO que Juan tiene que hacer él mismo
1. **Crear su OPENAI_API_KEY** (platform.openai.com, con facturación) SOLO
   si quiere el modo OpenAI (análisis GPT + voz OpenAI). Muse NO puede
   crearla por él: es su cuenta, su tarjeta y su clave; crear cuentas o
   pagar a su nombre no está autorizado y la clave nunca debe pasar por el
   chat. Sin ella, el modo local gratuito ya funciona de principio a fin.
2. **Conectar Render y confirmar push/PR**: `git push origin
   dev/viralcut-ai-fixes`, abrir el PR a `main`, y en Render > New >
   Blueprint conectar el repo con `render.yaml` (plan Standard o superior;
   el gratuito no aguanta videos largos ni Whisper local). Poner ahí
   `OPENAI_API_KEY` (solo si quiere modo OpenAI), `APP_USERNAME` y
   `APP_PASSWORD`. Muse no puede conectar su cuenta de Render ni subir
   código a su GitHub sin su confirmación expresa.
3. Cambiar `APP_USERNAME` / `APP_PASSWORD` de ejemplo por valores propios
   y fuertes antes de exponer el servicio.

### Cómo probarlo Juan (modo local, gratis, sin clave)
```bash
git checkout dev/viralcut-ai-fixes
python3 -m venv .venv && .venv/bin/pip install -r requirements-local.txt
# Descargar la voz Piper (una vez):
mkdir -p models/piper
curl -L -o models/piper/es_ES-davefx-medium.onnx https://huggingface.co/rhasspy/piper-voices/resolve/main/es/es_ES/davefx/medium/es_ES-davefx-medium.onnx
curl -L -o models/piper/es_ES-davefx-medium.onnx.json https://huggingface.co/rhasspy/piper-voices/resolve/main/es/es_ES/davefx/medium/es_ES-davefx-medium.onnx.json
npm install && npm test   # 18 pruebas
npm start                  # http://localhost:3000 — ver "Modo local gratuito"
```
Subir un video con diálogo en español, elegir 30 s, y comprobar clips con
desglose, render, descarga MP4 y ZIP.
