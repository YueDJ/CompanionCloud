# 模型配置连通性测试能力 —— 调研结论与实施方案

> 版本：v1.4（已按后端评审意见与前端设计 v1.1 评审意见修订，待终审）
> 日期：2026-12-06
> 范围：CompanionCloud（基于 xinnan-tech/xiaozhi-esp32-server 的本地改造版）
> 依赖前端设计：`docs/model-test-ui-design.md`（v1.1）；本文与前端 v1.1 冲突时，以本文“评审意见落实对照表”显式覆盖项为准。

---

## 评审意见落实对照表（v1.4 新增，逐条）

| 编号 | 来源 | 阻塞/约束 | v1.4 处理 | 位置 |
|---|---|---|---|---|
| B1 | 后端评审 1 | Controller 未实现（方案规划 OK），但结果 DTO 字段、枚举缺失 | 定义统一结果 DTO 全字段；`stage` 限定 `instantiate/probe/cleanup/connect`；`status` 后端终态为 `success/failed/timeout/partial/unsupported/unreachable/forbidden`，`idle/testing` 仅前端本地态；`errorType` 按 11 项枚举 | §4.1.2、§4.1.3 |
| B2 | 后端评审 2 | 草稿字段与后端内部字段不一致，新增态掩码无法兜底 | 草稿请求统一 `{modelType, provideCode, configJson, targetWs, requestId, modelId?, isNew}`；后端映射 `provideCode→type`、`configJson→config`；`isNew=true` 且收到掩码 → `CONFIG_INVALID` | §4.1.1、§4.1.4 |
| B3 | 后端评审 3 | 敏感字段集合与掩码识别不一致，`AddModelDialog` 无逻辑 | 以列表为准统一 12 个 key（历史称 11，本文按列表执行）；掩码识别统一 `****`/`***`/`你的`/`••••`/`******`；Java/Python 两侧一致；明确前端两处弹窗改造配合 | §4.1.5、§4.3、§6.3 |
| B4 | 后端评审 4 | 权限/节点不支持/secret 错误信号不清，NPE 风险 | 权限按 body `code=403`（兼容 HTTP 403）；`read_config_from_api=false` 快速返回 `NODE_UNSUPPORTED`（可同时返回 `UNSUPPORTED`）；所有 WS 错误回包带 `content:{action,requestId}`；拆分 `NODE_AUTH_FAILED`/`MODEL_AUTH_FAILED`；修复 `ServerActionResponseDTO.isSuccess()` 空 content NPE；补 `MODEL_TEST_*` 并同步 7 个 properties | §4.1.1、§4.1.6、§4.2、§6.2 |
| B5 | 后端评审 5 | “测试后应用配置”安全边界不清 | 不新增接口，复用 `update_config`；仅 `source=saved && status=success && 同一 targetWs` 可用，必须二次确认；草稿/失败/换节点禁止 | §4.1.7 |
| B6 | 后端评审 6 | 日志、节点地址、错误文案泄露风险；i18n 不一致 | 再次确认 `textMessageProcessor.py:28`、`connection.py:218` 脱敏；Python `filter_sensitive_info()` 扩展；节点地址含 token 查询参数必须遮蔽后返回；前端不直显后端 `msg`，按 `errorType/errorCode` 映射 i18n；前端六语言 key 集合一致，后端 7 个 properties 同步 | §2.1、§4.1.6、§6、§7 |
| B7 | 后端评审 7 | 超时/并发口径冲突 | 全文统一后端 40s、前端 45s 兜底；删除旧超时口径；WS `bufferSize(512KB)`、`connectTimeout(3s)`、`maxSessionDuration(120s)`；并发上限 4，超出返回 `RATE_LIMITED`（拒绝不排队） | §4.1.1、§4.1.6、§6.6、§7 |
| F1 | 前端评审 B2 | 节点列表对象字段与 `List<String>` 矛盾 | 默认固定 `Result<List<String>>`（遮蔽后的地址字符串）；可选 `?detail=true` 返回对象含 `readConfigFromApi/online/name`，不作为前端依赖；缺失时前端不灰显、由后端结果态返回 `NODE_UNREACHABLE`/`NODE_AUTH_FAILED`/`NODE_UNSUPPORTED` | §4.1.1、§6.7 |
| F2 | 前端评审 F3/B6 | requestId 匹配与自动重试 | 后端支持 requestId 幂等/匹配（TTL 5min）；前端禁用自动重试，后端不依赖重试；旧/不匹配 requestId 回包丢弃 | §4.1.1、§4.1.4、§7 |
| F3 | 前端评审 B5/B6 | CONFIG_CHANGED 与错误码映射 | `CONFIG_CHANGED` 列入 `errorType` 枚举，阶段 3 可选，不阻塞首期；前端按 `errorType` 映射状态/文案 | §4.1.3、§7 |

> 说明：本文显式覆盖前端 v1.1 中两处旧描述：① `stage` 由“无枚举”改为后端固定四值；② `GET /nodes` 默认返回遮蔽后的地址字符串，前端按遮蔽形式回传。

---

## 1. 需求重述

1. 平台超级管理员已在「模型配置」中按类别配置各类模型（VAD、ASR、LLM、VLLM、Intent、TTS、Memory、RAG 等）。
2. 当前配置保存后**没有任何验证手段**：API Key 写错、模型名写错、服务不可达、本地模型文件缺失等问题，只能靠接一台真实设备跑一遍才能发现。
3. 目标：为**每一种模型类别**提供可执行的「一键测试」，在管理后台直接返回成功/失败、耗时与错误原因，且不泄露密钥。

---

## 2. 调研结论

### 2.1 本地代码现状

