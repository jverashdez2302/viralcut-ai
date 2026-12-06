# ViralCut AI Android — BUILD_LOG

**Fecha:** 2026-12-06 ~05:53–06:15 AST
**Ingeniero de build:** subagente (Muse Spark)
**Resultado: NO HAY APK.** La compilación local es imposible en esta VM por una
restricción de red del sandbox (ver §5). El código Kotlin NO se tocó: el fallo
ocurre antes de que Gradle llegue a evaluar el proyecto. El desbloqueo es el
workflow de GitHub Actions (corregido y validado, §6) o habilitar TCP directo
en los ajustes de Muse (§5.3).

---

## 1. Herramientas instaladas (fuera del repo, en `~/.viralcut-build/`)

| Herramienta | Versión | Origen / verificación |
|---|---|---|
| JDK Temurin 17 | **17.0.21.1+2** (`openjdk version "17.0.21.1" 2026-11-17`) | `api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse`, tarball 193.630.735 bytes |
| Gradle | **8.7** | `services.gradle.org/distributions/gradle-8.7-bin.zip`, 134.184.980 bytes; `gradle --version` OK |
| Android cmdline-tools | **11076708_latest** | `dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip`, 153.607.504 bytes |
| Android SDK platform | **android-34** (ext12_r01) | `platform-34-ext12_r01.zip`, 63.559.957 bytes; `android.jar` presente |
| Android build-tools | **34.0.0** | `build-tools_r34-linux.zip`, 61.224.257 bytes; `aapt2 version` → `Android Asset Packaging Tool (aapt) 2.19-10229193` |
| Android platform-tools | **37.0.3** | `platform-tools_r37.0.3-linux.zip`; `adb --version` → `Android Debug Bridge version 1.0.41 / Version 37.0.3-16887417` |
| Licencias SDK | aceptadas | archivos `licenses/android-sdk-license` (hashes 8933bad1…, d56f5187…, 24333f8a…) y `android-sdk-preview-license` creados a mano |

**Desviación documentada sobre `/tmp`:** la tarea pedía instalar en `/tmp`, pero
`/tmp` es un tmpfs de **512 MB** (`df -h`: `tmpfs 512M … /tmp`) y solo el
toolchain descomprimido ocupa ~1,5 GB (JDK ~317 MB + SDK 446 MB + Gradle ~130 MB
+ cachés). Se instaló en `~/.viralcut-build/` (disco persistente, 118 GB libres),
fuera del repo, como pedía la tarea en espíritu. `/var/tmp` (tmpfs 2 GB) tampoco
habría bastado con holgura para Gradle + dependencias.

**Desviación documentada sobre el home de Gradle:** el shell usa `HOME=/home/hatch`,
pero Java calcula `user.home` desde la entrada passwd del UID 0 → **`/root`**.
El home real de Gradle es **`/root/.gradle`** (ahí viven `daemon/` y
`registry.bin`); el `~/.gradle/gradle.properties` con el proxy que se escribió
al principio **no lo lee Gradle**. Para builds locales futuros hay que exportar
`GRADLE_USER_HOME` explícitamente o escribir el `gradle.properties` en
`/root/.gradle/`. (En GitHub Actions esto no aplica.)

**`./gradlew` no existe en el repo:** `android/` solo tiene
`gradle/wrapper/gradle-wrapper.properties` (Gradle 8.7); faltan `gradlew` y
`gradlew.bat`. Por eso se usó el binario de Gradle 8.7 instalado. El workflow
de CI no lo necesita (usa `gradle/actions/setup-gradle`). No se generó el
wrapper para no añadir archivos al repo sin orden expresa; generarlo es
`gradle wrapper` dentro de `android/`.

## 2. Comandos ejecutados (resumen)

