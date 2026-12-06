# SECURITY_AUDIT.md — ViralCut AI

**Fecha:** 2026-12-06
**Auditor:** auditor de seguridad (Fase 1, solo lectura + correcciones puntuales)
**Repo:** github.com/jverashdez2302/viralcut-ai — rama `dev/viralcut-ai-fixes`
**Alcance:** `package.json`, `package-lock.json` (resumen), `server.js` (865 líneas),
`lib/viral-score.js`, `lib/local-analysis.js`, `scripts/transcribe_local.py`,
`scripts/tts_local.py`, `tests/` (3 archivos), `public/` (`index.html`, `app.js`, `styles.css`),
`render.yaml`, `Dockerfile`, `docker-compose.yml`, `requirements-local.txt`,
`.env.example`, `.gitignore`, `.github/workflows/ci.yml`, `.github/workflows/android-apk.yml`,
`android/` (Gradle, `AndroidManifest.xml`, todo el Kotlin en `app/src/main/java/...`,
tests unitarios). **NO se leyó `.env` ni ningún archivo de credenciales; no se
incluye ningún valor secreto en este informe. No se ejecutó `npm install`, `npm test`
ni ningún build.** Verificación estática únicamente: `node --check` sobre los
archivos editados.

## Veredicto

**NO desplegar / NO compilar todavía sin completar el paso pendiente P0.**
El código no contiene exfiltración, puertas traseras ni claves hardcodeadas, y
los hallazgos corregibles se corrigieron. Pero la corrección de la vulnerabilidad
ALTA de multer deja `package.json` desincronizado de `package-lock.json`: hay que
ejecutar `npm install` (regenera el lockfile con multer 2.5.x) y después `npm test`
antes de desplegar o compilar el APK. Tras eso, y con una comprobación visual de la
CSP en navegador, el código es seguro para continuar a desarrollo/compilación.
**Ningún componente requiere reconstrucción total.**

## Hallazgos por severidad

### ALTA

#### H1 — multer 1.4.5-lts.2 con CVEs de DoS (remoto, sin autenticación en modo dev)
- **Archivo:** `package.json:19` (y `package-lock.json`, multer fijado en 1.4.5-lts.2)
- **CVEs:** CVE-2026-3520 (DoS por stack overflow en peticiones multipart
  malformadas; afecta < 2.1.1, GHSA-5528-5vmv-3xc2) y CVE-2026-77078 /
  CVE-2026-82333 (GHSA-535w-7cp7-47q4, DoS por sparse array con nombres de campo
  `a[<índice enorme>]`; afecta < 2.3.0). CVSS 7.5 en ambos. Una sola petición
  pequeña puede tumbar el proceso Node. CVE-2026-113872 (fileFilter asíncrono)
  NO aplica: el `fileFilter` de este proyecto es síncrono.
- **Estado: CORREGIDO (parcialmente — ver P0).** `package.json`: multer
  `^1.4.5-lts.1` → `^2.5.0`. `server.js:180-194`: límites multer endurecidos
  (`files: 1`, `fields: 10`, `parts: 12`, `fieldArrayIndexLimit: 100`; esta
  última opción es activa con multer ≥ 2.3.0 y la ignora sin error multer 1.x).

### MEDIA

#### M1 — Basic auth sin límite de intentos (fuerza bruta)
- **Archivo:** `server.js` (función `authRequired`, antes ~línea 70)
- **Descripción:** la comparación era timing-safe (`timingSafeEqual` sobre
  SHA-256, correcto), pero no había límite de intentos: un atacante podía
  probar contraseñas indefinidamente contra `APP_PASSWORD`.
- **Estado: CORREGIDO.** `server.js:70-114`: `app.set("trust proxy", 1)` (sin
  esto, detrás de Render `req.ip` sería siempre el balanceador) + limitador en
  memoria: 10 fallos por IP en 15 min → bloqueo de esa IP 15 min (429). Solo
  activo cuando hay credenciales; sin auth (tests/desarrollo) no hace nada.
  El éxito resetea el contador. Límite del diseño: en memoria y por proceso;
  si se escala a varias instancias, mover a un almacén compartido.

#### M2 — Content Security Policy desactivada
- **Archivo:** `server.js` (helmet, antes `contentSecurityPolicy: false`)
- **Descripción:** sin CSP, cualquier XSS futuro (p. ej. una interpolación sin
  escapar en `public/app.js`) ejecutaría scripts. Hoy el riesgo es bajo: todo
  el contenido dinámico pasa por `esc()` antes de `innerHTML`.