| 层次 | 关键文件 | 结论 |
|---|---|---|
| 管理 API | `PlatformModelController.java` | 超管模型配置增删改查、启停、默认、空间开放；**无测试接口**，全部带 `@RequiresPermissions("sys:role:superAdmin")`。v1.4 新增独立 `ModelTestController`，不改原 Controller 语义。 |
| 配置实体 | `ModelConfigEntity.java` / `ai_model_config` | 配置存于 `config_json` JSON；含 `modelType/modelCode/isEnabled/isDefault/spaceAvailable`。 |
| 敏感信息 | `SensitiveDataUtils.java`、`core/utils/util.py:filter_sensitive_info()` | Java/Python 均缺少 `secret_id/api_secret/authorization/private_key/app_secret` 中的部分 key；`textMessageProcessor.py:28` 整包日志、`connection.py:217-219` headers 日志会泄露密钥/token；v1.4 必须按 §4.1.5/§6.3 统一修复。 |
| 配置下发 | `ConfigServiceImpl.buildModuleConfig()` | 组装 `{VAD:{id:config}, ASR:{...}, ..., selected_module:{...}}`；运行时读取 `getModelByIdFromCache()`（Redis 缓存）。 |
| 服务端 | `core/utils/modules_initialize.py` | 已有 `initialize_modules()` 与 `vad/asr/llm/vllm/intent/tts/memory` 工厂，可按配置实例化**所有**类别——测试能力的核心复用点。 |
| 服务端动作通道 | `ServerSideManageController.java`、`serverMessageHandler.py`、`WebSocketClientManager.java` | **已存在**管理端→服务端 WebSocket 动作通道：按 `server.websocket` 列表选择目标节点，发送 `{type:"server", action, content:{secret}}`，服务端校验 secret 后执行 `update_config`/`restart` 并回传结果。本次测试复用该通道；现有默认文本缓冲不足，v1.4 强制 `bufferSize(512KB)`。 |
| 离线测试工具 | `performance_tester.py` + `performance_tester/*.py` | 已有 ASR/LLM/VLLM/TTS（含流式）脚本；但依赖手工改 `data/.config.yaml`，与平台配置脱节，不覆盖 VAD/Intent/Memory/RAG。 |
| 前端 | `ModelConfig.vue`、`ServerSideManager.vue`、`model-test-ui-design.md v1.1` | 前端 v1.1 已定义 Promise 封装、禁自动重试、45s 兜底、六语言 key 一致校验；本文按 v1.4 契约补齐后端侧。 |

模型规模（changelog 统计）：VAD 1、ASR 16、LLM 17、VLLM 2、Intent 4、TTS 27、Memory 4、RAG 1，约 70+ 条内置配置；因此测试能力必须**按类别通用化**，不能按单个模型硬编码。

### 2.2 上游（upstream/main @ 242a7019）调研

- 上游 `manager-api` 的模型模块**没有** PlatformModelController（我方改造新增），也**没有**任何模型测试接口。
- 上游连通性测试参考仅有：`KnowledgeBaseAdapter.testConnection()` / `RAGFlowAdapter.testConnection()`（GET `/api/v1/health`）与 `WebSocketValidator.testConnection()`。
- 上游测试工具仍是 `performance_tester.py`，未接入智控台。
- 结论：**上游无现成功能可移植**；我方改造与上游差异较大，新增代码尽量放在独立文件中，降低后续合并冲突。

### 2.3 关键约束

1. 不能只做 HTTP ping：讯飞、阿里/火山流式 ASR/TTS、腾讯等使用 WebSocket + 签名协议，Java 侧重写协议栈既不可行也会与运行时行为不一致。
2. 测试必须走真实运行时代码路径：复用 xiaozhi-server 的 `core.utils.*.create_instance` 工厂。
3. 密钥不可回显：响应/日志/数据库只能出现掩码或错误摘要；节点地址中的 token 查询参数也必须遮蔽。
4. 不能污染生产状态：连接、临时文件、记忆写入、缓存必须隔离或可回收；测试不自动 `update_config`。
5. 多节点部署：`targetWs` 必选；本地模型（VAD/FunASR/Ollama）只存在于持有模型文件的节点，测试必须能**指定目标节点**。
6. 单请求硬超时 40s；前端 45s 兜底；并发上限 4，超出拒绝。

---

## 3. 总体方案（复用 WS 动作通道）

```
[超管浏览器] --(1) 测试（必选目标服务端节点）--> [manager-api (Java)]
                                                    | (2) 直查 DAO 取原始配置；草稿密钥合并/新增态校验
                                                    | (3) 权限校验、requestId 幂等、并发准入
                                                    | (4) WS 动作通道：targetWs + secret + payload
                                                    v
                                        [xiaozhi-server 指定节点 (Python)]
                                                    | (5) serverMessageHandler 分发 model_test
                                                    | (6) 工厂实例化 provider → 最小探测调用
                                                    v
                                            [真实模型 / 云 API / 本地模型]
                                                    |
[超管浏览器] <--(7) 统一 TestResultDTO<-- [manager-api] <-- WS 回传（含 requestId）
```

**为什么复用 WS 动作通道**

- `server.websocket` 本身是多值列表，`ServerSideManageController` 已有 `targetWs` 选择与鉴权逻辑；复用即可**天然支持多节点**，避免"单 `model_test_url` 自动推导测错节点"。
- 不需要 xiaozhi-server 暴露入站 HTTP 地址，不受 NAT/反代/防火墙影响。
- 鉴权复用现有 `server.secret` + WS token 机制，服务端 `serverMessageHandler` 已做 secret 校验；v1.4 要求恒定时间比较且错误回包带 `content/requestId`。
- 服务端 handler 运行在事件循环中，可直接 `await` 异步 provider，避免 `asyncio.run` 冲突。
- **RAG 例外**：Java 侧已有 `RAGFlowAdapter.testConnection()`，直接在 manager-api 执行，但仍返回同一 `TestResultDTO`。

> 限制：`read_config_from_api == false` 的节点不支持 WS 动作。v1.4 要求 `serverMessageHandler` **快速明确返回** `errorType=NODE_UNSUPPORTED`（同时 `status=unsupported`、`mode=unsupported`），**禁止静默 return 后让前端等 40s**。

---

## 4. 详细设计

### 4.1 manager-api（新增文件为主）

