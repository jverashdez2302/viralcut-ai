FROM node:20-bookworm-slim

# git: necesario para cualquier paso de build/despliegue que lo invoque.
# Antes no estaba instalado y fallaba con "spawn git ENOENT".
# yt-dlp se instala con versión fijada para que los builds sean reproducibles.
# Modo local gratuito: faster-whisper (transcripción) + piper-tts (voz en
# español) con versiones fijadas; av se fija en 12.3.0 porque
# faster-whisper 1.2.1 es incompatible con PyAV 14+.
RUN apt-get update && apt-get install -y --no-install-recommends \
    ffmpeg git python3 python3-pip ca-certificates curl && \
    pip3 install --break-system-packages "yt-dlp==2026.12.6" \
      "faster-whisper==1.2.1" "av==12.3.0" "piper-tts==1.9.0" && \
    rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY package*.json ./
RUN npm install --omit=dev
COPY . .
RUN mkdir -p uploads outputs models/piper
# Pre-descargar el modelo Whisper tiny (~75 MB) y la voz Piper en español
# (~61 MB) para que el modo local funcione sin esperar en el primer uso.
RUN python3 -c "from faster_whisper import WhisperModel; WhisperModel('tiny', device='cpu', compute_type='int8')" && \
    curl -sL -o models/piper/es_ES-davefx-medium.onnx https://huggingface.co/rhasspy/piper-voices/resolve/main/es/es_ES/davefx/medium/es_ES-davefx-medium.onnx && \
    curl -sL -o models/piper/es_ES-davefx-medium.onnx.json https://huggingface.co/rhasspy/piper-voices/resolve/main/es/es_ES/davefx/medium/es_ES-davefx-medium.onnx.json
ENV AI_MODE=auto \
    LOCAL_WHISPER_MODEL=tiny \
    LOCAL_WHISPER_PYTHON=python3 \
    LOCAL_TTS_MODEL=/app/models/piper/es_ES-davefx-medium.onnx
EXPOSE 3000
CMD ["npm", "start"]