- **Estado: CORREGIDO (pendiente verificación visual).** `server.js:140-163`:
  CSP explícita sin `'unsafe-inline'`: `default-src 'self'`, `script-src 'self'`,
  `script-src-attr 'none'`, `style-src 'self' + fonts.googleapis.com`,
  `font-src 'self' + fonts.gstatic.com`, `img-src 'self' data: blob:`,
  `media-src 'self' blob:` (la vista previa de vídeo usa `blob:`),
  `connect-src 'self' + dominios de Google Fonts`, `object-src 'none'`,
  `base-uri 'self'`, `form-action 'self'`, `frame-ancestors 'none'`.
  `public/index.html:81`: eliminado el único atributo `style="margin:0"` en
  línea (era un no-op: `.field-label` no tiene margen). **El próximo agente
  debe abrir la app en navegador y confirmar que cargan fuentes, vista previa
  de vídeo y descarga ZIP.**

#### M3 — Contraseña Basic en DataStore Android sin cifrar
- **Archivo:** `android/app/src/main/java/com/elmasviralrd/viralcutai/data/SettingsStore.kt:44,57,71`
- **Descripción:** `basicAuthPass` se guarda en texto plano en DataStore
  (almacenamiento privado de la app, no legible por otras apps, pero legible
  con acceso root o extrayendo datos del teléfono). Riesgo real si el teléfono
  se pierde o se rootea.
- **Estado: PENDIENTE.** Migrar a `EncryptedSharedPreferences`
  (`androidx.security:security-crypto`) o al Keystore. Requiere nueva
  dependencia + cambio de código; no es una corrección de una línea segura sin
  compilar. Mitigación parcial ya aplicada: M4.

#### M4 — Android `allowBackup=true` exponía los ajustes en copias de seguridad
- **Archivo:** `android/app/src/main/AndroidManifest.xml:18`
- **Descripción:** con `allowBackup=true`, la copia de seguridad de Android
  incluía el DataStore con la URL del servidor y la contraseña Basic (M3).
- **Estado: CORREGIDO.** `android:allowBackup="false"`.

#### M5 — Path traversal local en Android al copiar el vídeo elegido
- **Archivo:** `android/app/src/main/java/com/elmasviralrd/viralcutai/data/ViralCutRepository.kt:193-194`
  (antes `File(cacheDir, "upload-${UUID}-$fileName")`)
- **Descripción:** `fileName` viene del vídeo elegido o compartido desde otra
  app; un nombre con `../` escapaba de `cacheDir` al escribir el archivo.
- **Estado: CORREGIDO.** `copyUriToCache` ahora sanea el nombre (toma el
  basename, sustituye todo lo que no sea `[a-zA-Z0-9._-]` por `_`, máx. 80
  caracteres, fallback `video.mp4`). El `saveToGallery` de `ExportWorker.kt`
  ya saneaba el nombre de la misma forma.

#### M6 — Dockerfile corre como root
- **Archivo:** `Dockerfile` (sin directiva `USER`)
- **Descripción:** el contenedor corre como root; si el servidor se viera
  comprometido, el atacante tendría root dentro del contenedor.
- **Estado: PENDIENTE.** Añadir `USER node` con `chown` de `/app` es el arreglo
  estándar, pero el disco persistente de Render se monta en `/app/data` con
  permisos de root y el cambio puede romper la escritura de `uploads/` y
  `outputs/`. No se cambió para no romper el despliegue sin poder probarlo.
  Hacerlo con una prueba de despliegue.

#### M7 — Subida validada solo por extensión, no por contenido
- **Archivo:** `server.js:195-199` (`fileFilter` de multer)
- **Descripción:** solo se comprueba la extensión (`.mp4`, `.mov`, …). Un
  archivo no-vídeo renombrado llega a `ffprobe` y falla, sin daño mayor.
  Riesgo bajo: el único usuario es el dueño autenticado.
- **Estado: PENDIENTE (opcional).** Añadir verificación de magic bytes /
  `probeVideo` antes de procesar.

### BAJA / INFORMATIVA

- **B1 — `package.json:4` `private: false`.** El paquete podría publicarse
  accidentalmente en npm. **CORREGIDO** a `"private": true`.