1. `curl -sL -o temurin17.tar.gz <Adoptium API 17>` → OK (193 MB).
2. `tar xzf temurin17.tar.gz` → JDK 17.0.21.1+2, `java -version` OK.
3. `curl -sL -o cmdline-tools.zip <dl.google.com …11076708_latest>` → OK; `unzip -t` OK.
4. `sdkmanager --licenses` → **FALLA** (ver §5.1): `java.util.NoSuchElementException`
   en `HttpURLConnection.doTunneling0` — el `sdkmanager` no atraviesa el proxy
   de egress aunque se le pasen `-Dhttps.proxyHost/Port/User/Password`.
5. Descarga directa con `curl` (el proxy sí funciona para curl) de
   `platform-34-ext12_r01.zip`, `build-tools_r34-linux.zip`,
   `platform-tools_r37.0.3-linux.zip` (nombres exactos tomados de
   `repository2-1.xml`) → OK; `unzip -t` OK; extraídos a la estructura del SDK
   (`platforms/android-34`, `build-tools/34.0.0`, `platform-tools/`). Nota: el
   zip de build-tools extrae como `android-14`, se renombró a `34.0.0`.
   (Un intento con las 3 descargas en paralelo perdió 2 zips; se repitieron en
   primer plano sin problema.)
6. Proxy para Gradle en `~/.gradle/gradle.properties` (`systemProp.http/https.proxyHost=…`,
   usuario/clave del proxy de egress tomados de `$https_proxy`) + `kotlin.daemon.jvmargs=-Xmx768m`,
   `org.gradle.workers.max=1`. **Nota:** por el punto del home real (§1), Gradle
   no leyó este archivo; no llegó a importar porque el build muere antes.
7. `gradle testDebugUnitTest --stacktrace` → **EXIT=1** (ver §3).
8. `gradle testDebugUnitTest --no-daemon --max-workers=1 --stacktrace` → **EXIT=1**, mismo error.
9. `gradle help --no-daemon` → **EXIT=1**, mismo error (el fallo no depende de la tarea).
10. `gradle --status` → daemons 4505, 4650, 5027, 5244, 5804… todos `STOPPED`.
11. Diagnóstico: lectura de `/root/.gradle/daemon/8.7/daemon-*.out.log` y
    reproducción mínima Java de loopback TCP (ver §5.2).
12. `python3 -c "import yaml; yaml.safe_load(...)"` sobre el workflow → **YAML OK**.

## 3. Tests unitarios — resultado exacto

**0 tests ejecutados (0 pasados, 0 fallados).** Ningún test llegó a correr: Gradle
no pudo iniciar el build en ninguno de los 4 intentos. Los 5 archivos de test
existen y no se modificaron:

- `android/app/src/test/java/com/elmasviralrd/viralcutai/ScoreMathTest.kt`
- `android/app/src/test/java/com/elmasviralrd/viralcutai/LocalExportTest.kt`
- `android/app/src/test/java/com/elmasviralrd/viralcutai/ApiMappingTest.kt`
- `android/app/src/test/java/com/elmasviralrd/viralcutai/SilenceSegmentsTest.kt`
- `android/app/src/test/java/com/elmasviralrd/viralcutai/DurationMappingTest.kt`

Error exacto en los 4 intentos (de `/tmp/gradle-test.log`):

```
Starting a Gradle Daemon (subsequent builds will be faster)

FAILURE: Build failed with an exception.

* What went wrong:
Could not receive a message from the daemon.

Caused by: org.gradle.internal.remote.internal.MessageIOException:
  Could not read message from '/127.0.0.1:39439'.
Caused by: java.lang.IllegalArgumentException: Unexpected type tag 109 found.
  at org.gradle.internal.serialize.DefaultSerializerRegistry$TaggedTypeSerializer.read(...)
```

(Puertos distintos en cada intento: 39439, 42649, 39891, 46607, 36037 — siempre
el mismo `type tag 109`.)

## 4. Compilación — resultado exacto

**No se produjo ningún APK.** `assembleDebug` / `assembleRelease` no llegaron a
ejecutarse: el mismo fallo del daemon bloquea cualquier tarea de Gradle.
No existe `android/app/build/` (verificado: sin directorio `app/build`, sin
`*.apk` en el repo). Por tanto **no se copió nada** a
`deliverables/ViralCut_AI.apk` — copiar un APK inexistente o inventado habría
sido falso; la tarea prohíbe expresamente inventar un APK.

