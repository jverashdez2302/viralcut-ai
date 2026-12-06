# ViralCut AI — Android

Cliente Android (Kotlin + Jetpack Compose) del backend ViralCut AI existente
(`server.js`, Node.js/Express). Arquitectura híbrida aprobada por Juan:

| Responsabilidad | Dónde ocurre |
|---|---|
| Análisis pesado: Whisper, GPT-4o-mini, detección y puntuación viral, importación de YouTube | Servidor ViralCut AI (Render, el backend de este repo) |
| Importar video local, recortar/editar, previsualizar, subtítulos, exportar 720p/1080p (9:16, 16:9, 1:1, 4:5), guardar en galería / compartir | Teléfono Android (Media3/MediaCodec) |

La app es cliente de la API del servidor. **Sin servidor configurado o sin
respuesta del servidor, la app lo dice claro y no muestra clips ni puntajes.**
Nunca hay clips, puntuaciones ni transcripciones simuladas o aleatorias.

## Fórmula de puntuación (conflicto documentado)

La fórmula canónica, aprobada por Juan y la que normaliza el backend
(`lib/viral-score.js`), es:

**gancho 25 + retención 25 + emocional 20 + sorpresa 15 + interacción 10 + claridad 5 = 100**

El prompt maestro nuevo proponía otra ponderación
(25/20/20/15/10/10). **No se usa**: en caso de conflicto manda la del
servidor. La app valida que `score == suma del desglose` y marca como
estimado el desglose cuando el servidor no lo devuelve. La puntuación es una
estimación editorial, nunca una garantía de viralidad.

## API del servidor (verificada en `server.js`)

- `GET /api/health` — estado real: FFmpeg, yt-dlp, Whisper local, TTS, `aiMode` (`openai`/`local`), `authenticationEnabled`.
- `POST /api/jobs/upload` — multipart `video` + `clipDuration` (`30`/`60`/`90`/`auto`) + `mode` opcional (`reality` o ausente/`standard`) → `202 {jobId, clipDuration, mode}`. Límite 2 GB por defecto.
- `POST /api/jobs/youtube` — `{url, authorized: true, clipDuration, mode?}` → `202 {jobId, clipDuration, mode}`. Solo contenido autorizado. YouTube: máximo 120 min (`YT_MAX_DURATION_MINUTES`, `duration <= 120 min` antes de descargar).
- `GET /api/jobs/:jobId` — `{id, status, progress, message, error, metadata, clipDuration, mode, aiMode, sourceName, clips[]}`. Los clips ya vienen ordenados por puntuación (el servidor hace `sortClips(...).slice(0, 12)`); la app los reordena por seguridad.
- `POST /api/jobs/:jobId/cancel`
- `POST /api/jobs/:jobId/clips/:clipId/render` — `{start, end, title, subtitles, voiceoverText, voice, voiceSpeed, audioMode}`. El render incrusta subtítulos karaoke (ASS) y recorta a 1080x1920. **Siempre 9:16 1080p 30 fps, un solo tramo y sin logo** (filtro fijo en `renderClip`); exige que el trabajo esté `completed` (409 si no).
- `POST /api/jobs/:jobId/export` — ZIP con los clips renderizados. Solo incluye clips con `rendered == true`; si no hay ninguno responde 400.
- `GET /media/<archivo>.mp4` — descarga del clip renderizado. **En producción exige Basic auth** (`authRequired` va antes del estático en `server.js`): la app descarga con el cliente Retrofit autenticado y la vista previa de ExoPlayer envía las mismas credenciales.
- `POST /api/jobs/:jobId/clips/:clipId/render` acepta narración (TTS); la app tiene su sección en el Editor (texto, voz, velocidad 0.75–1.25, mezclar/reemplazar).
- Auth: si el despliegue en producción define `APP_USERNAME`/`APP_PASSWORD`, la app envía Basic auth (usuario y contraseña opcionales en Ajustes). **Nunca hay claves de API en el APK**: la `OPENAI_API_KEY` vive solo en el servidor.