- **B2 — Descargas sin verificación de checksum.** `Dockerfile`: el modelo
  Piper se descarga de Hugging Face con `curl` sin sha256; `faster-whisper`
  descarga los modelos Whisper sin verificación de integridad. Si el origen se
  comprometiera, el modelo podría sustituirse. **PENDIENTE:** fijar sha256 de
  los archivos del modelo.
- **B3 — `/api/health` expone versiones de dependencias.** En producción va
  detrás de Basic auth (`app.use(authRequired)` precede a las rutas); en
  desarrollo sin credenciales queda abierto. Informativo.
- **B4 — Android `ApiClient.kt:21-23` acepta `http://`.** Incoherente con el
  Manifest (`usesCleartextTraffic="false"`, línea 23), que ya bloquea el
  tráfico en claro en el SO. El Manifest manda: en la práctica solo HTTPS.
  Informativo; endurecer el `require` a HTTPS (salvo localhost) es opcional.
- **B5 — `.env` presente en el workspace.** Verificado: **NO está en git**
  (`git ls-files` solo muestra `.env.example`) y `.gitignore` lo excluye.
  El zip `ai-viral-clip-generator.zip` (versión vieja del proyecto, ignorado
  por git) **no contiene `.env`** (listado verificado, 13 archivos). No se
  leyó ni se copió su contenido. Informativo.
- **B6 — El manejador de errores vuelca el error en consola** (`server.js`,
  `console.error(err)`). Los logs pueden acumular detalles internos.
  Informativo; no expone secretos.
- **B7 — `uploads/` contiene vídeos de usuario en el workspace.** No están
  versionados (`.gitignore` los excluye) y se borran con la limpieza por TTL
  (24 h). Informativo.
- **B8 — Los errores de transcripción devuelven hasta 900 caracteres del
  cuerpo de error de OpenAI al cliente.** No contienen la clave. Informativo.

## Sin hallazgos (verificado)

- **No hay `eval`, `Function(`, `exec` de shell ni `execSync`.** La única
  ejecución de procesos es `spawn` con lista de argumentos (`server.js:142`),
  sin shell: `ffmpeg`, `ffprobe`, `yt-dlp` y el intérprete Python reciben
  argumentos, nunca una cadena de shell. Los valores que llegan a `ffmpeg`
  (ruta del `.ass`, tiempos) están saneados (`escapeFilterPath`, `assEscape`,
  validación numérica de inicio/fin).
- **No hay exfiltración ni URLs/servidores desconocidos.** Salidas de red del
  backend: solo `api.openai.com` (o `OPENAI_BASE_URL` configurado por el
  operador), YouTube (vía `yt-dlp` con allowlist estricta de hosts:
  `youtube.com`, `www.youtube.com`, `m.youtube.com`, `youtu.be`,
  `www.youtu.be`), Google Fonts (frontend) y Hugging Face (descarga de
  modelos en build). Los scripts Python no envían nada a ningún servidor.
- **No hay claves hardcodeadas.** Búsqueda de patrones de claves/tokens en
  todo el repo (excluyendo `.env` y `node_modules`): cero coincidencias. La
  clave de OpenAI solo vive en variables de entorno / Render (`sync: false`).
- **YouTube:** la URL se valida con `new URL()` + allowlist de hostname
  (rechaza subdominios y `userinfo@`), se pasa como argumento a `yt-dlp`,
  con `--match-filter duration <= ...` antes de descargar y máximo 120 min.
- **Rutas de archivos seguras:** los nombres de subida son `randomUUID() +
  extensión`; `/media` sirve solo `OUTPUT_DIR`; la limpieza por TTL comprueba
  el prefijo `UPLOAD_DIR + path.sep`; el ZIP de exportación sanea el título
  del clip para el nombre de archivo.
- **Frontend:** `innerHTML` solo con valores escapados por `esc()`; sin
  `document.write` ni manejadores en línea; `express.json` limitado a 2 MB;
  comprobación de mismo origen en peticiones no-GET.
- **Android:** sin `WebView`, sin `Runtime.exec`/`ProcessBuilder`, sin logs
  de credenciales (el interceptor de logging de OkHttp está importado pero no
  se instala); permisos mínimos y justificados (`READ_MEDIA_VIDEO`,
  `READ_EXTERNAL_STORAGE` solo ≤ API 32, `POST_NOTIFICATIONS`,
  `FOREGROUND_SERVICE[_MEDIA_PROCESSING]`); `targetSdk 34`, `minSdk 26`;
  `usesCleartextTraffic="false"`; sin claves en `gradle.properties`
  (lo prohíbe en comentario); Room/DataStore locales sin datos sensibles
  salvo M3; `LocalClipper`/`ExportWorker` trabajan solo con archivos locales
  y MediaStore.
