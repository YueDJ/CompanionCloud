"""跨 provider 的错误分类。

背景：流式 provider 通常在 `while` 循环里读服务端回包，遇到非 0 错误码时
习惯 `continue` 继续读。问题是**鉴权/授权/额度类错误永远不可能靠重试恢复**，
于是循环空转、上层等到超时，真实原因（例如讯飞 11201 licc failed）被吞掉，
最终用户只看到「模型测试超时」。

本模块给出一套统一的判定，任何 provider 类型（asr / tts / llm / vllm…）
都可以复用，不需要各自再写一遍错误码列表：

    from core.providers.errors import classify, FATAL, FatalProviderError

    kind = classify(code, message)
    if kind == FATAL:
        raise FatalProviderError(f"{code} {message}".strip())
"""

FATAL = "fatal"
TRANSIENT = "transient"

# 与厂商无关、按 HTTP 语义就能判定的码
_FATAL_HTTP = {401, 403}
_TRANSIENT_HTTP = {408, 425, 429, 500, 502, 503, 504}

# 各家文案不一，但这类措辞几乎只出现在不可恢复的错误里。
# 注意不要放 "expired" / "timeout" 这类词，它们多数是可恢复的。
FATAL_KEYWORDS = (
    "licc failed",            # 讯飞：授权校验失败
    "unauthorized",
    "unauthenticated",
    "forbidden",
    "permission denied",
    "not authorized",
    "access denied",
    "authentication failed",
    "invalid api key",
    "invalid api_key",
    "invalid apikey",
    "api key not",
    "apikey is invalid",
    "insufficient balance",
    "insufficient quota",
    "quota exceeded",
    "no available resource",
    "service not activated",
    "not subscribed",
    "app not found",
    "未授权",
    "无权限",
    "鉴权失败",
    "认证失败",
    "余额不足",
    "额度不足",
    "欠费",
    "未开通",
    "已停用",
)


class ProviderError(Exception):
    """provider 调用失败的基类。"""

    def __init__(self, message: str, code=None):
        super().__init__(message)
        self.message = message
        self.code = code


class FatalProviderError(ProviderError):
    """不可恢复：鉴权、授权、额度、参数非法。重试注定失败。"""


class TransientProviderError(ProviderError):
    """可恢复：网络抖动、限流、服务端 5xx。"""


def _as_int(code):
    try:
        return int(code)
    except (TypeError, ValueError):
        return None


def classify(code=None, message: str = "", fatal_codes=(), retryable_codes=()) -> str:
    """判定错误属于 fatal 还是 transient。

    `fatal_codes` / `retryable_codes` 由具体 provider 声明，厂商私有错误码
    走这里；通用语义（401/403、关键词）由本函数兜底。

    默认返回 transient —— 宁可重试一次，也不要把可恢复的抖动误判成致命错误。
    """
    c = _as_int(code)
    fatal_set = {_as_int(x) for x in fatal_codes} - {None}
    retry_set = {_as_int(x) for x in retryable_codes} - {None}

    if c is not None:
        if c in retry_set:
            return TRANSIENT
        if c in fatal_set:
            return FATAL
        if c in _FATAL_HTTP:
            return FATAL
        if c in _TRANSIENT_HTTP:
            return TRANSIENT

    text = (message or "").lower()
    if text:
        for kw in FATAL_KEYWORDS:
            if kw in text:
                return FATAL
    return TRANSIENT


def is_fatal(code=None, message: str = "", **kwargs) -> bool:
    return classify(code, message, **kwargs) == FATAL


def ensure_ok(code, message, **kwargs):
    """非循环场景：失败即抛，让上层拿到真实原因。"""
    kind = classify(code, message, **kwargs)
    detail = f"{code} {message}".strip()
    if kind == FATAL:
        raise FatalProviderError(detail, code)
    raise TransientProviderError(detail, code)