### Campos del clip

`{id, start, end, title, description, hook, platform, hashtags[], scoreBreakdown {hook, retention, emotion, surprise, interaction, clarity}, score, reason, shoutOnly, video, rendered, duration, fileName}`.

### Mapeo de duraciones (UI → backend)

La UI ofrece 6 opciones; el backend solo acepta `30` / `60` / `90` / `auto`
(`normalizeClipDuration` en `lib/viral-score.js`). El mapeo es explícito y
visible en la UI (cada opción muestra su nota); nunca se promete una
duración que el servidor no genera:

| Opción en la UI | Se envía al servidor | Qué hace el servidor de verdad |
|---|---|---|
| Automática (18–60 s) | `auto` | Elige la mejor duración entre 18 y 60 s |
| 30 segundos | `30` | Acepta clips de 20–40 s (tolerancia ±10 s) |
| 30–60 segundos | `auto` | El servidor no tiene rango 30–60: se usa Automática (18–60 s) |
| 60–90 segundos | `90` | Devuelve clips de 80–100 s (tolerancia ±10 s sobre 90 s) |
| Hasta 3 minutos | `90` | El servidor NO genera clips de 3 min: su objetivo máximo es 90 s y el render no pasa de 120 s |
| Personalizada (3–180 s) | el más cercano: ≤45→`30`, ≤75→`60`, resto→`90` | Más de 120 s se limita a 90 s |

La opción elegida se guarda en Ajustes (`durationChoice`) por separado del
valor enviado (`clipDuration`), porque dos opciones comparten el mismo
valor (`auto`). Los ajustes viejos que solo guardaban `clipDuration`
migran así: `30` → 30 segundos, `60`/`90` → Personalizada con esos
segundos, `auto` → Automática.

### Limitaciones reales de la API actual (la app las respeta)

- **No hay endpoint de Live Radar / monitoreo en vivo.** La pantalla "Clipping en vivo" lo explica y ofrece importar la grabación. No se declara terminado.
- **La respuesta del trabajo NO incluye la transcripción ni los word timestamps.** Por eso la edición de subtítulos palabra por palabra en la app es manual; el render del servidor ya incrusta subtítulos karaoke en el MP4.
- **El servidor SÍ distingue el modo "Reality Viral" (desde el backend v1.1.0 + modo reality).** La app envía `mode: "reality"` junto a `clipDuration` (multipart en subida, campo JSON en YouTube); el backend lo valida (`normalizeJobMode` en `lib/viral-score.js`: solo `reality`/`standard`; un valor desconocido se normaliza a `standard`, no se rechaza con 400), lo persiste en el trabajo y lo devuelve en la respuesta `202` y en `GET /api/jobs/:jobId`. En el **análisis local** (Whisper + reglas) aplica un ajuste Reality acotado y documentado sobre la transcripción real: marcadores dominicanos explícitos en el texto (jerga, retos, risas, enfrentamientos, turnos de palabra) con bonos de +1/+2 por componente, siempre dentro de los pesos canónicos 25/25/20/15/10/5 y sin superar 100 (ver `REALITY_MARKERS` y `applyRealityAdjustment` en `lib/local-analysis.js`). El ajuste es heurística sobre texto, no detección de acento por audio. En la ruta OpenAI el modo se persiste y se devuelve, pero el prompt de GPT aún no se adapta a reality (pendiente, ver abajo).
- **Seguimiento facial / del hablante:** no implementado en el backend. El recorte local es centrado; el seguimiento del hablante queda pendiente del servidor.
- **Render del servidor fijo:** siempre 9:16 1080p 30 fps, un solo tramo, sin logo. Aspecto, resolución, unión de tramos, quitar silencios y marca solo existen en exportación local.

## Qué se completó (Fase 2, 6 dic 2026)

