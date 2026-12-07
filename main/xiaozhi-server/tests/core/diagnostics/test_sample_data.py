"""Audio handling for the ASR/VAD probes.

These tests pin the behaviour that used to fail silently: the built-in sample
must contain real speech, an uploaded file must survive intact instead of
being cut to one second, and formats the server cannot decode must produce an
explicit message rather than an empty transcript.
"""

from __future__ import annotations

import array
import base64
import io
import math
import shutil
import subprocess
import sys
import wave
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[3]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from core.diagnostics import sample_data as sd  # noqa: E402
from core.diagnostics.sample_data import TARGET_RATE  # noqa: E402


def _tone(seconds: float, rate: int = 16000, channels: int = 1, freq: int = 440) -> array.array:
    samples = array.array("h")
    for index in range(int(rate * seconds)):
        value = int(7000 * math.sin(2 * math.pi * freq * index / rate))
        for _ in range(channels):
            samples.append(value)
    return samples


def _wav_bytes(samples: array.array, rate: int, channels: int = 1) -> bytes:
    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as wav:
        wav.setnchannels(channels)
        wav.setsampwidth(2)
        wav.setframerate(rate)
        wav.writeframes(samples.tobytes())
    return buffer.getvalue()


def test_builtin_sample_is_real_speech():
    audio = sd.load_builtin_audio()
    # Long enough for streaming providers to finish an utterance, loud enough
    # that the ASR probe is not fed a silent buffer.
    assert audio.duration_ms >= 2500
    assert max(abs(value) for value in array.array("h", audio.pcm)) > 3000
    assert audio.source == "builtin"
    assert "内置示例音频" in audio.summary


def test_builtin_sample_is_not_truncated_to_one_second():
    audio = sd.load_builtin_audio()
    assert len(audio.pcm) > 32000


def test_uploaded_wav_is_resampled_to_16k_mono():
    raw = _wav_bytes(_tone(1.0, rate=24000, channels=2), rate=24000, channels=2)
    audio = sd.load_audio(base64.b64encode(raw).decode())
    assert audio.source == "upload"
    assert abs(audio.duration_ms - 1000) <= 60
    assert len(audio.pcm) == audio.duration_ms * 32


def test_raw_pcm_from_browser_is_passed_through():
    pcm = _tone(3.0).tobytes()
    audio = sd.load_audio(base64.b64encode(pcm).decode())
    assert audio.pcm == pcm
    assert audio.duration_ms == 3000
    assert "上传音频 3.0 秒" in audio.summary


def test_compressed_upload_is_reported_instead_of_silently_failing():
    m4a = b"\x00\x00\x00\x20ftypM4A " + b"\x00" * 400
    with pytest.raises(sd.AudioFormatError) as excinfo:
        sd.load_audio(base64.b64encode(m4a).decode())
    assert "M4A" in str(excinfo.value)


