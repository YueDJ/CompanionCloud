"""TTS connectivity probe (non-streaming providers)."""

from __future__ import annotations

import asyncio
import tempfile

from core.diagnostics.base import TestResult, ensure_project_root, resolve_provider_type


async def run(payload: dict, request_id: str) -> TestResult:
    ensure_project_root()
    provider_type = resolve_provider_type(payload)
    if "stream" in provider_type.lower():
        return TestResult(False, "流式语音合成暂不支持自动测试，请手动验证")

    from core.utils import tts as tts_factory

    config = dict(payload.get("config") or {})
    text = (payload.get("text") or "你好，这是一次连通性测试。").strip()
    with tempfile.TemporaryDirectory(prefix="model-test-tts-") as temp_dir:
        config.setdefault("output_dir", temp_dir)
        provider = tts_factory.create_instance(provider_type, config, True)
        try:
            audio = await provider.text_to_speak(text, None)
            if not audio:
                return TestResult(False, "语音合成未返回音频，请检查音色与服务配置")
            return TestResult(True, "语音合成正常，已生成测试音频")
        finally:
            close = getattr(provider, "close", None)
            if close is not None:
                try:
                    result = close()
                    if asyncio.iscoroutine(result):
                        await result
                except Exception:
                    pass