Flujo completo: pegar enlace de YouTube autorizado o elegir video local →
elegir duración → GENERAR CLIPS (o MODO AUTOMÁTICO) → lista ordenada por
puntuación viral real del servidor con explicación breve por clip (motivo +
desglose 25/25/20/15/10/5) → editar / exportar / compartir.

- **MODO AUTOMÁTICO** (Importar y Inicio): una acción que analiza el video, toma el clip con mayor puntuación real, lo renderiza en el servidor en 9:16 con subtítulos, prepara sus 5 títulos/descripción/hashtags/gancho y lo guarda en la galería. La pantalla de Clipping con IA muestra los 4 pasos reales (analizar → elegir mejor clip → renderizar → guardar) y el motivo exacto si algo falla; nunca muestra un clip como listo si no lo está.
- **Duraciones** con el mapeo de arriba, visible en la UI y con pruebas unitarias (`DurationMappingTest`).
- **Reality Viral**: interruptor en Importar y Ajustes; envía `mode=reality` al servidor, que ya lo aplica en el análisis local (bonos acotados por marcadores dominicanos en la transcripción). Los textos de la UI que decían que el servidor lo ignoraba quedaron desactualizados y hay que corregirlos en la app (pendiente, ver abajo).
- **Reencuadre** 9:16 / 16:9 / 1:1 / 4:5 en exportación local (recorte centrado, `LocalClipper.cropFractions`).
- **Subtítulos palabra por palabra**: desde el servidor (karaoke ASS incrustado en el render); la edición fina en la app es manual hasta que la API exponga los word timestamps. Plantillas propias en la pantalla de Plantillas.
- **Editor**: recortar (línea de tiempo 3–120 s), **unir** hasta 6 tramos en un solo video (Media3 Composition), **quitar silencios** (decodifica el audio en el teléfono, RMS por ventanas de 100 ms, umbral −40 dBFS; si no se puede analizar, no se corta nada), subtítulos sí/no, **marca @ElMásViralRD opcional** centrada al 50% con borde negro (OverlayEffect; nunca obligatoria), títulos, velocidad 1.2x, **narración con IA** (texto, voz alloy/echo/fable/onyx/nova/shimmer, velocidad 0.75–1.25, mezclar/reemplazar audio).
- **5 títulos + descripción + hashtags (máx. 5) + gancho por clip** (`SocialCopyBuilder`, solo con datos reales del servidor), con copiar y compartir. También título para YouTube Shorts, texto de portada y comentario para fomentar respuestas.
- **Exportación MP4 720p/1080p; 2K/4K solo si el codificador H.264 del dispositivo lo declara** (`ExportCapabilities` pregunta a `MediaCodecList`; si no, la opción aparece desactivada con su motivo). **30/60 FPS según la fuente** (Transformer conserva el FPS original; el editor muestra el FPS de la fuente cuando el sistema lo expone; el render del servidor fija 30 fps). Guardado en galería (Movies/ViralCut AI) y compartir. Sin marcas de agua obligatorias.
- **Proyectos guardados** (Room: proyectos, clips detectados con su puntuación, exportaciones).
- **Descarga guiada de modelos**: los modelos (Whisper/Piper) viven en el servidor, no en el teléfono. Si el servidor no tiene Whisper local listo o no tiene IA configurada, la tarjeta de estado en Inicio muestra qué falta y qué debe hacer el operador (descargar el modelo o configurar `OPENAI_API_KEY` con facturación).
- **Funciones locales sin internet** (ver tabla abajo) y mensajes claros de qué necesita servidor o clave OpenAI en Inicio y Ajustes.
- **Vista previa con autenticación**: ExoPlayer envía el Basic auth de Ajustes al reproducir `/media/...` (en producción ese estático exige login; antes la vista previa daba 401).

## Local vs. servidor