Tampoco se pudo verificar `aapt dump badging` / `apkanalyzer` / `adb install`:
no hay APK que verificar. `adb` sin dispositivo no se llegó a probar por no
haber artefacto.

**No se modificó ningún archivo Kotlin** (no se llegó a ningún error de código:
el fallo es previo a la evaluación del proyecto) y **no se tocó `server.js` ni
`package.json`**.

## 5. Causa raíz (verificada, no una hipótesis)

### 5.1 El daemon de Gradle sí arranca y escucha — el cliente no puede hablar con él

Del log `/root/.gradle/daemon/8.7/daemon-5804.out.log`:

```
Daemon server started.
Listening on [c5acaad7-… port:36037, addresses:[localhost/127.0.0.1]].
Completed writing the daemon greeting. Closing streams...
```

El daemon queda `Busy` y nunca registra ninguna conexión entrante; 10 s después
se autodestruye porque el cliente lo borró del registry por fallo de comunicación.
El problema es el canal cliente↔daemon (TCP a `127.0.0.1:<puerto efímero>`).

### 5.2 Reproducción mínima: el sandbox intercepta el TCP de Java (incluido loopback)

Programa Java mínimo (servidor `ServerSocket` en `127.0.0.1:0` + cliente
`Socket("127.0.0.1", puerto)` en el mismo proceso). El servidor nunca acepta
la conexión y el cliente recibe esto en lugar de `hello-java-loopback`:

```
muse: Other TCP connections is turned off for this assistant. To allow it,
ask the user to open Muse settings -> Permissions -> Direct network protocols
and switch other_tcp from Deny to Ask.
```

- El primer byte es `m` = **0x6D = 109 decimal** → exactamente el
  `Unexpected type tag 109 found` de Gradle.
- Prueba de control en Python en el mismo entorno: servidor+cliente loopback
  en un proceso sí funcionó (`hello-loopback`), y conectar a un puerto sin
  escucha da el `Connection refused` normal. El bloqueo afecta al TCP que
  origina Java/Gradle en este sandbox (permiso `other_tcp` en `Deny`).

### 5.3 Desbloqueo (dos vías, solo una está en manos del agente)

1. **Vía recomendada — GitHub Actions (sin tocar permisos):** hacer push de la
   rama a GitHub y ejecutar el workflow `Android APK` (ver §6). En el runner
   `ubuntu-latest` el loopback funciona y el build es el mismo que se intentó
   aquí. **Bloqueo actual: no hay credenciales de push en esta VM** (por orden
   de la tarea no se hizo push).
2. **Vía local:** que Juan (o quien gestione Muse) abra
   `Muse settings → Permissions → Direct network protocols` y cambie
   `other_tcp` de `Deny` a `Ask`. Con TCP directo permitido, el daemon de
   Gradle podrá comunicarse por loopback y el build local debería funcionar
   con el toolchain ya instalado en `~/.viralcut-build/`.

**Riesgo secundario para el build local (no es la causa actual):** la RAM.
Durante los intentos solo había ~600 MB libres (dos `transcribe.py` de Whisper
del bot de Telegram consumían ~3,4 GB); el daemon pide `-Xmx2048m` (de
`android/gradle.properties`) y el daemon de Kotlin otros ~768 MB. Aunque se
habilite TCP, conviene compilar cuando el ciclo del bot no esté transcribiendo,
o bajar `org.gradle.jvmargs` temporalmente. La VM tiene 7,7 GB en total.

## 6. Workflow `.github/workflows/android-apk.yml` — revisión y corrección

**Estado: corregido y validado en sintaxis YAML** (`yaml.safe_load` → OK, 1 job
`build-apk`, 7 pasos).

Hallazgos de la revisión:

