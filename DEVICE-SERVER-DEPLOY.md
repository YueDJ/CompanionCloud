# 设备接入部署说明

设备连接需要同时运行控制台和 `xiaozhi-server`。控制台负责设备绑定、智能体、
模型和 WebSocket 地址配置，`xiaozhi-server` 负责设备 WebSocket、ASR、LLM、
TTS 以及知识库调用。

## 1. 先启动控制台

```bash
docker compose -f docker-compose.companioncloud.yml up -d --build
```

等待 Java API 启动后，打开：

```text
http://服务器IP:18002/
```

注册第一个账号。该账号会成为超级管理员。

## 2. 创建小智服务端配置

```bash
mkdir -p main/xiaozhi-server/data
cp main/xiaozhi-server/config_from_api.yaml \
  main/xiaozhi-server/data/.config.yaml
```

登录智控台，在“参数管理”中找到 `server.secret`，复制它的值，然后编辑：

```text
main/xiaozhi-server/data/.config.yaml
```

至少修改以下两项：

```yaml
server:
  vision_explain: http://服务器IP:18003/mcp/vision/explain
manager-api:
  url: http://companioncloud-web:8002/xiaozhi
  secret: 这里替换为智控台中的server.secret
```

不要把占位符 `你的server.secret值` 原样保留，否则服务端会拒绝启动。

## 3. 配置智控台

在启动设备服务前，登录智控台完成以下配置：

1. 在“参数管理”中将 `server.websocket` 设置为设备可访问的地址，例如
   `ws://服务器IP:18000/xiaozhi/v1/`。生产环境建议配置 `wss://`。
2. 在“模型配置”中配置实际使用的 LLM、ASR、TTS 和可选的 RAGFlow。
3. 选择外部 API 模式的 ASR 和 TTS。当前仓库没有包含体积较大的本地 ASR
   模型 `models/SenseVoiceSmall/model.pt`，因此不要再选择 `FunASR` 本地模式。

## 4. 启动小智服务端

```bash
docker compose -f docker-compose.companioncloud.yml \
  --profile device-server up -d --build
docker logs -f companioncloud-server
```

设备使用的 OTA 地址通常为：

```text
http://服务器IP:18002/xiaozhi/ota/
```

WebSocket 地址为：

```text
ws://服务器IP:18000/xiaozhi/v1/
```

公网生产环境应通过支持 WebSocket 的 HTTPS 反向代理提供 `wss://` 地址，
并在云服务器安全组中按实际入口开放 `443`，而不是同时暴露所有内部端口。

## 5. 检查

```bash
docker compose -f docker-compose.companioncloud.yml ps
curl http://127.0.0.1:18002/xiaozhi/ota/
docker logs --tail 200 companioncloud-server
```

日志出现 WebSocket 监听地址，且智控台 OTA 接口返回正常，才表示服务初始化完成。
