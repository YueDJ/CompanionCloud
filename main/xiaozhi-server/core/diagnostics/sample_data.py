"""Built-in and user-supplied test media for model diagnostics.

The probe consumes exactly one thing: 16 kHz / 16-bit / mono PCM. Everything
that reaches it — built-in sample, uploaded file, direct API caller — is
normalised here, and every failure returns a human readable Chinese sentence
instead of silently degrading to "识别不到内容".

Why so much care about audio: the previous version truncated *any* input to
32000 bytes (1 second) and treated every non-WAV upload as raw PCM. A 5 second
M4A recording therefore arrived as one second of compressed bytes, the ASR
provider answered with an empty transcript, and the UI reported "未识别到语音
内容" — indistinguishable from an upload that never left the browser.
"""

from __future__ import annotations

import array
import base64
import binascii
import io
import os
import shutil
import subprocess
import sys
import tempfile
import wave
from dataclasses import dataclass
from pathlib import Path


# 1x1 JPEG, kept inline so no model test depends on a network download.
BUILTIN_JPEG_BASE64 = (
    "/9j/4AAQSkZJRgABAQEAYABgAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRof"
    "Hh0aHBwcJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPDs0NDT/wAALCAABAAEBAREA/8QAFAAB"
    "AQAAAAAAAAAAAAAAAAAAAAv/xAAUEAEAAAAAAAAAAAAAAAAAAAAA/8QAFBEBAAAAAAAAAAAA"
    "AAAAAAAAAP/aAAwDAQACEQMRAD8AmAA//9k="
)

# Built-in ASR/VAD sample: "不好意思，我现在有点事情要忙" — 4.1 s of clear
# Chinese speech plus a trailing pause. Regenerate with
# ``scripts/generate_asr_test_sample.py``.
BUILTIN_AUDIO_PATH = Path("config") / "assets" / "asr_test.wav"

FRAME_BYTES = 960  # 16kHz, 16-bit mono, 30ms per frame
TARGET_RATE = 16000
TARGET_SAMPWIDTH = 2
TARGET_CHANNELS = 1
# A connectivity probe never needs more than a few seconds of audio, and the
# payload travels as base64 inside one WebSocket text frame (1 MB limit), so
# both sides cap at the same 10 seconds.
MAX_AUDIO_SECONDS = 10
MAX_AUDIO_BYTES = TARGET_RATE * TARGET_SAMPWIDTH * MAX_AUDIO_SECONDS
# Roughly 3 PCM samples at 16 bit: anything quieter is a muted recording.
SILENCE_PEAK_THRESHOLD = 60

_FORMAT_LABELS = (
    (b"ftyp", "M4A/MP4"),
    (b"OggS", "OGG"),
    (b"fLaC", "FLAC"),
    (b"\x1aE\xdf\xa3", "WebM"),
)


class AudioFormatError(ValueError):
    """Raised when the supplied audio cannot be turned into PCM."""


@dataclass
class AudioInput:
    """Normalised audio plus the facts the UI needs to prove it arrived."""

    pcm: bytes
    source: str = "builtin"
    truncated: bool = False

    @property
    def duration_ms(self) -> int:
        return int(round(len(self.pcm) / (TARGET_RATE * TARGET_SAMPWIDTH) * 1000))

    @property
    def summary(self) -> str:
        """Short human wording, appended to test results."""
        label = "内置示例音频" if self.source == "builtin" else "上传音频"
        text = f"{label} {self.duration_ms / 1000:.1f} 秒 / {len(self.pcm) // 1024} KB"
        if self.truncated:
            text += f"（已取前 {MAX_AUDIO_SECONDS} 秒）"
        return text

    def frames(self) -> list[bytes]:
        return [self.pcm[i:i + FRAME_BYTES] for i in range(0, len(self.pcm), FRAME_BYTES)]


def _project_root() -> Path:
    return Path(__file__).resolve().parents[2]


def builtin_pcm() -> bytes:
    return load_builtin_audio().pcm


