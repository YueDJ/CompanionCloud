import asyncio
import hmac
import json
from typing import Dict, Any

from core.handle.textMessageHandler import TextMessageHandler
from core.handle.textMessageType import TextMessageType
from core.providers.tools.device_mcp import handle_mcp_message

TAG = __name__

MODEL_TEST_ACTION = "model_test"


async def _send(websocket, payload: Dict[str, Any]) -> None:
    await websocket.send(json.dumps(payload, ensure_ascii=False))


def _model_test_reply(request_id: str, status: str, message: str, result=None) -> Dict[str, Any]:
    content = {"action": MODEL_TEST_ACTION, "requestId": request_id}
    if result is not None:
        content["result"] = result
    return {"type": "server", "status": status, "message": message, "content": content}


class ServerTextMessageHandler(TextMessageHandler):
    """服务端消息处理器"""

    @property
    def message_type(self) -> TextMessageType:
        return TextMessageType.SERVER

    async def handle(self, conn, msg_json: Dict[str, Any]) -> None:
        content = msg_json.get("content") or {}
        action = msg_json.get("action", "")
        request_id = str(content.get("requestId") or "")

        if action == MODEL_TEST_ACTION:
            await self._handle_model_test(conn, content, request_id)
            return

        # 如果配置是从API读取的，则需要验证secret（原有动作保持既有语义）
        if not conn.read_config_from_api:
            return
        post_secret = content.get("secret", "")
        secret = (conn.config.get("manager-api") or {}).get("secret", "")
        if not hmac.compare_digest(str(post_secret), str(secret)):
            await _send(conn.websocket, {
                "type": "server",
                "status": "error",
                "message": "服务器密钥验证失败",
                "content": {"action": action, "requestId": request_id},
            })
            return
        if action == "update_config":
            await self._handle_update_config(conn, request_id)
        elif action == "restart":
            await conn.handle_restart(msg_json)

    async def _handle_update_config(self, conn, request_id: str) -> None:
        try:
            if not conn.server:
                await _send(conn.websocket, {
                    "type": "server",
                    "status": "error",
                    "message": "无法获取服务器实例",
                    "content": {"action": "update_config", "requestId": request_id},
                })
                return
            if not await conn.server.update_config():
                await _send(conn.websocket, {
                    "type": "server",
                    "status": "error",
                    "message": "更新服务器配置失败",
                    "content": {"action": "update_config", "requestId": request_id},
                })
                return
            await _send(conn.websocket, {
                "type": "server",
                "status": "success",
                "message": "配置更新成功",
                "content": {"action": "update_config", "requestId": request_id},
            })
        except Exception:
            conn.logger.bind(tag=TAG).error("更新配置失败")
            await _send(conn.websocket, {
                "type": "server",
                "status": "error",
                "message": "更新配置失败",
                "content": {"action": "update_config", "requestId": request_id},
            })

    async def _handle_model_test(self, conn, content: Dict[str, Any], request_id: str) -> None:
        if not conn.read_config_from_api:
            result = {
                "success": False,
                "message": "该节点不支持模型测试，请开启从 API 读取配置",
                "latencyMs": 0,
            }
            await _send(conn.websocket, _model_test_reply(
                request_id, "error", "模型测试失败", result))
            return

        secret = (conn.config.get("manager-api") or {}).get("secret", "")
        if not hmac.compare_digest(str(content.get("secret") or ""), str(secret)):
            result = {
                "success": False,
                "message": "节点密钥验证失败",
                "latencyMs": 0,
            }
            await _send(conn.websocket, _model_test_reply(
                request_id, "error", "模型测试失败", result))
            return

        try:
            from core.diagnostics.dispatcher import dispatch

            result = (await dispatch(content, request_id)).to_dict()
            await _send(conn.websocket, _model_test_reply(
                request_id, "success" if result["success"] else "error",
                "model test completed", result))
        except Exception:
            conn.logger.bind(tag=TAG).error("模型测试执行失败")
            result = {
                "success": False,
                "message": "模型测试失败，请检查配置与服务状态",
                "latencyMs": 0,
            }
            await _send(conn.websocket, _model_test_reply(
                request_id, "error", "模型测试失败", result))
