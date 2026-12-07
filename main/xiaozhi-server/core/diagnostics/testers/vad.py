"""Local VAD connectivity probe."""

from __future__ import annotations

from collections import deque
from types import SimpleNamespace

from core.diagnostics.base import TestResult, ensure_project_root, resolve_provider_type
from core.diagnostics.sample_data import FRAME_BYTES, AudioFormatError, load_audio


def _mock_conn() -> SimpleNamespace:
    return SimpleNamespace(
        client_listen_mode="auto",
        client_audio_buffer=bytearray(),
        last_is_voice=False,
        client_voice_window=deque(maxlen=32),
        client_have_voice=False,
        client_voice_stop=False,
        vad_last_voice_time=0,
    )


async def run(payload: dict, request_id: str) -> TestResult:
    ensure_project_root()
    from core.utils import vad as vad_factory

    try:
        audio = load_audio(payload.get("audioBase64"))
    except AudioFormatError as exc:
        return TestResult(False, str(exc))

    provider = vad_factory.create_instance(resolve_provider_type(payload), payload.get("config") or {})
    voice_conn = _mock_conn()
    silence_conn = _mock_conn()
    try:
        voice_detected = any(provider.is_vad(voice_conn, frame) for frame in audio.frames())
        silence_detected = any(
            provider.is_vad(silence_conn, b"\x00" * FRAME_BYTES) for _ in range(20)
        )
        if not voice_detected:
            return TestResult(
                False,
                "未检测到测试音频中的语音活动，请检查模型文件与阈值配置（" + audio.summary + "）",
            )
        if silence_detected:
            return TestResult(False, "静音段被误判为语音，请检查 VAD 阈值配置")
        return TestResult(True, "语音活动检测正常（" + audio.summary + "）")
    finally:
        release = getattr(provider, "release_conn_resources", None)
        for conn in (voice_conn, silence_conn):
            try:
                if release:
                    release(conn)
            except Exception:
                pass