- Correcto: `setup-java@v4` Temurin 17 (lo que exige AGP 8.5.2), `gradle/actions/setup-gradle@v3`
  con Gradle 8.7, `gradle testDebugUnitTest` y `gradle assembleDebug` con
  `working-directory: android`, y `upload-artifact@v4` con ruta
  `android/app/build/outputs/apk/debug/app-debug.apk` (las rutas de los pasos
  `uses:` son relativas a la raíz del repo; `defaults.run.working-directory`
  solo afecta a pasos `run:`, así que esa ruta está bien).
- Correcto: el workflow no necesita `gradlew` (usa Gradle del sistema).
- **Corrección aplicada (único cambio):** se añadió el paso
  `Instalar SDK Android 34` entre la instalación de Gradle y los tests:
  acepta licencias con `sdkmanager --licenses` e instala explícitamente
  `platform-tools`, `platforms;android-34` y `build-tools;34.0.0`, y verifica
  que quedaron instalados. El runner `ubuntu-latest` trae un SDK preinstalado,
  pero sin garantía de que incluya exactamente android-34 + build-tools 34.0.0;
  instalarlos explícitamente hace el build hermético frente a cambios de la
  imagen del runner.
- No se tocó nada más del workflow. Sigue siendo APK **debug** (firmado con
  clave debug, válido para pruebas, no para Play Store); el release firmado
  queda como paso manual, como ya documenta `android/README_ANDROID.md`.

**Paso concreto que desbloquea el APK:**

```bash
cd ~/workspace/viralcut-ai
git add .github/workflows/android-apk.yml
git commit -m "CI Android: instalar SDK 34 explícito para el build del APK"
git push origin <rama>        # p. ej. main o dev/viralcut-ai-fixes
```

Luego en GitHub: pestaña **Actions → Android APK → Run workflow**
(o el push a `main` / `dev/viralcut-ai-fixes` con cambios en `android/**` lo
dispara solo). El artefacto `viralcut-ai-debug-apk` contendrá
`app-debug.apk` (retención 30 días). Con el APK en mano, verificar:

```bash
aapt2 dump badging app-debug.apk   # paquete com.elmasviralrd.viralcutai, versionCode 1, versionName 1.0.0, minSdk 26, targetSdk 34
apkanalyzer apk summary app-debug.apk
```

## 7. Qué quedó pendiente

1. **APK:** no existe. Desbloqueo: push + ejecutar la Action (§6), o habilitar
   `other_tcp` (§5.3) y reintentar el build local con el toolchain ya instalado.
2. **Tests unitarios:** no se ejecutaron (0/0). Se ejecutan solos en la Action
   (`gradle testDebugUnitTest`) antes de compilar el APK.
3. **Verificación del APK** (badging, tamaño, ABIs, `adb`): pendiente de que
   exista el artefacto de la Action.
4. **`./gradlew`:** el repo no trae los scripts wrapper. Opción: correr
   `gradle wrapper` dentro de `android/` y commitear `gradlew` + `gradlew.bat`
   (+ `gradle/wrapper/gradle-wrapper.jar`) para que `./gradlew` funcione como
   indica la tarea original. No se hizo por no estar ordenado.
5. **Limpieza (opcional, no urgente):** el toolchain queda en
   `~/.viralcut-build/` (~1,5 GB: JDK, Gradle 8.7, SDK 34, zips descargados)
   para reutilizarlo cuando se desbloquee el TCP local; borrarlo es seguro si
   se prefiere recompilar todo desde la Action.
6. **Clave del proxy de egress:** quedó escrita en `~/.gradle/gradle.properties`
   (modo 600, fuera del repo). No se incluye en este log ni en ningún reporte.
   Si el build local deja de necesitarse, borrar ese archivo.

## 8. Archivos producidos por esta tarea

- `~/workspace/viralcut-ai/deliverables/BUILD_LOG.md` (este archivo).
- `~/workspace/viralcut-ai/.github/workflows/android-apk.yml` (corregido: paso de instalación del SDK 34).
- `~/workspace/viralcut-ai/deliverables/ViralCut_AI.apk` — **NO CREADO** (no hay APK real).
