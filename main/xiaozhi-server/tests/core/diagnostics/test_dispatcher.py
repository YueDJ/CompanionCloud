import asyncio
import sys
import types

import pytest

from core.diagnostics import dispatcher
from core.diagnostics.base import TestResult, sanitize_text


class _FakeModule(types.ModuleType):
    def __init__(self, run):
        super().__init__("fake_tester_module")
        self.run = run


@pytest.mark.asyncio
async def test_dispatch_unsupported_model_type():
    result = await dispatcher.dispatch({"modelType": "slm"}, "req-1")
    assert result.success is False
    assert result.message == "该类型暂不支持自动测试"


@pytest.mark.asyncio
async def test_dispatch_maps_type_and_sets_latency(monkeypatch):
    async def run(payload, request_id):
        assert request_id == "req-2"
        return TestResult(True, "ok")

    monkeypatch.setitem(sys.modules, "fake_tester_module", _FakeModule(run))
    monkeypatch.setitem(dispatcher.TESTER_MODULES, "llm", "fake_tester_module")

    result = await dispatcher.dispatch({"modelType": "llm", "config": {}}, "req-2")
    data = result.to_dict()
    assert data["success"] is True
    assert data["message"] == "ok"
    assert isinstance(data["latencyMs"], int) and data["latencyMs"] >= 0


@pytest.mark.asyncio
async def test_dispatch_failure_hides_secrets(monkeypatch):
    async def run(payload, request_id):
        raise RuntimeError("api_key=sk-secret-123456")

    monkeypatch.setitem(sys.modules, "fake_tester_module", _FakeModule(run))
    monkeypatch.setitem(dispatcher.TESTER_MODULES, "llm", "fake_tester_module")

    result = await dispatcher.dispatch({"modelType": "llm"}, "req-3")
    assert result.success is False
    assert "sk-secret-123456" not in result.message


@pytest.mark.asyncio
async def test_dispatch_timeout(monkeypatch):
    async def run(payload, request_id):
        # conftest shortens asyncio.sleep, so use an Event that never completes
        await asyncio.Event().wait()
        return TestResult(True, "late")

    monkeypatch.setitem(sys.modules, "fake_tester_module", _FakeModule(run))
    monkeypatch.setitem(dispatcher.TESTER_MODULES, "llm", "fake_tester_module")
    monkeypatch.setattr(dispatcher, "DEFAULT_TIMEOUT_SECONDS", 0.01)

    result = await dispatcher.dispatch({"modelType": "llm"}, "req-4")
    assert result.success is False
    assert "超时" in result.message


def test_sanitize_text_masks_known_secret_patterns():
    text = "Bearer abcdef123456 api_key=sk-abcdefghijklmnop"
    cleaned = sanitize_text(text)
    assert "abcdef123456" not in cleaned
    assert "sk-abcdefghijklmnop" not in cleaned