| Función | Local (sin internet) | Servidor |
|---|---|---|
| Importar video del teléfono / Drive | ✓ | — |
| Importar desde YouTube autorizado | — | ✓ (yt-dlp, máx. 120 min) |
| Detectar momentos y puntuación viral | — | ✓ (Whisper + GPT-4o-mini o reglas locales) |
| Recortar, unir tramos, quitar silencios | ✓ (Media3) | — |
| Reencuadre 9:16/16:9/1:1/4:5 | ✓ | fijo 9:16 |
| Subtítulos karaoke palabra por palabra | — | ✓ (render) |
| Plantillas de subtítulos (vista previa) | ✓ | — |
| Marca @ElMásViralRD opcional | ✓ | — (el render no acepta logo) |
| Narración con IA (texto a voz) | — | ✓ (OpenAI TTS o Piper local) |
| 5 títulos + descripción + hashtags + gancho | ✓ (con datos del servidor) | datos del servidor |
| Exportar MP4 720p/1080p/2K/4K* | ✓ (galería) | ZIP de clips renderizados |
| Guardar proyectos | ✓ (Room) | — |
| Clipping en vivo / Live Radar | — | — (sin endpoint) |
| Seguimiento facial / del hablante | — | — (pendiente) |

\* 2K/4K solo si el codificador del dispositivo lo declara; exportar por encima de la resolución de la fuente no añade detalle real.

## Estructura

```
android/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
├── app/
│   ├── build.gradle.kts            # AGP 8.5.2, Kotlin 2.0.20, Compose BOM 2024.09.00, Media3 1.4.1
│   ├── src/main/AndroidManifest.xml
│   ├── src/main/java/com/elmasviralrd/viralcutai/
│   │   ├── MainActivity.kt / ViralCutApp.kt / AppViewModel.kt  # AppViewModel: modo automático
│   │   ├── data/                   # ApiModels, ViralCutApi, ApiClient, SettingsStore, ViralCutRepository
│   │   │   └── local/AppDatabase.kt  # Room: proyectos, clips guardados, exportaciones
│   │   ├── domain/                 # ScoreMath (fórmula canónica), Models (duraciones, aspectos, resoluciones), SocialCopyBuilder
│   │   ├── media/                  # LocalClipper (Media3 Transformer: recorte, unión, silencios, marca),
│   │   │                           #   ExportWorker (WorkManager), GallerySaver, Watermark,
│   │   │                           #   SilenceDetector, ExportCapabilities
│   │   ├── ui/theme/               # Grafito + violeta eléctrico/azul, modo oscuro
│   │   ├── ui/navigation/NavGraph.kt
│   │   ├── ui/components/Components.kt  # ClipCard, ScoreBadge, ScoreBreakdownBar, ServerStatusCard, DurationPicker
│   │   └── ui/screens/             # Inicio, Importar, Clipping IA, En vivo, Clips,
│   │                               #   Editor, Plantillas, Proyectos, Exportaciones, Ajustes
│   └── src/test/java/.../          # ScoreMathTest, ApiMappingTest, LocalExportTest,
│                                   #   DurationMappingTest, SilenceSegmentsTest
└── README_ANDROID.md               # este archivo
```

Pantallas (todas en español, modo oscuro grafito + violeta eléctrico/azul):
Inicio (botones **GENERAR CLIPS CON IA** y **MODO AUTOMÁTICO**), Nuevo proyecto / Importar video
(local, YouTube autorizado, Drive mediante el selector del sistema),
Clipping con IA (progreso real + estado del modo automático), Clipping en vivo, Clips detectados,
Editor (línea de tiempo, unir tramos, quitar silencios, marca, velocidad 1.2x opcional, subtítulos,
aspecto, resolución, narración con IA, textos para redes), Plantillas de subtítulos (5 estilos originales),
Proyectos guardados, Exportaciones, Configuración.

## Configurar la URL del servidor (Render)

1. Despliega el backend de este repo en Render (ver `DEPLOY.md` y `render.yaml`
   en la raíz). El servicio debe estar en marcha y accesible por HTTPS.
2. En la app: **Ajustes → URL del servidor** y escribe la URL base, por ejemplo
   `https://viralcut-ai.onrender.com` (sin barra final; la app la normaliza).
