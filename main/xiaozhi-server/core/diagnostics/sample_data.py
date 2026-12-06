"""Built-in and user-supplied test media for model diagnostics."""

from __future__ import annotations

import base64
import binascii
import io
import wave
from pathlib import Path

# 1x1 JPEG, kept inline so no model test depends on a network download.
BUILTIN_JPEG_BASE64 = (
    "/9j/4AAQSkZJRgABAQEAYABgAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRof"
    "Hh0aHBwcJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPDs0NDT/wAALCAABAAEBAREA/8QAFAAB"
    "AQAAAAAAAAAAAAAAAAAAAAv/xAAUEAEAAAAAAAAAAAAAAAAAAAAA/8QAFBEBAAAAAAAAAAAA"
    "AAAAAAAAAP/aAAwDAQACEQMRAD8AmAA//9k="
)

FRAME_BYTES = 960  # 16kHz, 16-bit mono, 60ms
MAX_AUDIO_BYTES = 32000  # first 2 seconds is enough for a connectivity probe


def _project_root() -> Path:
    return Path(__file__).resolve().parents[2]


def builtin_pcm() -> bytes:
    path = _project_root() / "config" / "assets" / "wakeup_words_short.wav"
    with wave.open(str(path), "rb") as wav:
        if wav.getframerate() != 16000 or wav.getsampwidth() != 2 or wav.getnchannels() != 1:
            raise ValueError("内置测试音频不是 16kHz/16bit/单声道")
        return wav.readframes(wav.getnframes())[:MAX_AUDIO_BYTES]


def decode_audio_base64(audio_base64: str | None) -> bytes:
    """Decode WAV or raw PCM base64; fall back to the built-in sample."""
    if not audio_base64:
        return builtin_pcm()
    try:
        raw = base64.b64decode(audio_base64)
    except (binascii.Error, ValueError) as exc:
        raise ValueError("音频 base64 格式不正确") from exc
    if not raw:
        return builtin_pcm()
    if raw[:4] == b"RIFF":
        with wave.open(io.BytesIO(raw), "rb") as wav:
            if wav.getframerate() != 16000 or wav.getsampwidth() != 2 or wav.getnchannels() != 1:
                raise ValueError("上传音频需为 16kHz/16bit/单声道 WAV")
            raw = wav.readframes(wav.getnframes())
    return raw[:MAX_AUDIO_BYTES]


def pcm_frames(payload: dict) -> list[bytes]:
    pcm = decode_audio_base64(payload.get("audioBase64"))
    if not pcm:
        raise ValueError("测试音频为空")
    return [pcm[i:i + FRAME_BYTES] for i in range(0, len(pcm), FRAME_BYTES)]


def builtin_image_base64(payload: dict) -> str:
    image = payload.get("imageBase64")
    return image if isinstance(image, str) and image.strip() else BUILTIN_JPEG_BASE64