| 新增/修改 | 内容 |
|---|---|
| 新增 `model/controller/ModelTestController.java` | `@RequestMapping("/platform/models/test")`，全部 `@RequiresPermissions("sys:role:superAdmin")`：`POST /{id}`（body `{targetWs, requestId}`，source=saved）、`POST /draft`（body 见 §4.1.1）、`GET /capabilities`、`GET /nodes`。详见 §4.1.1。 |
| 新增 `model/dto/ModelTest*DTO.java` | 请求 DTO 见 §4.1.1/§4.1.4；统一结果 DTO 见 §4.1.2；禁止对外输出 `success/detail`，内部 Python 字段必须映射为 `status/artifacts`。 |
| 新增 `model/service/ModelTestService.java` + Impl | ① `modelConfigDao.selectById()` 取**未掩码**原始配置（严禁走 `ModelConfigServiceImpl.selectById()`）；② 草稿合并与新增态拒绝掩码（§4.1.4/§4.1.5）；③ 测试前清 `RedisKeys.getModelConfigById()`/`getModelNameById()` 与 `getServerConfigKey()` 缓存；④ 组装 payload 并调用 WS 客户端；⑤ 40s 硬超时；⑥ `requestId` 幂等与并发准入；⑦ 写审计日志与测试记录；⑧ 返回前脱敏校验并映射 `status/errorType`。 |
| 新增 `sys/dto/ModelTestActionPayloadDTO.java` + `ModelTestWebSocketClient.java` | **不改动 `ServerActionEnum`**：用独立 `type="server", action="model_test"` 字符串 payload；Builder 显式 `bufferSize(512*1024)`、`connectTimeout(3s)`、`maxSessionDuration(120s)`；按 `requestId` 匹配完整响应，旧/不匹配回包丢弃；连接异常映射 `NODE_UNREACHABLE`，鉴权异常映射 `NODE_AUTH_FAILED`。 |
| 修复 `ServerActionResponseDTO.isSuccess()` | 现有实现直接 `getContent().get("action")`，secret 错误回包无 `content` 时会 NPE。v1.4 要求先判空 `content`，再取 `action`；该修复同时保障 `update_config` 应用配置按钮不误报。 |
| 扩展 `SensitiveDataUtils.java` | 按 §4.1.5 统一 12 个敏感 key 与 5 类掩码识别；递归合并与掩码逻辑一致；加单元测试防回归。 |
| 新增 changelog SQL | `ai_model_test_record` 表：`model_id/model_type/operator/target_ws(遮蔽后)/status/error_type/latency_ms/error_summary/test_time/request_id`，**不存密钥、不存完整配置**。 |
| 修改 `ErrorCode.java` + i18n | 按 §4.1.6 补 `MODEL_TEST_*` 错误码与 7 个 properties 文案；权限失败按 body `code=403`（兼容 HTTP 403）。 |

#### 4.1.1 HTTP API 契约

| 接口 | 请求 | 响应/语义 |
|---|---|---|
| `POST /platform/models/test/{id}` | `{targetWs, requestId}` | 测试已保存配置；`source=saved`；`modelId={id}`；`modelType/modelName/provider` 由 DAO/供应器补齐。 |
| `POST /platform/models/test/draft` | `{modelType, provideCode, configJson, targetWs, requestId, modelId?, isNew}` | 测试草稿；`source=draft`；后端映射 `provideCode→type`、`configJson→config`；`modelId` 仅编辑态传入。 |
| `GET /platform/models/test/capabilities` | 无 | `Result<Map<String, ModelTestCapabilityDTO>>`，key 为 `${modelType}:${provider}`；value 含 `supported/reason/mode`；SLM 等返回 `supported=false`。 |
| `GET /platform/models/test/nodes` | 无（可选 `?detail=true`） | **默认**：`Result<List<String>>`，字符串为遮蔽后的 WS 地址（如 `ws://host:port/path?token=***`）；后端按遮蔽形式与原 `server.websocket` 配置双向匹配。可选 detail：`Result<List<ModelTestNodeDTO>>`，字段 `{value,label,readConfigFromApi?,online?,name?}`（`value` 同样遮蔽 token），仅扩展不强制；前端 v1.1 使用默认接口并在字段缺失时降级为“允许选择、由后端返回 unreachable”，不灰显。 |

- 所有接口均需超管；非超管返回 body `code=403`（若网关/过滤器返回 HTTP 403 也算同一语义）。
- `targetWs` 必选，且必须是 `server.websocket` 白名单项（以遮蔽形式比对）。
- `requestId` 由前端生成；后端用于幂等、WS 回包匹配、审计关联。同一 `requestId` 在 5 分钟 TTL 内重复请求返回首次结果，不重复下发 WS；不匹配/过期回包丢弃。前端禁用自动重试，后端不依赖重试。

#### 4.1.2 统一结果 DTO（`TestResultDTO`）

响应体统一为 `{code:0, msg:"success", data:<TestResultDTO>}`；业务失败可放在 `data` 中返回终态，也可用 body `code` 表达权限/限流；前端优先读 `data.status/data.errorType`。

| 字段 | 类型 | 来源 | 说明 |
|---|---|---|---|
| `requestId` | string | 后端回显 | 与请求一致，用于匹配/丢弃回包 |
| `modelId` | string? | 后端 | 已保存配置 id；草稿新增可为空 |
| `modelType` | string | 后端 | `vad/asr/llm/vllm/intent/tts/memory/rag` |
| `modelName` | string | 后端 | 配置展示名 |
| `provider` | string | 后端 | provider 编码（`provideCode`/`configJson.type`） |
| `source` | string | 后端 | `saved` 或 `draft` |
| `status` | string | 后端 | `success/failed/timeout/partial/unsupported/unreachable/forbidden`；`idle/testing` 仅前端本地态 |
| `mode` | string | 后端 | `remote_api/local_selftest/partial/unsupported` |
| `stage` | string | 后端 | `instantiate/probe/cleanup/connect`，仅展示用 |
| `latencyMs` | number | 后端 | 端到端耗时；超时场景填 40000 |
| `errorType` | string? | 后端 | 取 §4.1.3 枚举；成功时为空 |
| `errorMessage` | string? | 后端 | 已脱敏；不含配置原文/密钥/内部栈 |
| `suggestion` | string? | 后端 | 可操作建议，已脱敏 |
| `artifacts` | object | 后端 | 仅短文本/元信息（识别文本前 200 字、音频字节数/时长等），禁止大 base64 |
| `testedAt` | number | 后端 | 毫秒时间戳 |

