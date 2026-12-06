"""Helpers for providers whose SDK uses blocking HTTP calls."""

from __future__ import annotations

import asyncio


async def run_async_in_thread(coro_factory):
    """Run ``await coro_factory()`` in a fresh event loop on a worker thread.

    Passing a coroutine object directly to ``asyncio.to_thread`` would return an
    unexecuted coroutine, so callers must provide a zero-argument factory.
    """
    def runner():
        return asyncio.run(coro_factory())

    return await asyncio.to_thread(runner)