3. Si el despliegue exige login (`APP_USERNAME`/`APP_PASSWORD` en Render),
   escribe ese usuario y contraseña en Ajustes (se guardan solo en el teléfono).
4. Pulsa **Guardar y comprobar conexión**. La pantalla de Inicio muestra el
   estado real: modo IA (OpenAI o local gratuito), FFmpeg y YouTube.
5. Sin URL, la app solo edita/exporta en local y lo indica en cada pantalla.

> No hay URL por defecto inventada. Si el servidor no responde, la app muestra
> el error exacto en vez de fingir resultados.

## Compilar en Android Studio

1. Abre la carpeta `android/` en Android Studio (Hedgehog o superior).
2. Android Studio descargará el Gradle Wrapper y el SDK (API 34, JDK 17).
   Si pide el wrapper, acepta generarlo (`gradle wrapper`).
3. **Run ▶** con un dispositivo o emulador (minSdk 26, Android 8.0+).
4. Pruebas unitarias: `./gradlew testDebugUnitTest` (o `gradle testDebugUnitTest`
   si aún no tienes el wrapper generado).

## Obtener el APK desde el móvil (GitHub Actions)

1. Haz push de la rama `dev/viralcut-ai-fixes` a GitHub (cuando Juan lo autorice;
   **no hay push automático**).
