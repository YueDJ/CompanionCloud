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

1. 在“参数管理”中将 `server.websocket` 设置为一个**设备可访问**、且
   **从 `companioncloud-web` 容器内也能访问到**的地址。生产环境建议配置
   `wss://`。

   注意这个地址有两个使用方：设备 OTA（下发给硬件）和智控台的「测试」按钮
   （由 `manager-api` 在自己容器里主动去连）。因此**绝对不能填 `127.0.0.1`
   或 `localhost`** —— 那在容器里指向 manager-api 自己，模型「测试」会失败，
   并只报「无法连接服务端节点」，很难定位。

   按场景选择：

   | 场景 | 填什么 |
   | --- | --- |
   | 只做控制台测试，暂未接硬件 | `ws://companioncloud-server:8000/xiaozhi/v1/` |
   | 单容器 all-in-one 部署 | `ws://127.0.0.1:8000/xiaozhi/v1/` |
   | 已接硬件设备 | 设备能解析的域名，如 `ws://ai.example.com/xiaozhi/v1/` |

   容器名 + 端口指**容器内**监听端口：`xiaozhi-server` 监听 `8000`，
   `18000` 只是宿主机上的映射端口，容器之间不适用。

   改完如果「测试」仍失败，是参数缓存未刷新，执行：

   ```bash
   docker exec companioncloud-redis redis-cli HDEL sys:params server.websocket
   ```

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

设备侧应下发到硬件的 WebSocket 地址为：

```text
ws://服务器IP:18000/xiaozhi/v1/
```

这里的 `服务器IP:18000` 是**给设备用**的（宿主机映射端口）。它能否同时
用于智控台的「测试」，取决于这个地址从 `companioncloud-web` 容器内是否
可达——填 `127.0.0.1` 一定不行。参见第 3 节的场景对照表。

公网生产环境应通过支持 WebSocket 的 HTTPS 反向代理提供 `wss://` 地址，
并在云服务器安全组中按实际入口开放 `443`，而不是同时暴露所有内部端口。

## 5. 检查

```bash
docker compose -f docker-compose.companioncloud.yml ps
curl http://127.0.0.1:18002/xiaozhi/ota/
docker logs --tail 200 companioncloud-server
```

日志出现 WebSocket 监听地址，且智控台 OTA 接口返回正常，才表示服务初始化完成。