def load_builtin_audio() -> AudioInput:
    path = _project_root() / BUILTIN_AUDIO_PATH
    if not path.exists():
        raise AudioFormatError("内置测试音频缺失，请检查服务端 config/assets 目录")
    with wave.open(str(path), "rb") as wav:
        if (
            wav.getframerate() != TARGET_RATE
            or wav.getsampwidth() != TARGET_SAMPWIDTH
            or wav.getnchannels() != TARGET_CHANNELS
        ):
            raise AudioFormatError("内置测试音频格式异常，需为 16kHz/16bit/单声道 WAV")
        pcm = wav.readframes(wav.getnframes())
    if not pcm:
        raise AudioFormatError("内置测试音频内容为空，请检查服务端 config/assets 目录")
    return AudioInput(pcm=pcm[:MAX_AUDIO_BYTES], source="builtin", truncated=len(pcm) > MAX_AUDIO_BYTES)


def _detect_compressed_format(raw: bytes) -> str | None:
    """Name the container when the payload is a compressed audio file.

    Raw 16-bit PCM can start with 0xFF 0xEx by accident (a negative first
    sample), so the MPEG sync word check also rejects the reserved version
    bits to stay out of the way of legitimate PCM.
    """
    if raw[4:8] == b"ftyp":
        return "M4A/MP4"
    for magic, label in _FORMAT_LABELS:
        if magic != b"ftyp" and raw.startswith(magic):
            return label
    if raw.startswith(b"ID3"):
        return "MP3"
    if len(raw) > 1 and raw[0] == 0xFF and (raw[1] & 0xE0) == 0xE0 and (raw[1] & 0x18) != 0x08:
        return "MP3/AAC"
    return None


def _pcm16_from_bytes(raw: bytes, sampwidth: int) -> array.array:
    if sampwidth == 2:
        samples = array.array("h")
        samples.frombytes(raw[: len(raw) - (len(raw) % 2)])
        if sys.byteorder == "big":
            samples.byteswap()
        return samples
    if sampwidth == 1:
        # 8-bit WAV is unsigned.
        return array.array("h", [((value - 128) << 8) for value in raw])
    if sampwidth == 4:
        values = array.array("i")
        values.frombytes(raw[: len(raw) - (len(raw) % 4)])
        if sys.byteorder == "big":
            values.byteswap()
        return array.array("h", [max(-32768, min(32767, value >> 16)) for value in values])
    raise AudioFormatError(f"不支持的 WAV 位深（{sampwidth * 8}bit），请上传 16bit WAV")


def _downmix(samples: array.array, channels: int) -> array.array:
    if channels <= 1:
        return samples
    frames = len(samples) // channels
    mono = array.array("h", bytes(2 * frames))
    for index in range(frames):
        base = index * channels
        total = 0
        for offset in range(channels):
            total += samples[base + offset]
        mono[index] = int(total / channels)
    return mono


def _resample(samples: array.array, source_rate: int) -> array.array:
    """Convert to 16 kHz. Box average for integer ratios, linear otherwise."""
    if source_rate == TARGET_RATE:
        return samples
    if source_rate <= 0:
        raise AudioFormatError("WAV 采样率异常，无法读取")
    if source_rate % TARGET_RATE == 0:
        factor = source_rate // TARGET_RATE
        frames = len(samples) // factor
        out = array.array("h", bytes(2 * frames))
        for index in range(frames):
            base = index * factor
            out[index] = int(sum(samples[base:base + factor]) / factor)
        return out
    ratio = source_rate / TARGET_RATE
    frames = int(len(samples) / ratio)
    out = array.array("h", bytes(2 * frames))
    last = len(samples) - 1
    for index in range(frames):
        position = index * ratio
        left = int(position)
        frac = position - left
        right = min(left + 1, last)
        out[index] = int(samples[left] * (1 - frac) + samples[right] * frac)
    return out


def _wav_to_pcm(raw: bytes) -> array.array:
    try:
        with wave.open(io.BytesIO(raw), "rb") as wav:
            channels = wav.getnchannels()
            sampwidth = wav.getsampwidth()
            rate = wav.getframerate()
            frames = wav.readframes(wav.getnframes())
    except wave.Error as exc:
        raise AudioFormatError("WAV 文件已损坏或不受支持，请重新导出后上传") from exc
    samples = _pcm16_from_bytes(frames, sampwidth)
    return _resample(_downmix(samples, channels), rate)


def _peak(samples: array.array) -> int:
    if not samples:
        return 0
    return max(max(samples), -min(samples))


_FFMPEG_SUFFIX = {
    "M4A/MP4": ".m4a",
    "MP3": ".mp3",
    "MP3/AAC": ".aac",
    "OGG": ".ogg",
    "WebM": ".webm",
    "FLAC": ".flac",
}


