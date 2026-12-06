#!/usr/bin/env python3
"""Transcripción local y gratuita con faster-whisper (sin API de pago).

Uso:
    python3 scripts/transcribe_local.py <audio> [--model tiny] [--language es]
        [--offset 0] [--output out.json]

Devuelve JSON con la misma forma que la transcripción de OpenAI que usa
server.js: {"text": str, "words": [{word, start, end}], "segments": [...]}.
El modelo (tiny por defecto, ~75 MB) se descarga la primera vez desde
Hugging Face y queda en caché local. No se envía audio a ningún servidor.
"""
import argparse
import json
import sys


def main():
    parser = argparse.ArgumentParser(description="Transcripción local con faster-whisper")
    parser.add_argument("audio")
    parser.add_argument("--model", default="tiny")
    parser.add_argument("--language", default="es")
    parser.add_argument("--offset", type=float, default=0.0)
    parser.add_argument("--output", default="")
    args = parser.parse_args()

    try:
        from faster_whisper import WhisperModel
    except ImportError as exc:
        print(f"ERROR: faster-whisper no instalado: {exc}", file=sys.stderr)
        print("Instala con: pip install -r requirements-local.txt", file=sys.stderr)
        return 2

    model = WhisperModel(args.model, device="cpu", compute_type="int8")
    segments, info = model.transcribe(
        args.audio,
        language=args.language,
        word_timestamps=True,
        vad_filter=True,
    )
    words = []
    segs = []
    text_parts = []
    for seg in segments:
        segs.append({
            "text": seg.text,
            "start": float(seg.start) + args.offset,
            "end": float(seg.end) + args.offset,
        })
        text_parts.append(seg.text)
        for w in (seg.words or []):
            words.append({
                "word": w.word,
                "start": float(w.start) + args.offset,
                "end": float(w.end) + args.offset,
            })
    result = {"text": " ".join(text_parts).strip(), "words": words, "segments": segs}
    out = json.dumps(result, ensure_ascii=False)
    if args.output:
        with open(args.output, "w", encoding="utf-8") as f:
            f.write(out)
    else:
        print(out)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