@pytest.mark.skipif(shutil.which("ffmpeg") is None, reason="需要 ffmpeg")
def test_recorded_m4a_is_transcoded_server_side(tmp_path):
    """A phone/Windows recorder .m4a must behave exactly like the built-in wav."""
    builtin = sd.load_builtin_audio()
    source = tmp_path / "sample.wav"
    with wave.open(str(source), "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(TARGET_RATE)
        wav.writeframes(builtin.pcm)
    encoded = tmp_path / "record.m4a"
    subprocess.run(
        ["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(source),
         "-c:a", "aac", "-b:a", "64k", str(encoded)],
        check=True,
        timeout=60,
    )
    audio = sd.load_audio(base64.b64encode(encoded.read_bytes()).decode())
    assert abs(audio.duration_ms - builtin.duration_ms) <= 120
    assert audio.source == "upload"


def test_muted_recording_is_rejected():
    silent = array.array("h", [0] * 16000)
    with pytest.raises(sd.AudioFormatError) as excinfo:
        sd.load_audio(base64.b64encode(silent.tobytes()).decode())
    assert "静音" in str(excinfo.value)


def test_long_upload_is_capped_at_ten_seconds():
    audio = sd.load_audio(base64.b64encode(_tone(30.0).tobytes()).decode())
    assert audio.duration_ms == sd.MAX_AUDIO_SECONDS * 1000
    assert audio.truncated is True
    assert "已取前" in audio.summary


def test_frames_cover_the_whole_buffer():
    audio = sd.load_audio(base64.b64encode(_tone(2.0).tobytes()).decode())
    frames = audio.frames()
    assert b"".join(frames) == audio.pcm
    assert all(len(frame) <= sd.FRAME_BYTES for frame in frames)


def test_asr_probe_receives_full_uploaded_audio(monkeypatch):
    """The provider must see every byte, and the message must say what arrived."""
    import asyncio
    import types

    captured = {}

    class Provider:
        def requires_file(self):
            return False

        async def speech_to_text(self, frames, session_id, artifacts):
            captured["frames"] = frames
            captured["bytes"] = artifacts.pcm_bytes
            return "不好意思，我现在有点事情要忙", None

        async def close(self):
            pass

    module = types.ModuleType("core.utils.asr")
    module.create_instance = lambda *args, **kwargs: Provider()
    monkeypatch.setitem(sys.modules, "core.utils.asr", module)

    from core.diagnostics.testers import asr

    pcm = _tone(4.0).tobytes()
    result = asyncio.run(asr.run({"config": {"type": "fun_local"}, "audioBase64": base64.b64encode(pcm).decode()}, "req"))
    assert result.success is True
    assert captured["bytes"] == pcm
    assert "4.0 秒" in result.message
    assert "上传音频" in result.message


def test_asr_probe_surfaces_audio_errors(monkeypatch):
    import asyncio

    from core.diagnostics.testers import asr

    m4a = b"\x00\x00\x00\x20ftypM4A " + b"\x00" * 400
    result = asyncio.run(asr.run({"config": {"type": "fun_local"}, "audioBase64": base64.b64encode(m4a).decode()}, "req"))
    assert result.success is False
    assert "M4A" in result.message


def test_streaming_probe_paces_frames_and_waits_for_final_text(monkeypatch):
    """Streaming providers reject audio pushed faster than they can start.

    The probe must feed frames in order at roughly real time and wait for the
    final sentence instead of reading an empty buffer 0.3 s later.
    """
    import asyncio
    import types

    received = []

    class Provider:
        def __init__(self):
            self.text = ""
            self.interface_type = types.SimpleNamespace(name="STREAM")

        async def receive_audio(self, conn, frame, audio_have_voice):
            received.append(frame)
            if len(received) == 3:
                # Emit the transcript asynchronously, like a real provider.
                asyncio.get_running_loop().call_later(0.2, self._finish)

        def _finish(self):
            self.text = "测试语音输入"

        async def speech_to_text(self, frames, session_id, artifacts):
            # 真实链路里 handle_voice_stop 会把 text 取走并清空
            text, self.text = self.text, ""
            return text, None

        async def close(self):
            pass

    module = types.ModuleType("core.utils.asr")
    module.create_instance = lambda *args, **kwargs: Provider()
    monkeypatch.setitem(sys.modules, "core.utils.asr", module)

    from core.diagnostics.testers import asr

    # 0.3 s of audio keeps the test quick while still hitting several frames.
    pcm = _tone(0.3).tobytes()
    result = asyncio.run(asr.run({"config": {"type": "xunfei_stream"}, "audioBase64": base64.b64encode(pcm).decode()}, "req"))
    assert result.success is True
    assert "测试语音输入" in result.message
    assert b"".join(received) == pcm


def test_streaming_probe_keeps_text_consumed_by_chat_pipeline(monkeypatch):
    """The mock connection has no chat pipeline; the transcript must survive."""
    import asyncio
    import types

    class Provider:
        def __init__(self):
            self.text = ""
            self.interface_type = types.SimpleNamespace(name="STREAM")

        async def receive_audio(self, conn, frame, audio_have_voice):
            if not self.text:
                asyncio.get_running_loop().call_later(0.1, self._finish)

        def _finish(self):
            self.text = "我是内置语音"

        async def speech_to_text(self, frames, session_id, artifacts):
            # 模拟 handle_voice_stop 已经取走并清空
            self.text = ""
            return "", None

        async def close(self):
            pass

    module = types.ModuleType("core.utils.asr")
    module.create_instance = lambda *args, **kwargs: Provider()
    monkeypatch.setitem(sys.modules, "core.utils.asr", module)

    from core.diagnostics.testers import asr

    pcm = _tone(0.3).tobytes()
    result = asyncio.run(asr.run({"config": {"type": "xunfei_stream"}, "audioBase64": base64.b64encode(pcm).decode()}, "req"))
    assert result.success is True
    assert "我是内置语音" in result.message
