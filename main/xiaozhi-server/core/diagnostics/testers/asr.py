"""ASR connectivity probe.

Calls ``speech_to_text`` directly (not ``speech_to_text_wrapper``) with fully
constructed artifacts, so the test exercises the same provider path as runtime.
"""

from __future__ import annotations

import asyncio
import logging
import tempfile
import uuid
from pathlib import Path
from typing import List, NamedTuple, Optional
from types import SimpleNamespace

from core.diagnostics.base import TestResult, ensure_project_root, preview, resolve_provider_type
from core.diagnostics.sample_data import pcm_frames


class AudioArtifacts(NamedTuple):
    """Same shape as ASRProviderBase.AudioArtifacts, without importing the runtime stack."""

    pcm_frames: List[bytes]
    pcm_bytes: bytes
    file_path: Optional[str]
    temp_path: Optional[str]


class _SilentLogger:
    def bind(self, **_kwargs):
        return self

    def debug(self, *_args, **_kwargs):
        pass

    def info(self, *_args, **_kwargs):
        pass

    def warning(self, *_args, **_kwargs):
        pass

    def error(self, *_args, **_kwargs):
        pass


def _mock_conn() -> SimpleNamespace:
    conn = SimpleNamespace(
        client_listen_mode="manual",
        client_have_voice=False,
        client_voice_stop=True,
        stop_event=asyncio.Event(),
        session_id="model-test-" + uuid.uuid4().hex,
        config={},
        logger=_SilentLogger(),
        voiceprint_provider=None,
    )
    conn.asr_audio = []

    def reset_audio_states():
        conn.asr_audio = []

    conn.reset_audio_states = reset_audio_states
    return conn


async def run(payload: dict, request_id: str) -> TestResult:
    ensure_project_root()
    from core.utils import asr as asr_factory

    frames = pcm_frames(payload)
    config = dict(payload.get("config") or {})
    with tempfile.TemporaryDirectory(prefix="model-test-asr-") as temp_dir:
        config["output_dir"] = str(Path(temp_dir))
        provider = asr_factory.create_instance(resolve_provider_type(payload), config, True)
        conn = _mock_conn()
        temp_path = None
        try:
            pcm_bytes = b"".join(frames)
            file_path = None
            if provider.requires_file():
                if provider.prefers_temp_file():
                    temp_path = provider.build_temp_file(pcm_bytes)
                else:
                    file_path = provider.save_audio_to_file(frames, conn.session_id)
            artifacts = AudioArtifacts(
                pcm_frames=frames,
                pcm_bytes=pcm_bytes,
                file_path=file_path,
                temp_path=temp_path,
            )

            interface_type = getattr(provider, "interface_type", None)
            if getattr(interface_type, "name", "") == "STREAM":
                for frame in frames:
                    await provider.receive_audio(conn, frame, True)
                await asyncio.sleep(0.3)
                conn.stop_event.set()

            text, _ = await provider.speech_to_text(frames, conn.session_id, artifacts)
            if not text or not str(text).strip():
                return TestResult(False, "未识别到语音内容，请检查识别服务配置")
            return TestResult(True, "识别结果：" + preview(text))
        finally:
            conn.stop_event.set()
            close = getattr(provider, "close", None)
            if close is not None:
                try:
                    await close()
                except Exception:
                    logging.getLogger(__name__).debug("asr provider close failed", exc_info=True)
