"""core.providers.errors 的判定规则测试。"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import pytest

from core.providers.errors import (
    FATAL,
    TRANSIENT,
    FatalProviderError,
    TransientProviderError,
    classify,
    ensure_ok,
    is_fatal,
)


@pytest.mark.parametrize(
    "code,message",
    [
        (11201, "licc failed"),          # 讯飞：未开通该产品（关键词命中）
        (401, ""),                        # HTTP 未授权
        (403, ""),                        # HTTP 禁止
        (None, "Unauthorized"),
        (None, "invalid api key"),
        (None, "quota exceeded"),
        (None, "余额不足"),
        (None, "未开通该服务"),
    ],
)
def test_fatal_cases(code, message):
    assert classify(code, message) == FATAL
    assert is_fatal(code, message) is True


def test_vendor_codes_are_declared_not_hardcoded():
    """厂商私有码必须由 provider 声明，通用分类器不内置它们。"""
    xunfei_fatal = {10105, 10106, 10110, 10114, 10160, 10165, 11200, 11201}

    # 未声明时按语义判定：10105 空文案无法识别，默认 transient
    assert classify(10105, "") == TRANSIENT
    # 声明后按声明判定
    assert classify(10105, "", fatal_codes=xunfei_fatal) == FATAL
    assert classify(10110, "", fatal_codes=xunfei_fatal) == FATAL
    assert classify(10160, "", fatal_codes=xunfei_fatal) == FATAL


@pytest.mark.parametrize(
    "code,message",
    [
        (429, "rate limit"),              # 限流：可重试
        (503, "service unavailable"),
        (None, "connection reset by peer"),
        (None, "read timeout"),
        (10114, "timeout"),               # 未声明为 fatal 时按语义判
        (None, ""),
    ],
)
def test_transient_cases(code, message):
    assert classify(code, message) == TRANSIENT


def test_provider_declared_codes_win():
    # 厂商私有码优先于通用语义
    assert classify(20001, "", fatal_codes={20001}) == FATAL
    assert classify(20001, "", retryable_codes={20001}) == TRANSIENT
    # retryable 声明优先于 fatal 声明（显式可重试更可信）
    assert classify(30001, "", fatal_codes={30001}, retryable_codes={30001}) == TRANSIENT


def test_unknown_defaults_to_transient():
    # 不认识的情况宁可按可恢复处理，避免误杀正常会话
    assert classify(99999, "something odd") == TRANSIENT


def test_ensure_ok_raises_typed_errors():
    with pytest.raises(FatalProviderError):
        ensure_ok(11201, "licc failed")
    with pytest.raises(TransientProviderError):
        ensure_ok(503, "service unavailable")