> 对外 DTO 不再包含 `success/detail`；Python 侧内部 `TestResult.success/detail` 仅作中间结构，Java 层必须转换后返回。

#### 4.1.3 枚举表

**`status`（后端终态）**

| 值 | 含义 | 典型触发 |
|---|---|---|
| `success` | 完整探测成功 | `mode=remote_api` 或 `local_selftest` |
| `failed` | 探测失败 | `MODEL_AUTH_FAILED/CONFIG_INVALID/PROVIDER_ERROR/RATE_LIMITED/CONFIG_CHANGED` |
| `timeout` | 超时 | `TIMEOUT` 或前端 45s 兜底 |
| `partial` | 部分验证 | 流式 TTS 首期、`mode=partial` |
| `unsupported` | 类别/供应器/节点不支持 | `UNSUPPORTED`、`NODE_UNSUPPORTED` |
| `unreachable` | 节点不可达或节点鉴权失败 | `NODE_UNREACHABLE`、`NODE_AUTH_FAILED` |
| `forbidden` | 权限不足 | body `code=403`、`PERMISSION_DENIED` |

> `idle`、`testing` 是前端本地态，后端不得返回。

**`mode`**：`remote_api`、`local_selftest`、`partial`、`unsupported`。

**`stage`**：`instantiate`、`probe`、`cleanup`、`connect`；后端只输出这四个值，未知值由前端原样展示但不参与状态分支。

**`errorType` 枚举（必须完整实现）**

| `errorType` | 映射 `status` | 含义 | 建议文案方向 |
|---|---|---|---|
| `NODE_UNREACHABLE` | `unreachable` | 节点连接失败/不在白名单/WS 握手失败 | 检查节点在线与 `targetWs` |
| `NODE_AUTH_FAILED` | `unreachable` | 节点 secret/WS token 校验失败 | 检查服务端 secret |
| `NODE_UNSUPPORTED` | `unsupported` | 节点 `read_config_from_api=false`，无法下发动作 | 开启从 API 读取配置或换节点 |
| `MODEL_AUTH_FAILED` | `failed` | 模型 API Key/签名无效 | 检查模型密钥 |
| `TIMEOUT` | `timeout` | 40s 硬超时 | 检查服务响应 |
| `CONFIG_INVALID` | `failed` | 参数缺失/新增态掩码/配置 JSON 非法 | 回到表单修正 |
| `UNSUPPORTED` | `unsupported` | 类别或 provider 不支持自动测试 | 仅关闭，不重试 |
| `PROVIDER_ERROR` | `failed` | provider 实例化/探测异常 | 查看脱敏后的 errorMessage |
| `PERMISSION_DENIED` | `forbidden` | 非超管或权限不足（body code 403） | 联系管理员 |
| `RATE_LIMITED` | `failed` | 并发 >4，拒绝不排队 | 稍后重试 |
| `CONFIG_CHANGED` | `failed` | 配置版本冲突（阶段 3 可选） | 刷新列表后重试 |

#### 4.1.4 请求 DTO 与密钥合并语义

- **已保存配置测试**：只接受 `{targetWs, requestId}`；后端从 DAO 取原始未掩码 `configJson`，不得使用 `selectById()` 的掩码结果。
- **草稿测试**：统一 `{modelType, provideCode, configJson, targetWs, requestId, modelId?, isNew}`；后端映射 `provideCode→type`、`configJson→config`，`options` 由服务端内置素材生成（前端不传）。
- **合并规则**（与保存语义一致，但统一掩码判定）：
  - 敏感字段命中掩码 → 用库中原值回填；库中原值不存在时，仅编辑态允许提示“未修改将使用已保存值”。
  - 敏感字段为新输入 → 采用新值。
  - `isNew=true` 且任一敏感字段命中掩码 → 立即返回 `errorType=CONFIG_INVALID`，不下发 WS。
  - 非敏感字段按原 JSON 覆盖/删除规则处理，保持递归一致。
- **版本冲突**：草稿可带 `configVersion`（阶段 3 可选）；与库中版本不一致返回 `CONFIG_CHANGED`。首期不实现、不阻塞。

#### 4.1.5 敏感字段与掩码判定

v1.4 以如下**列表**为准（共 12 个 key；历史口径称“11 个”，以列表为准）：

```
api_key, personal_access_token, access_token, token, secret,
access_key_secret, secret_key, secret_id, api_secret,
authorization, private_key, app_secret
```

- Java `SensitiveDataUtils` 与 Python `filter_sensitive_info()` 必须使用同一集合，大小写不敏感，递归处理 JSON/嵌套对象。
- 掩码识别统一为：`****`、`***`、`你的`、`••••`、`******`；Java 不得再只认 `****`，嵌套合并不得只认 `***`。
- 前端配合：`ModelEditDialog.vue` 与 `AddModelDialog.vue` 均需接入同一 `sensitiveKeys/isMaskedValue()`；`AddModelDialog` 当前无敏感字段逻辑，v1.4 明确要求补齐动态字段 focus/blur、掩码提示与 `isNew=true` 前端红色阻断，后端 `CONFIG_INVALID` 兜底。

#### 4.1.6 ErrorCode 与 i18n