- **CI:** `ci.yml` y `android-apk.yml` usan actions fijadas (`checkout@v4`,
  `setup-node@v4`, `setup-java@v4`, `gradle/actions/setup-gradle@v3`,
  `upload-artifact@v4`); sin secretos; el APK es debug sin firma; el wrapper
  de Gradle tiene `validateDistributionUrl=true` y apunta al dominio oficial.
- **`.env.example` y `render.yaml`:** sin valores reales; las claves van con
  `sync: false`. Producción exige `APP_USERNAME`/`APP_PASSWORD` (el servidor
  no arranca sin ellas).

## Correcciones aplicadas (resumen)

| # | Archivo | Cambio |
|---|---------|--------|
| 1 | `package.json:19` | multer `^1.4.5-lts.1` → `^2.5.0` (H1) |
| 2 | `package.json:4` | `"private": false` → `true` (B1) |
| 3 | `server.js:70-114` | `trust proxy` + limitador de intentos fallidos de Basic auth (M1) |
| 4 | `server.js:140-163` | CSP explícita en helmet (M2) |
| 5 | `server.js:180-194` | Límites multer: `files/files/fields/parts/fieldArrayIndexLimit` (H1) |
| 6 | `public/index.html:81` | Eliminado `style="margin:0"` en línea (M2) |
| 7 | `android/.../AndroidManifest.xml:18` | `allowBackup="true"` → `"false"` (M4) |
| 8 | `android/.../data/ViralCutRepository.kt:193-199` | Saneado de `fileName` en `copyUriToCache` (M5) |

Sintaxis verificada con `node --check` en `server.js`, `lib/viral-score.js` y
`lib/local-analysis.js` (sin ejecutar el proyecto). `package.json` validado
como JSON.

## Pendiente (con motivo)

| # | Acción | Motivo de no hacerlo en esta fase |
|---|--------|-----------------------------------|
| **P0** | `npm install` (regenera `package-lock.json` con multer 2.5.x) y luego `npm test` | Prohibido en esta fase; sin esto `npm ci` / la CI fallan porque el lockfile aún fija multer 1.4.5-lts.2. **Bloquea el despliegue.** |
| P1 | Abrir la app en navegador y verificar la CSP (fuentes, vista previa de vídeo, descarga ZIP) | Requiere navegador/servidor en marcha; no disponible en esta fase. |
| P2 | Migrar `basicAuthPass` a `EncryptedSharedPreferences` (M3) | Requiere nueva dependencia y compilar la app. |
| P3 | `USER node` en Dockerfile (M6) | Riesgo de permisos del disco `/app/data` en Render sin prueba de despliegue. |
| P4 | Verificación de magic bytes en subidas (M7) y sha256 de modelos (B2) | Mejoras acotadas, no bloquean. |

## Dependencias revisadas

**Backend (versiones fijadas en `package-lock.json` v3):** express 4.22.3,
helmet 8.3.0, dotenv 16.6.1, mime-types 2.1.35, uuid 11.1.1, archiver 7.0.1,
**multer 1.4.5-lts.2 → subir a 2.5.0 (H1)**; transitivas: qs 6.16.2, busboy 1.6.0,
body-parser 1.20.9, send 0.19.2, serve-static 1.16.3, path-to-regexp 0.1.13,
debug 2.6.9, cross-spawn 7.1.2, cookie 0.7.2, content-disposition 0.5.4,
archiver-utils 5.0.2, zip-stream 6.0.1, minimatch 9.0.9. Sin CVEs conocidos en
las versiones fijadas salvo multer (H1). **Python (modo local):**
faster-whisper 1.2.1, av 12.3.0, piper-tts 1.9.0, yt-dlp
2026.12.6 (Dockerfile). **Android:** AGP 8.5.2, Kotlin 2.0.20, Gradle 8.7,
Compose BOM 2024.09.00, Media3 1.4.1, Retrofit 2.11.0, OkHttp 4.12.0,
Room 2.6.1, DataStore 1.1.1, WorkManager 2.9.0, coroutines 1.8.1.

## Nota de alcance

Los directorios `node_modules/` y `.venv/` (solo `pip`) no se auditaron archivo
por archivo; se revisaron sus versiones vía `package-lock.json` /
`requirements-local.txt`. `uploads/` y `outputs/` solo se listaron, sin abrir
su contenido.