2. En GitHub: **Actions → Android APK →** última ejecución en verde.
3. Baja hasta **Artifacts → viralcut-ai-debug-apk** y descarga el ZIP.
4. Extrae `app-debug.apk` en el móvil e instálalo (permite "instalar apps
   desconocidas" para el navegador o el gestor de archivos).
5. Abre ViralCut AI → Ajustes → pega la URL del servidor Render.

El workflow (`.github/workflows/android-apk.yml`) corre las pruebas unitarias
y compila `assembleDebug` con JDK 17 + Gradle 8.7. El APK es **debug, sin
firmar para distribución**: sirve para pruebas. El APK release firmado es un
paso manual (Android Studio → Build → Generate Signed App Bundle / APK, con
un keystore propio que **nunca** se sube al repo).

## Qué funciona sin servidor (modo sin conexión)

- Importar archivos locales, recortar videos, unir tramos, quitar silencios, añadir la marca opcional, editar subtítulos (manual),
  reproducir proyectos, exportar en local a la galería (720p/1080p; 2K/4K si el dispositivo lo permite).
- Lo que necesita servidor: detección de momentos virales y puntuación,
  transcripción, importar desde YouTube, render con subtítulos karaoke, narración con IA.

## Reglas que cumple la app

- Máximo 5 hashtags en cualquier texto generado; textos solo a partir de datos
  reales del servidor (título, descripción, gancho, motivo); sin titulares
  falsos ni citas inventadas.
- Solo contenido propio o autorizado; no descarga ni reutiliza video de
  Instagram; sin música añadida por defecto.
- Sin marcas de agua obligatorias; guardado automático de proyectos (Room).
- Modo económico: reduce datos y batería (Ajustes).
- Sin secretos en el código: ni claves de API ni credenciales en el APK.

## Incoherencias encontradas entre la app y el backend (Fase 2)

1. **Vista previa 401 en producción (CORREGIDA).** `server.js:159` aplica `authRequired` antes de `app.use("/media", ...)` (línea 171): en producción los MP4 renderizados exigen Basic auth. El ExoPlayer del Editor pedía la URL sin credenciales, así que la vista previa del clip renderizado fallaba. Ahora el reproductor envía el Basic auth de Ajustes y la descarga del modo automático usa el cliente Retrofit autenticado (`downloadMedia`).
2. **El modo `reality` se enviaba pero el servidor lo ignoraba (CORREGIDO en el backend y en la UI).** La app ya lo enviaba (`mode=reality`); el backend ahora lo lee en ambos endpoints, lo valida, lo persiste y lo devuelve, y aplica el ajuste Reality en el análisis local. Los textos de la UI (`ImportScreen`, `SettingsScreen`) y el comentario de `ApiModels.kt` ya fueron corregidos para decirlo.
3. **El render del servidor es fijo y la UI no lo decía (CORREGIDA).** El editor ofrecía aspecto/resolución como si aplicaran al render del servidor; en realidad el filtro es fijo (`scale=1080:1920, crop, -r 30`). Ahora el Editor indica qué aplica solo a la exportación local.
4. **El servidor ordena los clips, pero la app confiaba en ese orden (ENDURECIDO).** `server.js` hace `sortClips(...).slice(0, 12)`; las pantallas ahora reordenan por puntuación de forma explícita.
5. **Ajustes viejos de duración (`60`/`90`) no tenían opción en la UI nueva (MIGRADO).** Se recuperan como Personalizada con esos segundos.

## Pendiente (NO terminado, no se declara como hecho)

- [ ] Live Radar / clipping en vivo en el servidor (sin endpoint hoy).
- [ ] Seguimiento facial y del hablante en el servidor; recorte local centrado por ahora.
- [ ] Exponer transcripción y word timestamps en `GET /api/jobs/:jobId` para editar subtítulos palabra por palabra.
- [x] Corregir en la app los textos de UI que decían que el servidor ignora el modo `reality` (`ImportScreen`, `SettingsScreen`, `ApiModels.kt`): corregidos el 6 dic 2026 por el coordinador.
- [ ] Adaptar el prompt de GPT al modo `reality` en la ruta OpenAI del backend (hoy el modo se persiste, pero el ajuste Reality solo existe en el análisis local; verificar con clave OpenAI, no simular).
- [ ] Soporte del modo `reality` en el backend (IMPLEMENTADO para el análisis local; pendiente la ruta OpenAI, ver arriba).
- [ ] Render del servidor con otro aspecto/resolución/marca (hoy fijo 9:16 1080p 30 fps sin logo).
- [ ] Contraseña Basic en `EncryptedSharedPreferences` (auditoría M3): hoy va en DataStore sin cifrar; `allowBackup=false` ya mitiga la copia de seguridad.
- [ ] APK release firmado (paso manual con keystore propio).
- [ ] Push a GitHub y despliegue en Render (pendiente de autorización de Juan).
- [ ] `OPENAI_API_KEY` con facturación, o Whisper local listo en el servidor, para análisis real.
- [ ] P0 del backend (otro agente): `npm install` + `npm test` tras subir multer a ^2.5.0 — sin eso la CI falla y no se debe desplegar ni compilar el APK.

## Verificación realizada en esta VM

- Leídos `server.js`, `lib/viral-score.js`, `lib/local-analysis.js`, `public/app.js` y `.github/workflows/ci.yml`:
  la API, la fórmula canónica, el mapeo de duraciones, el filtro fijo del render y los formatos de job/clip son los reales del repo.
- Verificadas en la documentación oficial de Android las APIs nuevas usadas: `BitmapOverlay.createStaticBitmapOverlay(Bitmap)` (Media3 Effect), `Composition.Builder` + `EditedMediaItemSequence(List)` + `Transformer.start(Composition, String)` para unir tramos.
- Revisadas a mano las fórmulas de las pruebas unitarias (pesos 25/25/20/15/10/5,
  límites 3–120 s, dimensiones de exportación y recortes por aspecto, mapeo de duraciones, construcción de tramos sin silencio).
- **NO verificado: compilación ni APK.** En esta VM no hay Java ni Android SDK
  (`java: command not found`, sin `ANDROID_HOME`, sin `kotlinc`), así que no se pudo correr
  `./gradlew test` ni `assembleDebug`. La primera compilación real ocurrirá en
  GitHub Actions tras el push. Si Actions falla, el error estará en el log del
  job `Android APK` y habrá que corregirlo ahí, no afirmar que el APK existe.