| `errorType` | 建议 `ErrorCode` 常量 | 数值 |
|---|---|---|
| `NODE_UNREACHABLE` | `MODEL_TEST_NODE_UNREACHABLE` | 10226 |
| `NODE_AUTH_FAILED` | `MODEL_TEST_NODE_AUTH_FAILED` | 10227 |
| `NODE_UNSUPPORTED` | `MODEL_TEST_NODE_UNSUPPORTED` | 10228 |
| `MODEL_AUTH_FAILED` | `MODEL_TEST_MODEL_AUTH_FAILED` | 10229 |
| `TIMEOUT` | `MODEL_TEST_TIMEOUT` | 10230 |
| `CONFIG_INVALID` | `MODEL_TEST_CONFIG_INVALID` | 10231 |
| `UNSUPPORTED` | `MODEL_TEST_UNSUPPORTED` | 10232 |
| `PROVIDER_ERROR` | `MODEL_TEST_PROVIDER_ERROR` | 10233 |
| `PERMISSION_DENIED` | `FORBIDDEN` | 403 |
| `RATE_LIMITED` | `MODEL_TEST_RATE_LIMITED` | 10234 |
| `CONFIG_CHANGED` | `MODEL_TEST_CONFIG_CHANGED` | 10235 |

- 同步写入 7 个 properties：`messages.properties`、`messages_zh_CN.properties`、`messages_zh_TW.properties`、`messages_en_US.properties`、`messages_de_DE.properties`、`messages_vi_VN.properties`、`messages_pt_BR.properties`。
- 前端六语言 key 集合由 `scripts/check-i18n.js` 校验一致；**前端只按 `errorType/errorCode` 映射本地 i18n，不直显后端 `msg`**，避免语言/locale 错配与信息泄露。

#### 4.1.7 “测试后应用配置”安全约束

- **不新增接口**：复用 `POST /admin/server/emit-action`，`action=update_config`。
- 仅当结果项满足 `source=saved && status=success && 与测试时同一 targetWs` 时按钮可用；草稿、失败、超时、部分验证、换节点一律不可用。
- 必须二次确认；点击后服务端重新加载配置（全量），不自动触发。
- 若阶段 3 启用版本冲突检测，应用前再次校验 `configVersion`，不一致返回 `CONFIG_CHANGED`。
- 操作写审计日志（操作人、模型 id、targetWs、time、结果）；secret 错误回包必须能被 `ServerActionResponseDTO.isSuccess()` 安全解析。

**"测存一致"说明**：测试始终使用本次传入的 payload（草稿或最新落库配置），与服务端运行时缓存无关；结果弹窗标注被测配置来源（已保存 / 草稿）。

### 4.2 xiaozhi-server（新增文件为主）

| 新增/修改 | 内容 |
|---|---|
| 修改 `core/handle/textHandler/serverMessageHandler.py` | secret 校验改用 `hmac.compare_digest(post_secret, secret)`；增加 `elif msg_json["action"] == "model_test":` 分支；`read_config_from_api=false` 时**立即**回 `errorType=NODE_UNSUPPORTED`，不得静默 return；所有回包（含 secret 校验失败、未知 action、异常）都必须带 `content:{action:"model_test", requestId}`。 |
| **修改 `core/handle/textMessageProcessor.py`（安全阻塞项）** | `info(f"收到{message_type}消息：{message}")` 对 `model_test` 消息禁用原文，仅记录 `requestId/action`；防止 config 位于 content 之外仍被记录。 |
| **修改 `core/connection.py:217-219`（安全阻塞项）** | 对 `authorization`/`cookie` 等头脱敏（仅保留前缀）或对该类测试连接跳过 headers 原文日志。 |
| **扩展 `core/utils/util.py:filter_sensitive_info()`** | 使用 §4.1.5 的 12 个 key；递归处理 dict/list/JSON 字符串；复用它清理 dispatcher 错误文本。 |
| 新增 `core/diagnostics/__init__.py`、`base.py`、`dispatcher.py` | 内部 `TestResult` 可按 §4.1.2 字段直接构造；`dispatch(model_type, payload, requestId)` 路由；统一 `asyncio.wait_for`、异常包装、脱敏、资源清理；artifacts 默认只返回短文本摘要，**禁止回传大 base64**。 |
| 新增 `core/diagnostics/testers/{vad,asr,llm,vllm,intent,tts,memory}.py` | 见 §5。 |
| 新增 `core/diagnostics/async_helpers.py` | `run_async_in_thread(coro_factory)`：独立线程新建事件循环执行 `asyncio.run(coro_factory())`，通过 `asyncio.to_thread` 调用；不可把 `async def` coroutine 直接交给 `to_thread`。仅对含同步 `requests` 的 provider 使用。 |
| 修复工厂路径依赖 | `core/utils/{vad,asr,llm,vllm,intent,tts,memory}.py` 用相对路径；`app.py` 在构造 `WebSocketServer(config)` 前 `os.chdir(项目根目录)`，diagnostics 二次校验绝对路径。 |
| 新增测试素材 `config/assets/model_test/` | 16kHz 中文语音 WAV、小尺寸 JPG；复用 `config.yaml` 的 `module_test.test_sentences`。 |

**服务端 WS 回包格式（v1.4 规范）**

成功：

```json
{
  "type": "server",
  "status": "success",
  "message": "model test completed",
  "content": {
    "action": "model_test",
    "requestId": "<前端生成并透传>",
    "result": { "...": "<TestResultDTO，见 §4.1.2>" }
  }
}
```

失败（含 secret 校验失败、`read_config_from_api=false`、未知 action、dispatcher 异常）：

```json
{
  "type": "server",
  "status": "error",
  "message": "<通用脱敏文案>",
  "content": {
    "action": "model_test",
    "requestId": "<必须原样回显>",
    "errorType": "NODE_AUTH_FAILED | NODE_UNSUPPORTED | NODE_UNREACHABLE | ...",
    "result": {
      "requestId": "<同上>",
      "status": "unreachable | unsupported | failed | timeout",
      "mode": "unsupported",
      "stage": "connect",
      "errorType": "<同上>",
      "errorMessage": "<脱敏后>",
      "suggestion": "<脱敏后>"
    }
  }
}
```

- `message` 仅作通用摘要，Java 侧**不直接展示**；前端按 `errorType` 映射 i18n。
- `result` 中禁止出现原始 `configJson`、api_key、token、完整内部地址。
- 客户端按 `requestId` 匹配；缺 `requestId` 的回包视为协议错误并即时映射 `NODE_UNREACHABLE`，不等到 40s。

