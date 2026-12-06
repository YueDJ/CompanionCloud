"""Shared primitives for model connectivity diagnostics."""

from __future__ import annotations

import os
import re
from dataclasses import dataclass
from pathlib import Path

DEFAULT_TIMEOUT_SECONDS = 40
MAX_CONCURRENT_TESTS = 4

_SENSITIVE_KEYS = (
    "api_key", "personal_access_token", "access_token", "token", "secret",
    "access_key_secret", "secret_key", "secret_id", "api_secret",
    "authorization", "private_key", "app_secret",
)
_SECRET_PATTERNS = (
    re.compile(r"Bearer\s+[A-Za-z0-9._\-]+", re.I),
    re.compile(r"sk-[A-Za-z0-9._\-]{4,}", re.I),
    re.compile(r"(?:" + "|".join(_SENSITIVE_KEYS) + r")\s*[:=]\s*\S+", re.I),
    re.compile(r"(?:[A-Za-z0-9+/]{40,}={0,2})"),
)


@dataclass
class TestResult:
    success: bool
    message: str
    latency_ms: int = 0

    def to_dict(self) -> dict:
        return {
            "success": bool(self.success),
            "message": sanitize_text(self.message),
            "latencyMs": int(self.latency_ms),
        }


def ensure_project_root() -> Path:
    """Factories use relative paths; make sure they still work from another cwd."""
    root = Path(__file__).resolve().parents[2]
    if not (root / "core" / "providers").is_dir():
        return root
    if not (Path.cwd() / "core" / "providers").is_dir():
        os.chdir(root)
    return Path.cwd()


def resolve_provider_type(payload: dict, default: str | None = None) -> str:
    config = payload.get("config") or {}
    for key in ("type", "provideCode", "provider", "modelCode"):
        value = config.get(key) or payload.get(key)
        if isinstance(value, str) and value.strip():
            return value.strip()
    for key in ("type", "modelType"):
        value = payload.get(key) or default
        if isinstance(value, str) and value.strip():
            return value.strip()
    return ""


def sanitize_text(text, fallback: str = "模型测试失败，请检查配置与服务状态") -> str:
    if text is None:
        return fallback
    value = str(text).replace("\r", " ").replace("\n", " ").replace("\t", " ").strip()
    if not value:
        return fallback
    for pattern in _SECRET_PATTERNS:
        value = pattern.sub("[已隐藏]", value)
    if re.search(r"requestId|stacktrace|traceback|exception|at\s+\S+\([^)]*\)", value, re.I):
        return fallback
    if len(value) > 200:
        value = value[:200] + "…"
    return value


def preview(text, limit: int = 200) -> str:
    value = sanitize_text(text, "")
    return value[:limit] + ("…" if len(value) > limit else "")
