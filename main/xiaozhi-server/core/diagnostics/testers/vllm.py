"""Vision-language model connectivity probe."""

from __future__ import annotations

import asyncio

from core.diagnostics.base import TestResult, ensure_project_root, preview, resolve_provider_type
from core.diagnostics.sample_data import builtin_image_base64


async def run(payload: dict, request_id: str) -> TestResult:
    ensure_project_root()
    from core.utils import vllm as vllm_factory

    config = payload.get("config") or {}
    question = (payload.get("text") or "这张图片里有什么？请简短回答。").strip()
    image = builtin_image_base64(payload)
    provider = vllm_factory.create_instance(resolve_provider_type(payload), config)
    try:
        reply = await asyncio.to_thread(provider.response, question, image)
        if not reply or not str(reply).strip():
            return TestResult(False, "视觉模型未返回内容，请检查模型名称与配置")
        return TestResult(True, "模型回复：" + preview(reply))
    finally:
        close = getattr(provider, "close", None)
        if close is not None:
            try:
                close()
            except Exception:
                pass