**执行语义**

- 使用独立 `session_id = f"model-test-{uuid4()}"`，不触碰真实会话。
- `asyncio.wait_for(..., timeout=options.timeoutMs/1000)`，总预算 40s；`finally` 关闭 provider、删除临时文件。
- 内部含同步阻塞调用的 provider 用 `run_async_in_thread()`，其余直接 `await`。
- 错误文本统一过滤敏感关键字，禁止把请求体原文回传前端。
- 区分「本地模型文件缺失」「服务不可达」「鉴权失败」「模型名/参数错误」，映射 §4.1.3 的 `errorType`。
- 并发上限 4（Java 侧 semaphore）；超出立即 `RATE_LIMITED`，**不排队**；回包文本上限 256KB。

### 4.3 manager-web

- `ModelConfig.vue`：列表操作列增加「测试」按钮；表尾「测试选中」（最多 5 条串行）；编辑/新增弹窗增加「测试当前配置」。
- 新增 `components/ModelTestDialog.vue`：目标节点来自 `GET /platform/models/test/nodes`，默认 `List<String>` 遮蔽地址；展示状态、耗时、阶段、错误原因、建议、配置来源；ASR 显示识别文本，LLM/VLLM 显示回复摘要；TTS 首期不回传试听音频。
- `apis/module/model.js`：新增 4 个 API；Promise 封装、测试请求 `.timeout(45000)`、禁自动重试、body `code===403` 判权限。
- `AddModelDialog.vue`：按 §4.1.5 补齐敏感字段与掩码逻辑；`isNew=true` 命中掩码时前端阻断。
- `i18n`：新增 key 写入全部 6 个语言文件，key 集合校验一致；不直显后端 `msg`。
- `ServerSideManager.vue` 无需改动。

---

## 5. 各类别测试方法（核心）

| 类别 | 探测方式 | 判定标准 | 备注 |
|---|---|---|---|
| **VAD** | `vad.create_instance(type, config)`；内置语音/静音 PCM 分片调用 `is_vad(mock_conn, frame)`；mock conn 提供 `client_listen_mode="auto"`、`client_audio_buffer`、`_vad_state`、`_vad_context`、`last_is_voice`、`client_voice_window` | 实例化成功且语音至少一次 True、静音 False | SileroVAD 依赖 onnx 文件；路径错报“本地模型文件缺失” → `PROVIDER_ERROR` |
| **ASR** | 解码测试 WAV 为 16kHz PCM 分片；按 `requires_file()/prefers_temp_file()` 构造 `AudioArtifacts`；直调 `speech_to_text(pcm_list, session_id, artifacts)` | 返回非空文本且无异常 | **不要**用 `speech_to_text_wrapper`；流式 ASR 按 `interface_type` 构造 mock conn；超时 20s（仍受总 40s 约束） |
| **LLM** | `llm.create_instance(...)` → `response_no_stream("你是测试助手", "请只回复：OK")` | 非空文本 | 覆盖 openai/ollama/dify/coze/gemini/fastgpt/xinference/AliBL 等；只展示前 200 字 |
| **VLLM** | `vllm.create_instance(...)` → `response("这张图片里有什么？", base64_image)` | 非空文本 | 用内置小图；校验 `model_name` 与 `base_url` |
| **Intent** | `function_call`/`nointent`：`mode=local_selftest`；`intent_llm`：实例化并 `set_llm(真实 LLM 实例)`，构造含 `func_handler` 的 mock conn | 返回合法意图 JSON 且依赖 LLM 探测成功 | 不能凭“无 func_handler 直接返回”判成功；结果注明被测 LLM id |
| **TTS** | 非流式直接 `await provider.text_to_speak(text, None)`；同步 `requests` 型用 `run_async_in_thread` | 返回非空音频字节/文件且无异常 | 流式 TTS 首期 `mode=partial`、`status=partial`；阶段 2 补完整 MockConn |
| **Memory** | `nomem/mem_report_only`：`local_selftest`；其余 `init_memory` 后（mem0ai/powermem）`await query_memory("连通性测试")` | API 无异常且 provider 内部可用标志为真 | 不能仅看空字符串判成功；**禁止** `save_memory` |
| **RAG** | manager-api 内复用 `RAGFlowAdapter.testConnection()` | HTTP 200 | 无需经 WS，但返回同一 DTO；失败按 `PROVIDER_ERROR` |
| **SLM** | 无 `core/providers/slm` | `status=unsupported`、`errorType=UNSUPPORTED` | 不伪造成功 |

> `local_selftest` 用「通过（本地自检）」展示，`partial` 用「部分验证」展示，二者不得显示为成功绿勾。

---

## 6. 安全与边界

