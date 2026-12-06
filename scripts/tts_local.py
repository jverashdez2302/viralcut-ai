#!/usr/bin/env python3
"""Voz local y gratuita con Piper (sin API de pago).

Uso:
    python3 scripts/tts_local.py --model models/piper/es_ES-davefx-medium.onnx \
        --text "Hola, esto es una narración." --output voz.wav

Escribe un WAV 16-bit mono con la voz del modelo. El modelo se descarga una
vez (ver Dockerfile / INFORME) y queda en local; no se envía texto a ningún
servidor. Si el modelo no existe, falla con un mensaje claro en vez de
inventar audio.
"""
import argparse
import sys
import wave


def main():
    parser = argparse.ArgumentParser(description="Voz local con Piper")
    parser.add_argument("--model", required=True)
    parser.add_argument("--text", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()

    try:
        from piper_tts import PiperVoice
    except ImportError as exc:
        print(f"ERROR: piper-tts no instalado: {exc}", file=sys.stderr)
        print("Instala con: pip install -r requirements-local.txt", file=sys.stderr)
        return 2

    try:
        voice = PiperVoice.load(args.model)
    except Exception as exc:
        print(f"ERROR: no se pudo cargar el modelo de voz local {args.model}: {exc}", file=sys.stderr)
        return 3

    sample_rate = voice.config.sample_rate
    with wave.open(args.output, "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(sample_rate)
        for chunk in voice.synthesize(args.text):
            wav.writeframes(chunk.audio_int16_bytes)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
