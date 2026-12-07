"""Generate ``config/assets/asr_test.wav``, the built-in ASR/VAD test sample.

Why this script exists
----------------------
The model-test dialog used to feed ``wakeup_words_short.wav`` ("我在这里哦")
to the ASR probe, truncated to one second — speech that never ends and is too
short for most providers, so the probe often came back with an empty result
and looked like the built-in sample was silent.

This script derives a dedicated, clearly audible Chinese sentence from an
existing project TTS asset (``max_output_size.wav``, 24 kHz mono). The first
sentence "不好意思，我现在有点事情要忙" plus its trailing pause is cut at a
silence boundary, then resampled to the 16 kHz / 16-bit / mono PCM the whole
server pipeline expects.

Run it from anywhere::

    python main/xiaozhi-server/scripts/generate_asr_test_sample.py

Re-running only rewrites the wav with the same settings, so the asset stays
reproducible. Only the Python standard library is used on purpose — the test
suite and CI must not need numpy/scipy just to rebuild a fixture.
"""

from __future__ import annotations

import array
import math
import sys
import wave
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parents[1]
SOURCE = PROJECT_ROOT / "config" / "assets" / "max_output_size.wav"
TARGET = PROJECT_ROOT / "config" / "assets" / "asr_test.wav"

# The first sentence ends around 3.96 s, followed by a 0.3 s pause. Keep the
# pause: it gives VAD an end-of-speech point and reads as a natural utterance.
CUT_SECONDS = 4.20
TARGET_RATE = 16000
TARGET_CHANNELS = 1
TARGET_SAMPWIDTH = 2


def _read_wav(path: Path) -> tuple[array.array, int, int]:
    with wave.open(str(path), "rb") as wav:
        channels = wav.getnchannels()
        sampwidth = wav.getsampwidth()
        rate = wav.getframerate()
        raw = wav.readframes(wav.getnframes())
    if sampwidth != 2:
        raise SystemExit(f"仅支持 16bit 源音频，当前 {sampwidth * 8}bit")
    samples = array.array("h")
    samples.frombytes(raw)
    if sys.byteorder == "big":
        samples.byteswap()
    return samples, rate, channels


def _downmix(samples: array.array, channels: int) -> array.array:
    if channels == 1:
        return samples
    frames = len(samples) // channels
    mono = array.array("h", [0]) * frames
    for index in range(frames):
        total = 0
        base = index * channels
        for offset in range(channels):
            total += samples[base + offset]
        mono[index] = int(total / channels)
    return mono


def _lowpass_taps(cutoff: float, length: int = 63) -> list[float]:
    """Blackman-windowed sinc, cutoff normalised to the source sample rate."""
    taps = []
    middle = (length - 1) / 2
    for index in range(length):
        offset = index - middle
        sinc = 2 * cutoff if offset == 0 else math.sin(2 * math.pi * cutoff * offset) / (
            math.pi * offset
        )
        window = 0.42 - 0.5 * math.cos(2 * math.pi * index / (length - 1)) + 0.08 * math.cos(
            4 * math.pi * index / (length - 1)
        )
        taps.append(sinc * window)
    total = sum(taps)
    return [tap / total for tap in taps]


def _resample(samples: array.array, source_rate: int, target_rate: int) -> array.array:
    """Band-limited linear-phase resampling (rational ratio), pure Python."""
    if source_rate == target_rate:
        return samples
    divisor = math.gcd(source_rate, target_rate)
    up = target_rate // divisor
    down = source_rate // divisor
    # Anti-alias at the lower of the two Nyquist frequencies.
    cutoff = min(1.0, target_rate / source_rate) / 2 * 0.94
    taps = _lowpass_taps(cutoff)
    half = len(taps) // 2

    # Zero-stuff by `up`, then filter once while decimating by `down`.
    output = array.array("h")
    limit = (len(samples) - 1) * up
    for position in range(0, limit, down):
        acc = 0.0
        start = position - half
        for tap_index, tap in enumerate(taps):
            index = start + tap_index
            if index < 0 or index > limit:
                continue
            if index % up:
                continue
            acc += tap * up * samples[index // up]
        value = int(round(acc))
        output.append(max(-32768, min(32767, value)))
    return output


def _trim_leading_silence(samples: array.array, rate: int, threshold: int = 120) -> array.array:
    window = max(1, int(rate * 0.01))
    for start in range(0, len(samples) - window, window):
        if max(abs(value) for value in samples[start:start + window]) > threshold:
            return samples[max(0, start - window):]
    return samples


def main() -> int:
    if not SOURCE.exists():
        raise SystemExit(f"缺少源音频：{SOURCE}")
    samples, rate, channels = _read_wav(SOURCE)
    mono = _downmix(samples, channels)
    mono = mono[: int(CUT_SECONDS * rate)]
    mono = _trim_leading_silence(mono, rate)
    resampled = _resample(mono, rate, TARGET_RATE)

    # 40 ms of silence in front keeps streaming providers from starting mid-frame.
    pad = array.array("h", [0]) * int(TARGET_RATE * 0.04)
    final = pad + resampled

    peak = max(abs(value) for value in final) if final else 0
    if peak < 1000:
        raise SystemExit(f"生成的音频音量过低（peak={peak}），源素材可能有问题")

    with wave.open(str(TARGET), "wb") as wav:
        wav.setnchannels(TARGET_CHANNELS)
        wav.setsampwidth(TARGET_SAMPWIDTH)
        wav.setframerate(TARGET_RATE)
        wav.writeframes(final.tobytes())

    duration = len(final) / TARGET_RATE
    print(
        f"wrote {TARGET.relative_to(PROJECT_ROOT)}  "
        f"{duration:.2f}s  {TARGET.stat().st_size} bytes  peak={peak}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
