import base64
import io
import sys
import types
import wave

import pytest

from core.diagnostics.testers import asr, intent, llm, memory, tts, vad, vllm


def _fake_module(name, **attributes):
    module = types.ModuleType(name)
    for key, value in attributes.items():
        setattr(module, key, value)
    return module


def test_llm_success_and_empty_reply(monkeypatch):
    class Provider:
        def __init__(self, reply):
            self.reply = reply

        def response_no_stream(self, system, user):
            return self.reply

    created = []

    def factory(provider_type, config):
        created.append((provider_type, config))
        return Provider("你好，我是测试助手")

    monkeypatch.setitem(
        sys.modules, "core.utils.llm", _fake_module("core.utils.llm", create_instance=factory)
    )
    import asyncio

    ok = asyncio.run(llm.run({"config": {"type": "openai"}, "text": "你好"}, "req-1"))
    assert ok.success is True
    assert "模型回复" in ok.message
    assert created[0][0] == "openai"

    monkeypatch.setitem(
        sys.modules,
        "core.utils.llm",
        _fake_module("core.utils.llm", create_instance=lambda *args: Provider("")),
    )
    failed = asyncio.run(llm.run({"config": {"type": "openai"}}, "req-2"))
    assert failed.success is False


def test_vllm_uses_builtin_image_when_missing(monkeypatch):
    seen = {}

    class Provider:
        def response(self, question, image):
            seen["image"] = image
            return "这是一张测试图片"

    monkeypatch.setitem(
        sys.modules,
        "core.utils.vllm",
        _fake_module("core.utils.vllm", create_instance=lambda *args: Provider()),
    )

    import asyncio

    result = asyncio.run(vllm.run({"config": {"type": "openai"}}, "req-3"))
    assert result.success is True
    assert seen["image"].startswith("/9j/")


def test_vad_success_and_failure(monkeypatch):
    import asyncio

    class Provider:
        def __init__(self, voice):
            self.voice = voice

        def is_vad(self, conn, frame):
            return self.voice if any(frame) else False

        def release_conn_resources(self, conn):
            pass

    monkeypatch.setitem(
        sys.modules,
        "core.utils.vad",
        _fake_module("core.utils.vad", create_instance=lambda *args: Provider(True)),
    )
    ok = asyncio.run(vad.run({"config": {"type": "silero"}}, "req-4"))
    assert ok.success is True

    monkeypatch.setitem(
        sys.modules,
        "core.utils.vad",
        _fake_module("core.utils.vad", create_instance=lambda *args: Provider(False)),
    )
    failed = asyncio.run(vad.run({"config": {"type": "silero"}}, "req-5"))
    assert failed.success is False


def _wav_base64() -> str:
    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(16000)
        # 可听的正弦波：静音会被 sample_data 当作"录音失败"直接拒绝
        import math

        frames = b"".join(
            int(6000 * math.sin(2 * math.pi * 440 * index / 16000)).to_bytes(
                2, "little", signed=True
            )
            for index in range(16000)
        )
        wav.writeframes(frames)
    return base64.b64encode(buffer.getvalue()).decode()


def test_asr_direct_speech_to_text(monkeypatch):
    import asyncio

    captured = {}

    class Provider:
        def requires_file(self):
            return False

        def prefers_temp_file(self):
            return False

        async def speech_to_text(self, frames, session_id, artifacts):
            captured["frames"] = frames
            captured["artifacts"] = artifacts
            return "你好", None

        async def close(self):
            pass

    monkeypatch.setitem(
        sys.modules,
        "core.utils.asr",
        _fake_module("core.utils.asr", create_instance=lambda *args: Provider()),
    )
    payload = {"config": {"type": "fun_local"}, "audioBase64": _wav_base64()}
    result = asyncio.run(asr.run(payload, "req-6"))
    assert result.success is True
    assert "你好" in result.message
    assert captured["artifacts"].pcm_bytes


def test_tts_streaming_is_partial(monkeypatch):
    import asyncio

    result = asyncio.run(tts.run({"config": {"type": "aliyun_stream"}}, "req-7"))
    assert result.success is False
    assert "流式" in result.message


def test_intent_local_selftest(monkeypatch):
    import asyncio

    class Provider:
        async def detect_intent(self, conn, history, text):
            assert conn.func_handler is not None
            return '{"function_call": {"name": "continue_chat"}}'

    monkeypatch.setitem(
        sys.modules,
        "core.utils.intent",
        _fake_module("core.utils.intent", create_instance=lambda *args: Provider()),
    )
    result = asyncio.run(intent.run({"config": {"type": "nointent"}, "text": "你好"}, "req-8"))
    assert result.success is True


def test_memory_read_only_probe(monkeypatch):
    import asyncio

    calls = []

    class Provider:
        def init_memory(self, role_id, llm, **kwargs):
            calls.append(("init", kwargs))

        async def query_memory(self, query):
            calls.append(("query", query))
            return ""

    monkeypatch.setitem(
        sys.modules,
        "core.utils.memory",
        _fake_module("core.utils.memory", create_instance=lambda *args: Provider()),
    )
    result = asyncio.run(memory.run({"config": {"type": "nomem"}, "text": "连通性测试"}, "req-9"))
    assert result.success is True
    assert calls[1][0] == "query"
