"""LLM connectivity probe."""

from __future__ import annotations

import asyncio

from core.diagnostics.base import TestResult, ensure_project_root, preview, resolve_provider_type


async def run(payload: dict, request_id: str) -> TestResult:
    ensure_project_root()
    from core.utils import llm as llm_factory

    config = payload.get("config") or {}
    question = (payload.get("text") or "你好，请用一句话介绍你自己。").strip()
    provider = llm_factory.create_instance(resolve_provider_type(payload), config)
    try:
        reply = await asyncio.to_thread(
            provider.response_no_stream, "你是测试助手，请简短回答。", question
        )
        if not reply or not str(reply).strip():
            return TestResult(False, "模型未返回内容，请检查模型名称与配置")
        return TestResult(True, "模型回复：" + preview(reply))
    finally:
        _close(provider)


def _close(provider) -> None:
    close = getattr(provider, "close", None)
    if close is None:
        return
    try:
        result = close()
        if asyncio.iscoroutine(result):
            result.close()
    except Exception:
        pass