def _decode_with_ffmpeg(raw: bytes, label: str) -> array.array:
    """Decode a compressed container with ffmpeg (present in the server image).

    The browser normally transcodes before uploading; this path exists for API
    callers and for browsers without the codec, and keeps the promise that a
    recorded .m4a is usable as a test sample.
    """
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        raise AudioFormatError(
            f"服务端未安装 ffmpeg，无法解码 {label}。请转为 WAV 后上传，或在浏览器中重试"
        )
    handle, path = tempfile.mkstemp(suffix=_FFMPEG_SUFFIX.get(label, ".bin"))
    try:
        with os.fdopen(handle, "wb") as temp_file:
            temp_file.write(raw)
        result = subprocess.run(
            [
                ffmpeg, "-hide_banner", "-loglevel", "error",
                "-i", path,
                "-t", str(MAX_AUDIO_SECONDS),
                "-f", "s16le", "-acodec", "pcm_s16le",
                "-ac", str(TARGET_CHANNELS), "-ar", str(TARGET_RATE),
                "-",
            ],
            capture_output=True,
            timeout=20,
        )
    except (OSError, subprocess.SubprocessError) as exc:
        raise AudioFormatError(f"{label} 音频转码失败，请转为 WAV 后上传") from exc
    finally:
        try:
            os.unlink(path)
        except OSError:
            pass

    data = result.stdout or b""
    if result.returncode != 0 or len(data) < 2:
        raise AudioFormatError(f"{label} 音频解码失败，请重新导出为 WAV 后上传")
    data = data[: len(data) - (len(data) % 2)]
    samples = array.array("h")
    samples.frombytes(data)
    if sys.byteorder == "big":
        samples.byteswap()
    return samples


def load_audio(audio_base64: str | None) -> AudioInput:
    """Normalise a request's audio into 16 kHz/16-bit/mono PCM.

    ``audio_base64`` may hold a WAV file (any rate/channels), or raw 16-bit
    mono PCM already sampled at 16 kHz — which is what the web client sends
    after converting the recording in the browser.
    """
    text = (audio_base64 or "").strip()
    if not text:
        return load_builtin_audio()

    try:
        raw = base64.b64decode(text, validate=False)
    except (binascii.Error, ValueError) as exc:
        raise AudioFormatError("音频 base64 格式不正确，请重新选择文件") from exc
    if not raw:
        raise AudioFormatError("收到的音频为空，请重新选择文件")

    compressed = _detect_compressed_format(raw)
    if compressed:
        # 服务端只吃 PCM，压缩容器先交给 ffmpeg 转码（部署镜像里已内置）。
        samples = _decode_with_ffmpeg(raw, compressed)
        truncated = False
    elif raw.startswith(b"RIFF"):
        if len(raw) < 2000:
            raise AudioFormatError("WAV 文件内容为空，请重新导出后上传")
        samples = _wav_to_pcm(raw)
        truncated = len(samples) * TARGET_SAMPWIDTH > MAX_AUDIO_BYTES
    else:
        if len(raw) % 2:
            raw = raw[:-1]
        samples = array.array("h")
        samples.frombytes(raw)
        if sys.byteorder == "big":
            samples.byteswap()
        truncated = len(samples) * TARGET_SAMPWIDTH > MAX_AUDIO_BYTES

    if not samples:
        raise AudioFormatError("音频没有可用的采样数据，请重新录制")
    if _peak(samples) < SILENCE_PEAK_THRESHOLD:
        raise AudioFormatError("音频几乎全是静音，请确认录音设备并重新录制")

    payload = samples[: MAX_AUDIO_BYTES // TARGET_SAMPWIDTH].tobytes()
    return AudioInput(pcm=payload, source="upload", truncated=truncated)


def decode_audio_base64(audio_base64: str | None) -> bytes:
    """Backwards-compatible helper: normalised PCM only."""
    return load_audio(audio_base64).pcm


def pcm_frames(payload: dict) -> list[bytes]:
    audio = load_audio(payload.get("audioBase64"))
    if not audio.pcm:
        raise AudioFormatError("测试音频为空")
    return audio.frames()


def builtin_image_base64(payload: dict) -> str:
    image = payload.get("imageBase64")
    return image if isinstance(image, str) and image.strip() else BUILTIN_JPEG_BASE64
