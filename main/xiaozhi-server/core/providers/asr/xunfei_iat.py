"""讯飞「语音听写（流式版）」WebAPI 流式 ASR。

与 xunfei_stream.py（走「语音听写大模型（中英）V2.0」，端点
iat.cn-huabei-1.xf-yun.com/v1）是两套不同产品、不同协议：

    本文件    wss://iat-api.xfyun.cn/v2/iat   common / business / data
    V2.0      wss://iat.cn-huabei-1.xf-yun.com/v1  header / parameter / payload

两者授权互不相通。很多账号开通的是本文件这一版（每日有免费额度），
如果只填 xunfei_stream 会得到 11201 licc failed。
"""

import asyncio
import base64
import hashlib
import hmac
import json
from datetime import datetime
from time import mktime
from typing import TYPE_CHECKING, List
from urllib.parse import urlencode
from wsgiref.handlers import format_date_time

import websockets

from config.logger import setup_logging
from core.providers.asr.base import ASRProviderBase
from core.providers.asr.dto.dto import InterfaceType

if TYPE_CHECKING:
    from core.connection import ConnectionHandler

TAG = __name__
logger = setup_logging()

STATUS_FIRST_FRAME = 0
STATUS_CONTINUE_FRAME = 1
STATUS_LAST_FRAME = 2

# 鉴权/授权类错误码：重试没有意义，必须立即终止，否则会一直空转到上层超时。
FATAL_CODES = {
    10105,  # 无权限 / appid 不匹配
    10106,  # 参数错误
    10110,  # 授权过期
    10114,  # 会话超时（连接问题）
    10160,  # 会话超时（连接问题）
    10165,  # 无可用资源
    11200,  # 授权错误
    11201,  # licc failed —— 未开通该产品
}


