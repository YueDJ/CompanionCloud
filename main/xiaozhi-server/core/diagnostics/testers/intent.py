"""Intent recognition connectivity probe."""

from __future__ import annotations

import asyncio
import json
import uuid
from types import SimpleNamespace

from core.diagnostics.base import TestResult, ensure_project_root, resolve_provider_type
from core.diagnostics.testers.asr import _SilentLogger


def _mock_conn(text: str) -> SimpleNamespace:
    func_handler = SimpleNamespace(get_functions=lambda: [
        {"function": {
            "name": "continue_chat",
            "description": "继续普通对话",
            "parameters": {},
        }}
    ])
    return SimpleNamespace(
        func_handler=func_handler,
        config={"plugins": {}},
        device_id="model-test-" + uuid.uuid4().hex,
        logger=_SilentLogger(),
        session_id="model-test-" + uuid.uuid4().hex,
    )


async def run(payload: dict, request_id: str) -> TestResult:
    ensure_project_root()
    provider_type = resolve_provider_type(payload)
    text = (payload.get("text") or "你好，请继续对话。").strip()

    if provider_type in ("nointent", "function_call"):
        from core.utils import intent as intent_factory

        provider = intent_factory.create_instance(provider_type, payload.get("config") or {})
        result = await provider.detect_intent(_mock_conn(text), [], text)
    else:
        from core.utils import intent as intent_factory
        from core.utils import llm as llm_factory

        llm_config = payload.get("llmConfig") or {}
        if not llm_config:
            return TestResult(False, "缺少意图识别所依赖的大模型配置，请检查默认大模型设置")
        llm = llm_factory.create_instance(
            resolve_provider_type({"config": llm_config}, "llm"), llm_config
        )
        provider = intent_factory.create_instance(provider_type, payload.get("config") or {})
        try:
            provider.set_llm(llm)
            history = [SimpleNamespace(role="user", content="你好")]
            result = await provider.detect_intent(_mock_conn(text), history, text)
        finally:
            close = getattr(llm, "close", None)
            if close is not None:
                try:
                    close()
                except Exception:
                    pass

    try:
        parsed = json.loads(result)
        if not isinstance(parsed, (dict, list)):
            raise ValueError("invalid intent result")
    except Exception:
        return TestResult(False, "意图识别返回格式异常，请检查模型配置")
    return TestResult(True, "意图识别正常")
