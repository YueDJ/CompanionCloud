"""Memory provider connectivity probe (read-only, never writes memories)."""

from __future__ import annotations

import uuid

from core.diagnostics.base import TestResult, ensure_project_root, resolve_provider_type


async def run(payload: dict, request_id: str) -> TestResult:
    ensure_project_root()
    from core.utils import memory as memory_factory

    provider_type = resolve_provider_type(payload)
    config = dict(payload.get("config") or {})
    provider = memory_factory.create_instance(provider_type, config, None)
    try:
        llm_config = payload.get("llmConfig") or {}
        llm = None
        if llm_config:
            from core.utils import llm as llm_factory

            llm = llm_factory.create_instance(
                resolve_provider_type({"config": llm_config}, "llm"), llm_config
            )
        provider.init_memory("model-test-" + uuid.uuid4().hex, llm, save_to_file=False)
        await provider.query_memory((payload.get("text") or "连通性测试").strip())
        if provider_type in ("nomem", "mem_report_only"):
            return TestResult(True, "记忆服务本地自检通过（不写入记忆）")
        if getattr(provider, "use_mem0", True) is False or getattr(provider, "use_powermem", True) is False:
            return TestResult(False, "记忆服务不可用，请检查服务地址与密钥")
        return TestResult(True, "记忆服务连接正常（未写入数据）")
    finally:
        close = getattr(provider, "close", None)
        if close is not None:
            try:
                result = close()
                if hasattr(result, "__await__"):
                    await result
            except Exception:
                pass
