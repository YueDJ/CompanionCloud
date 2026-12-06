"""Route model_test actions to the matching provider probe."""

from __future__ import annotations

import asyncio
import importlib
import time

from core.diagnostics.base import (
    DEFAULT_TIMEOUT_SECONDS,
    MAX_CONCURRENT_TESTS,
    TestResult,
    sanitize_text,
)

TESTER_MODULES = {
    "llm": "core.diagnostics.testers.llm",
    "vllm": "core.diagnostics.testers.vllm",
    "asr": "core.diagnostics.testers.asr",
    "vad": "core.diagnostics.testers.vad",
    "tts": "core.diagnostics.testers.tts",
    "intent": "core.diagnostics.testers.intent",
    "memory": "core.diagnostics.testers.memory",
}

_SEMAPHORE = None
_SEMAPHORE_LOOP = None


def _get_semaphore() -> asyncio.Semaphore:
    """Keep the limit per event loop so tests can create fresh loops."""
    global _SEMAPHORE, _SEMAPHORE_LOOP
    loop = asyncio.get_running_loop()
    if _SEMAPHORE is None or _SEMAPHORE_LOOP is not loop:
        _SEMAPHORE = asyncio.Semaphore(MAX_CONCURRENT_TESTS)
        _SEMAPHORE_LOOP = loop
    return _SEMAPHORE


async def dispatch(payload: dict, request_id: str) -> TestResult:
    """Run one probe with a hard timeout and a bounded number of parallel jobs."""
    started = time.monotonic()
    model_type = str(payload.get("modelType") or "").strip().lower()
    module_name = TESTER_MODULES.get(model_type)
    if module_name is None:
        return TestResult(False, "该类型暂不支持自动测试")

    try:
        async with _get_semaphore():
            module = importlib.import_module(module_name)
            result = await asyncio.wait_for(
                module.run(payload, request_id), timeout=DEFAULT_TIMEOUT_SECONDS
            )
    except asyncio.TimeoutError:
        return TestResult(False, "模型测试超时，请检查服务是否可响应", DEFAULT_TIMEOUT_SECONDS * 1000)
    except Exception as exc:
        reason = sanitize_text(str(exc), "")
        message = "模型测试失败，请检查配置与服务状态"
        if reason and reason != "[已隐藏]":
            message += "（" + reason[:80] + "）"
        return TestResult(False, message)

    result.latency_ms = int((time.monotonic() - started) * 1000)
    return result