1. **权限与审计**：接口仅超管；审计记录操作人、模型 ID、遮蔽后的 targetWs、时间、结果摘要、`requestId`；非超管 body `code=403`（兼容 HTTP 403）。
2. **WS 鉴权**：复用 secret + 设备 token；`serverMessageHandler.py` 改用 `hmac.compare_digest()`；节点鉴权失败 → `NODE_AUTH_FAILED`，模型密钥失败 → `MODEL_AUTH_FAILED`；两类不得混用。
3. **日志脱敏（阻塞项）**：`textMessageProcessor.py:28` 对 `model_test` 仅记录 `requestId/action`；`connection.py:217-219` 脱敏 `authorization/cookie` headers；Python `filter_sensitive_info()` 扩展为 §4.1.5 的 12 个 key；`AddModelDialog` 与 `ModelEditDialog` 两侧前端逻辑一致。
4. **错误回显**：SDK 异常统一过滤；`errorMessage/suggestion` 不含请求体原文、密钥、token、完整内部栈；前端不直显后端 `msg`，按 `errorType/errorCode` 映射 i18n。
5. **URL 校验**：模型 base_url 只允许 `http/https`；本地/内网地址（Ollama、FunASR）合法但仅限超管触发且审计留痕；WS 目标必须在 `server.websocket` 白名单内。
6. **超时与并发**：单请求硬超时 **40s**，前端 **45s** 兜底；并发上限 4，超出返回 `RATE_LIMITED`（拒绝不排队）；WS `bufferSize(512KB)`、`connectTimeout(3s)`、`maxSessionDuration(120s)`；临时目录隔离，连接/线程 `finally` 关闭。
7. **节点信息**：`GET /nodes` 默认只返回遮蔽后的地址字符串；含 token 的查询参数必须遮蔽；可选 detail 字段 `readConfigFromApi/online/name` 不作为前端依赖；节点字段缺失时不灰显，由后端结果态返回 `NODE_UNREACHABLE`/`NODE_AUTH_FAILED`/`NODE_UNSUPPORTED`。
8. **WS 伪设备连接**：manager-api 生成 token（`deviceService.generateWebSocketToken`），会话 120s 内关闭；不占用设备配额。
9. **回包大小**：Java Builder `bufferSize(512*1024)`，Python artifacts 上限 256KB，禁止大 base64 音频回传。
10. **i18n**：后端 7 个 properties 同步 `MODEL_TEST_*`；前端 6 个语言 key 集合一致（缺失即校验失败）；错误文案以 `errorType` 为准，兼容 locale 不一致场景。

---

## 7. 分阶段实施与验收

**阶段 1 —— 打通链路（VAD / LLM / VLLM / 非流式 TTS / RAG）**

- 交付：Controller/Service/WS 客户端+独立 payload DTO、统一 `TestResultDTO` 与 11 项 `errorType`、`ServerActionResponseDTO` NPE 修复、Python handler+dispatcher+5 个 tester、日志脱敏与 secret 恒定比较、工厂路径修复、前端按钮与结果弹窗、敏感字段扩展与 `AddModelDialog` 改造、ErrorCode 与 7 语言 properties。
- 验收：
  - 5 类模型返回 §4.1.2 全字段；`stage` 仅四值；`status/errorType` 映射正确。
  - 故意填错 Key → `MODEL_AUTH_FAILED`，不回显 Key；新增弹窗掩码密钥被前端阻断且后端 `CONFIG_INVALID` 兜底。
  - `read_config_from_api=false` 节点在 3s 内返回 `NODE_UNSUPPORTED`，不等待 40s；secret 错误回包带 `content/requestId`，不触发 NPE。
  - 权限失败按 body `code=403` 映射 `forbidden`；HTTP 403 同样可识别。
  - 单请求 40s 硬超时，前端 45s 兜底；并发第 5 条返回 `RATE_LIMITED`，不排队、不自动重试。
  - 同一 `requestId` 重复请求幂等；旧 requestId 回包被丢弃。
  - 服务端日志与 WS headers 日志无密钥/token 明文；节点返回地址无 token 查询参数明文。
  - 从非项目根目录启动仍可测试；流式 TTS 明确 `status=partial`；至少覆盖 1 个 `requests` 型 TTS provider 验证异步 helper。

**阶段 2 —— 覆盖复杂类别（ASR / Intent / Memory / 流式 TTS）**

- 交付：3 个 tester + mock conn + 依赖型测试（Intent→LLM、Memory→LLM/mem0/powermem）+ 流式 TTS 完整 MockConn。
- 验收：至少 1 个流式 ASR、1 个 `intent_llm`、1 个 `mem0ai`、1 个流式 TTS 给出正确结果；`nointent/nomem` 标注“本地自检”；无记忆写入与临时文件残留。

**阶段 3 —— 完善运营能力（历史记录 / 批量测试 / 国际化 / 应用配置）**

- 交付：`ai_model_test_record` 与查询接口、批量 5 条串行、六语言 i18n、结果中“应用配置”按钮、`CONFIG_CHANGED` 可选版本校验。
- 验收：批量 5 条稳定；测试记录无敏感字段；“应用配置”仅在 `source=saved && status=success && 同一 targetWs` 可用且二次确认后生效；`CONFIG_CHANGED` 不阻塞首期验收。

---

## 8. 风险与规避

| 风险 | 规避 |
|---|---|
| provider 实现差异大 | 复用现有工厂与 `performance_tester` 调用/mock 方式；每类 tester 独立文件 |
| 上游持续更新导致合并冲突 | 新增独立文件为主；仅少量修改现有 handler/processor/connection/util/app/i18n/changelog |
| 测试触发真实副作用 | 只读探测 + 临时目录 + `finally` 清理 + 禁止 `save_memory` |
| 掩码密钥合并错误 | 12 个敏感 key + 5 类掩码识别统一；新增态 `CONFIG_INVALID`；结果标注 `source`；`AddModelDialog` 同步改造 |
| WS 动作通道依赖 `read_config_from_api=true` | 后端快速返回 `NODE_UNSUPPORTED`，前端结果态提示；不再静默超时 |
| 测试占满本地模型资源 | Java semaphore=4；超出 `RATE_LIMITED` 拒绝；40s 超时强制释放；不改生产配置 |
| 缓存不一致 | 测试前清 manager-api 模型/服务端配置缓存；payload 显式携带被测配置 |
| WS 回包超限 | Builder `bufferSize(512KB)` + Python artifacts 256KB 上限 + 禁止大 base64 |
| i18n/Locale 错配 | 前端按 `errorType` 映射本地 key，不直显后端 `msg`；后端 7 语言 properties 与前端 6 语言 key 集合分别校验 |

---

## 9. 架构师审核意见与修订记录

**首轮结论：PASS_WITH_CHANGES**（6 个阻塞问题）

