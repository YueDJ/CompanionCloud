"""ASR connectivity probe.

Calls ``speech_to_text`` directly (not ``speech_to_text_wrapper``) with fully
constructed artifacts, so the test exercises the same provider path as runtime.
"""

from __future__ import annotations

import asyncio
import logging
import tempfile
import time
import uuid
from pathlib import Path
from typing import List, NamedTuple, Optional
from types import SimpleNamespace

from core.diagnostics.base import TestResult, ensure_project_root, preview, resolve_provider_type
from core.diagnostics.sample_data import (
    FRAME_BYTES,
    TARGET_RATE,
    TARGET_SAMPWIDTH,
    AudioFormatError,
    load_audio,
)
from core.providers.errors import FatalProviderError

# Streaming providers accept audio only after their handshake completes and
# expect roughly real-time pacing; pushing a whole file at once used to leave
# them with an empty transcript. 960 bytes = 30 ms at 16 kHz mono.
FRAME_SECONDS = FRAME_BYTES / (TARGET_RATE * TARGET_SAMPWIDTH)
# How long a streaming provider gets to emit its final sentence after the last
# frame. Bounded so a dead endpoint still fails within the dispatcher timeout.
STREAM_RESULT_TIMEOUT = 6.0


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


def _streaming_text(provider) -> Optional[str]:
    text = getattr(provider, "text", None)
    return text if isinstance(text, str) else None


async def _feed_stream(provider, conn, frames: List[bytes]) -> str:
    """Push frames in real time and snapshot the transcript the provider builds.

    Streaming providers keep their result in ``self.text`` and hand it to the
    chat pipeline as soon as a sentence ends — on a mock connection that
    pipeline goes nowhere and clears the field. Snapshotting here is what lets
    the probe report a transcript instead of "未识别到语音内容".
    """
    for frame in frames:
        # provider 已判定为不可恢复（鉴权/授权/额度），继续喂音频没有意义，
        # 直接结束喂帧，让上层尽快拿到真实错误。
        if getattr(provider, "fatal_error", None):
            return ""
        await provider.receive_audio(conn, frame, True)
        await asyncio.sleep(FRAME_SECONDS)
    if _streaming_text(provider) is None:
        await asyncio.sleep(0.6)
        return ""

    captured = ""
    grace_until = None
    deadline = time.monotonic() + STREAM_RESULT_TIMEOUT
    while time.monotonic() < deadline:
        current = (_streaming_text(provider) or "").strip()
        if current:
            captured = current
            if grace_until is None:
                # 留一点时间让服务端把整句补全
                grace_until = time.monotonic() + 0.5
            elif time.monotonic() >= grace_until:
                break
        await asyncio.sleep(0.1)
    return captured


async def run(payload: dict, request_id: str) -> TestResult:
    ensure_project_root()

    # Audio problems must read as audio problems, not as "the model said nothing".
    try:
        audio = load_audio(payload.get("audioBase64"))
    except AudioFormatError as exc:
        return TestResult(False, str(exc))

    from core.utils import asr as asr_factory

    frames = audio.frames()
    config = dict(payload.get("config") or {})
    with tempfile.TemporaryDirectory(prefix="model-test-asr-") as temp_dir:
        config["output_dir"] = str(Path(temp_dir))
        provider = asr_factory.create_instance(resolve_provider_type(payload), config, True)
        conn = _mock_conn()
        temp_path = None
        try:
            pcm_bytes = audio.pcm
            file_path = None
            if getattr(provider, "requires_file", lambda: False)():
                if getattr(provider, "prefers_temp_file", lambda: False)():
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
            stream_text = ""
            if getattr(interface_type, "name", "") == "STREAM":
                stream_text = await _feed_stream(provider, conn, frames)
                conn.stop_event.set()

            try:
                text, _ = await provider.speech_to_text(
                    frames, conn.session_id, artifacts
                )
            except FatalProviderError as exc:
                # 鉴权/授权/额度类错误：直接把服务端原因抛给界面，
                # 不要降级成「未识别到语音内容」这种无从排查的文案。
                return TestResult(False, "识别服务拒绝请求：" + str(exc))

            if (not text or not str(text).strip()) and stream_text:
                text = stream_text

            fatal = getattr(provider, "fatal_error", None)
            if fatal and not (text and str(text).strip()):
                return TestResult(False, "识别服务拒绝请求：" + str(fatal))

            if not text or not str(text).strip():
                return TestResult(
                    False,
                    "未识别到语音内容，请检查识别服务配置（" + audio.summary + "）",
                )
            return TestResult(
                True,
                "识别结果：" + preview(text, 140) + "（" + audio.summary + "）",
            )
        finally:
            conn.stop_event.set()
            close = getattr(provider, "close", None)
            if close is not None:
                try:
                    await close()
                except Exception:
                    logging.getLogger(__name__).debug("asr provider close failed", exc_info=True)