class ASRProvider(ASRProviderBase):
    def __init__(self, config, delete_audio_file):
        super().__init__()
        self.interface_type = InterfaceType.STREAM
        self.config = config
        self.text = ""
        self.asr_ws = None
        self.forward_task = None
        self.is_processing = False
        self.server_ready = False
        self._segments = {}
        self._fatal = None
        self._final_received = False

        self.app_id = config.get("app_id")
        self.api_key = config.get("api_key")
        self.api_secret = config.get("api_secret")
        if not all([self.app_id, self.api_key, self.api_secret]):
            raise ValueError("必须提供app_id、api_key和api_secret")

        self.business = {
            "language": config.get("language", "zh_cn"),
            "domain": config.get("domain", "iat"),
            "accent": config.get("accent", "mandarin"),
            "vad_eos": int(config.get("vad_eos") or 10000),
        }
        # 只有明确配置 dwa=wpgs 才开启动态修正；不配则只返回整句最终结果。
        dwa = (config.get("dwa") or "").strip()
        if dwa:
            self.business["dwa"] = dwa

        self.output_dir = config.get("output_dir", "tmp/")
        self.delete_audio_file = delete_audio_file
        self._frame_seq = 0

    def create_url(self) -> str:
        host = "iat-api.xfyun.cn"
        path = "/v2/iat"
        date = format_date_time(mktime(datetime.now().timetuple()))
        origin = f"host: {host}\ndate: {date}\nGET {path} HTTP/1.1"
        sha = hmac.new(
            self.api_secret.encode("utf-8"), origin.encode("utf-8"), hashlib.sha256
        ).digest()
        signature = base64.b64encode(sha).decode()
        auth_origin = (
            f'api_key="{self.api_key}", algorithm="hmac-sha256", '
            f'headers="host date request-line", signature="{signature}"'
        )
        authorization = base64.b64encode(auth_origin.encode("utf-8")).decode()
        query = urlencode(
            {"authorization": authorization, "date": date, "host": host}
        )
        return f"wss://{host}{path}?{query}"

    async def open_audio_channels(self, conn: "ConnectionHandler"):
        await super().open_audio_channels(conn)

    async def receive_audio(self, conn: "ConnectionHandler", pcm_frame, audio_have_voice):
        await super().receive_audio(conn, pcm_frame, audio_have_voice)

        if self._fatal:
            return

        if audio_have_voice and self.asr_ws is None and not self.is_processing:
            try:
                await self._start_recognition(conn)
            except Exception as e:
                logger.bind(tag=TAG).error(f"建立ASR连接失败: {str(e)}")
                await self._cleanup()
                return

        if self.asr_ws and self.is_processing and self.server_ready:
            try:
                await self._send_audio_frame(pcm_frame, STATUS_CONTINUE_FRAME)
            except Exception as e:
                logger.bind(tag=TAG).warning(f"发送音频数据时发生错误: {e}")
                await self._cleanup()

    async def _start_recognition(self, conn: "ConnectionHandler"):
        try:
            self.is_processing = True
            self._frame_seq = 0
            self._segments = {}
            self.text = ""
            self._final_received = False
            ws_url = self.create_url()
            logger.bind(tag=TAG).info("正在连接讯飞语音听写(流式版)服务...")

            self.asr_ws = await websockets.connect(
                ws_url,
                max_size=1000000000,
                ping_interval=None,
                ping_timeout=None,
                close_timeout=10,
            )
            logger.bind(tag=TAG).info("ASR WebSocket连接已建立")
            self.server_ready = False
            self.forward_task = asyncio.create_task(self._forward_results(conn))

            if conn.asr_audio:
                first_pcm = conn.asr_audio[-1] if conn.asr_audio else b""
                await self._send_audio_frame(first_pcm, STATUS_FIRST_FRAME)
                self.server_ready = True
                logger.bind(tag=TAG).info("已发送首帧，开始识别")
                for cached_pcm in conn.asr_audio[-10:]:
                    try:
                        await self._send_audio_frame(cached_pcm, STATUS_CONTINUE_FRAME)
                    except Exception as e:
                        logger.bind(tag=TAG).info(f"发送缓存音频数据时发生错误: {e}")
                        break
        except Exception as e:
            logger.bind(tag=TAG).error(f"建立ASR连接失败: {str(e)}")
            if getattr(e, "__cause__", None):
                logger.bind(tag=TAG).error(f"错误原因: {e.__cause__}")
            if self.asr_ws:
                await self.asr_ws.close()
                self.asr_ws = None
            self.is_processing = False
            raise

    async def _send_audio_frame(self, audio_data: bytes, status: int):
        if not self.asr_ws:
            return
        self._frame_seq += 1
        frame = {
            "common": {"app_id": self.app_id},
            "business": self.business,
            "data": {
                "status": status,
                "format": "audio/L16;rate=16000",
                "encoding": "raw",
                "audio": base64.b64encode(audio_data).decode("utf-8"),
            },
        }
        await self.asr_ws.send(json.dumps(frame, ensure_ascii=False))

    def _apply_result(self, result: dict):
        """按 wpgs 语义合并分片结果；未开 wpgs 时直接追加整句。"""
        ws_list = result.get("ws") or []
        piece = ""
        for seg in ws_list:
            for cw in seg.get("cw", []):
                piece += cw.get("w", "")

        sn = result.get("sn")
        pgs = result.get("pgs")
        rg = result.get("rg")

        if pgs == "rpl" and isinstance(rg, list) and len(rg) == 2:
            for i in range(rg[0], rg[1] + 1):
                self._segments.pop(i, None)
        if sn is None:
            sn = (max(self._segments) + 1) if self._segments else 0
        self._segments[sn] = piece
        self.text = "".join(self._segments[k] for k in sorted(self._segments))

    async def _forward_results(self, conn: "ConnectionHandler"):
        try:
            while not conn.stop_event.is_set():
                try:
                    response = await asyncio.wait_for(self.asr_ws.recv(), timeout=60)
                    payload = json.loads(response)

                    code = payload.get("code", 0)
                    if code != 0:
                        message = payload.get("message", "")
                        logger.bind(tag=TAG).error(
                            f"识别错误，错误码: {code}, 消息: {message}"
                        )
                        if code in FATAL_CODES:
                            self._fatal = f"{code} {message}".strip()
                            break
                        continue

                    data = payload.get("data") or {}
                    result = data.get("result") or {}
                    if result:
                        self._apply_result(result)

                    if data.get("status") == 2 or result.get("ls") is True:
                        self._final_received = True
                        logger.bind(tag=TAG).debug("收到最终识别结果，触发处理")
                        await self.handle_voice_stop(conn, conn.asr_audio)
                        break
                except asyncio.TimeoutError:
                    logger.bind(tag=TAG).error("接收结果超时")
                    break
                except websockets.ConnectionClosed:
                    logger.bind(tag=TAG).info("ASR服务连接已关闭")
                    self.is_processing = False
                    break
                except Exception as e:
                    logger.bind(tag=TAG).error(f"处理ASR结果时发生错误: {str(e)}")
                    self.is_processing = False
                    break
        except Exception as e:
            logger.bind(tag=TAG).error(f"ASR结果转发任务发生错误: {str(e)}")
        finally:
            await self._cleanup()
            conn.reset_audio_states()

    async def handle_voice_stop(
        self, conn: "ConnectionHandler", asr_audio_task: List[bytes]
    ):
        try:
            if self.asr_ws and self.is_processing:
                try:
                    await self._send_audio_frame(b"", STATUS_LAST_FRAME)
                    await asyncio.sleep(0.25)
                except Exception as e:
                    logger.bind(tag=TAG).error(f"发送停止请求失败: {e}")
            await super().handle_voice_stop(conn, asr_audio_task)
        except Exception as e:
            logger.bind(tag=TAG).error(f"处理语音停止失败: {e}")

    def stop_ws_connection(self):
        if self.asr_ws:
            asyncio.create_task(self.asr_ws.close())
            self.asr_ws = None
        self.is_processing = False

    async def _cleanup(self):
        self.is_processing = False
        self.server_ready = False
        if self.asr_ws:
            try:
                await asyncio.wait_for(self.asr_ws.close(), timeout=2.0)
            except Exception as e:
                logger.bind(tag=TAG).error(f"关闭WebSocket连接失败: {e}")
            finally:
                self.asr_ws = None
        self.forward_task = None

    async def speech_to_text(self, opus_data, session_id, artifacts=None):
        # 末帧发出后最后一个分句可能还没回包，短暂等待以免丢掉结尾的半句。
        if not self._final_received and self.asr_ws and self.is_processing:
            deadline = asyncio.get_running_loop().time() + 1.5
            while (
                not self._final_received
                and asyncio.get_running_loop().time() < deadline
            ):
                await asyncio.sleep(0.05)
        if self._fatal and not self.text:
            raise RuntimeError(self._fatal)
        result = self.text
        self.text = ""
        return result, None

    async def close(self):
        if self.asr_ws:
            await self.asr_ws.close()
            self.asr_ws = None
        if self.forward_task:
            self.forward_task.cancel()
            try:
                await self.forward_task
            except asyncio.CancelledError:
                pass
            self.forward_task = None
        self.is_processing = False