| # | 阻塞问题 | v1.1/v1.2 处理 |
|---|---|---|
| 1 | 单 `model_test_url` 自动推导会测错节点 | §3/§4.1 改为复用 WS 动作通道 + `targetWs` 显式选择；取消新增 `server.model_test_url` |
| 2 | 工厂相对路径，启动目录非项目根即失败 | §4.2 `app.py` 在构造 `WebSocketServer` 前 `chdir` + diagnostics 绝对路径校验 |
| 3 | `SensitiveDataUtils` 漏 `secret_id/api_secret/authorization` | §4.1/§6 统一扩展 Java/Python 敏感字段集合；草稿新增拒绝掩码；单测 |
| 4 | 协程内 `asyncio.run` 冲突、MockConn 不全 | §4.2/§5 改为直接 `await`，补齐 MockConn；流式 TTS 首期 `partial`、阶段 2 完整支持 |
| 5 | Intent/Memory 误判通过 | §5 Intent 强制 `set_llm`+func_handler；Memory 强制 `init_memory` 且检查内部标志，禁止写操作 |
| 6 | ASR artifacts 构造与缓存不一致 | §5 按 `requires_file/prefers_temp_file` 构造 artifacts；§4.1 清缓存并显式传 payload |

**第二轮结论：PASS_WITH_CHANGES**（4 个新阻塞 + 1 个非阻塞）

| # | 阻塞问题 | v1.2 处理 |
|---|---|---|
| B1 | `textMessageProcessor.py:28` 整包日志泄露密钥；Python 过滤集不全 | §2.1/§4.2/§6 修改日志为脱敏摘要，扩展 `filter_sensitive_info()` 字段集合 |
| B2 | TTS MockConn 缺 `loop/sentence_id/tts_audio_queue`；`aliyun.py:191` 阻塞调用 | §4.2/§5 流式 TTS 首期 `partial`、阶段 2 补完整 MockConn；阻塞调用用 `asyncio.to_thread` |
| B3 | WS 默认缓冲不足，大 artifacts 超限 | §4.1 Builder `bufferSize(512KB)`；§4.2 Python artifacts 256KB 上限；§5 禁止大 base64 回传 |
| B4 | 声称恒定时间比较但代码是 `!=` | §4.2/§6 明确改用 `hmac.compare_digest()` |
| 非阻塞 | 新增 `MODEL_TEST` 枚举会让普通 emit-action 触发空测试 | §4.1 改为独立字符串 payload DTO，不修改 `ServerActionEnum` |

**第三轮结论：PASS_WITH_CHANGES**（3 项）

| # | 阻塞问题 | v1.3 处理 |
|---|---|---|
| 1 | `core/connection.py:217-219` headers 日志打印 `authorization: Bearer <token>` | §4.2 新增对 `connection.py` 的修改：脱敏 authorization/cookie 或测试连接跳过 headers 原文；§2.1 记录该风险 |
| 2 | `text_to_speak` 是 `async def`，直接 `asyncio.to_thread(provider.text_to_speak,...)` 得到未执行 coroutine | §4.2 新增 `async_helpers.run_async_in_thread(coro_factory)`（线程内新事件循环 `asyncio.run(coro_factory())`）；§5/§7 明确仅对 `requests` 型 provider 使用并纳入验收 |
| 3 | 密钥校验失败回包无 `content/requestId`，客户端会等 40s 超时 | §4.2 要求所有错误回包均带 `content:{action, requestId}`；客户端同时识别无 requestId 的鉴权失败为即时错误 |

此外，B1 的日志策略由“脱敏后整包记录”收紧为**仅记录 requestId/action**，避免 config 位于 content 之外时仍被记录。

**第四轮结论：v1.4（后端评审 + 前端 v1.1 评审，待终审）**

| # | 阻塞/约束 | v1.4 处理 |
|---|---|---|
| 1 | 结果 DTO/枚举未统一 | §4.1.2/§4.1.3 定义 15 字段、`status/mode/stage/errorType` 全枚举 |
| 2 | 草稿字段与新增态掩码不一致 | §4.1.1/§4.1.4 统一请求字段；`isNew=true` 命中掩码 → `CONFIG_INVALID` |
| 3 | 敏感字段与掩码识别分裂、`AddModelDialog` 无逻辑 | §4.1.5 统一 12 key + 5 类掩码；§4.3 明确前端两处弹窗改造 |
| 4 | 权限/节点不支持/secret 错误信号不清 | §4.1.1/§4.1.6/§4.2：body 403 兼容 HTTP 403；`NODE_UNSUPPORTED` 快速返回；所有错误带 `content/requestId`；拆分 `NODE_AUTH_FAILED`/`MODEL_AUTH_FAILED`；修复 `ServerActionResponseDTO` NPE |
| 5 | 应用配置安全边界 | §4.1.7 限定 saved+success+同节点+二次确认，不新增接口 |
| 6 | 日志/节点/i18n 安全 | §6 复核日志脱敏、Python 过滤、节点 token 遮蔽、7 properties + 前端 6 语言校验 |
| 7 | 40s/并发口径 | §6.6 删除旧超时口径；统一 40s/45s、512KB/3s、并发 4 `RATE_LIMITED` 拒绝 |
| 8 | 前端 v1.1 新增约束 | §4.1.1 默认 `List<String>` + 可选 detail；§4.1.4 requestId 幂等与禁重试；`CONFIG_CHANGED` 阶段 3 可选 |

---

## 10. 交付物清单（预期）

- `manager-api`：`ModelTestController`、`ModelTestService(+Impl)`、`ModelTest*DTO`、`ModelTestActionPayloadDTO`、`ModelTestWebSocketClient`、`SensitiveDataUtils`、`ServerActionResponseDTO` NPE 修复、`ErrorCode`/7 个 properties、changelog SQL
- `xiaozhi-server`：`serverMessageHandler.py`、`textMessageProcessor.py`、`core/connection.py`、`core/utils/util.py`、`app.py`、`core/diagnostics/`（base + dispatcher + async_helpers + 7 testers）、测试素材
- `manager-web`：`ModelTestDialog.vue`、`ModelConfig.vue`/`AddModelDialog.vue`/`ModelEditDialog.vue` 修改、`model.js` API、六语言 i18n
- 测试：manager-api 单测（字段合并/12 key 脱敏/掩码识别/requestId 幂等/限流/WS 客户端）、xiaozhi-server 单测（各 tester 成功/失败/超时路径、错误回包必带 requestId、日志脱敏）
