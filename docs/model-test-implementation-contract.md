# 模型连通性测试 · 前后端实施契约（简化版 v1.0）

> 日期：2026-12-06
> 依据：`docs/model-test-capability-plan.md`（后端 v1.4）、`docs/model-test-ui-prototype.html`（已确认原型）
> 本文件是前后端并行实施的**唯一契约来源**，双方不得自行改动字段。

---

## 0. 已确认的 UI 范围（最终）

- 只在现有 `ModelConfig.vue` 页面上加功能，**不做破坏性布局改动**：不新增菜单页、不改左侧导航、不改搜索框、不改表格既有列、不改批量栏。
- 表格**新增一列「连通状态」**（LED + 文案：未测/测试中/正常/异常），位置在「模型名称」之后。
- 操作列**新增一个「测试」文字按钮**（放在最前）。
- 点击测试弹出**一个简洁弹窗**：按模型类型显示对应的测试输入；点「开始测试」显示结果。弹窗内**不出现节点选择**、不出现任何说明性文字、不出现错误码/requestId/调试信息。
- 测试结果回写到列表 LED 状态。

---

## 1. 接口契约（manager-api）

### 1.1 测试接口

```
POST /platform/models/test/{id}
Content-Type: application/json
权限：sys:role:superAdmin
```

**请求体**（按模型类型使用相应字段，字段可缺省）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `text` | String | 文本输入（LLM/VLLM/Intent/TTS/Memory/RAG 使用） |
| `imageBase64` | String | 图片 base64（VLLM 使用，可为空表示用内置示例图） |
| `audioBase64` | String | 音频 base64（ASR/VAD 使用，可为空表示用内置示例音频） |

**响应体** `Result<ModelTestResultVO>`：

| 字段 | 类型 | 说明 |
|---|---|---|
| `success` | boolean | 是否连通成功 |
| `message` | String | **展示给用户的简短结果**（成功：模型回复/识别文本/合成信息；失败：一句人话原因）。禁止出现密钥、堆栈、requestId、错误码。 |
| `latencyMs` | long | 耗时毫秒 |

示例：
```json
{"code":0,"msg":"success","data":{"success":true,"message":"模型回复：\n你好！我是小智…","latencyMs":1203}}
```

### 1.2 状态查询（沿用现有列表接口，不新增接口）

在现有 `GET /platform/models/list` 返回的 `ModelConfigDTO` 中**新增两个字段**：

| 字段 | 类型 | 说明 |
|---|---|---|
| `lastTestStatus` | String | `none` / `pass` / `fail`（缺省 `none`） |
| `lastTestTime` | Date | 最近测试时间，可为空 |

前端据此渲染 LED，无需额外请求。

### 1.3 状态持久化

- 新增 changelog SQL：给 `ai_model_config` 表加 `last_test_status varchar(16) DEFAULT 'none'`、`last_test_time datetime`。
- `ModelConfigEntity`、`ModelConfigDTO` 同步加字段。
- 测试完成后由后端写入这两个字段（成功 `pass`，失败 `fail`）。

---

## 2. 前端契约

### 2.1 新增 API（`apis/module/model.js`）

```js
testModel(id, payload)   // POST /platform/models/test/{id}，payload = { text, imageBase64, audioBase64 }
```

沿用现有 `RequestService.sendRequest().url().method().data().success(cb)` 风格；测试请求超时设为 45s（如 `httpRequest.js` 不支持 per-request timeout，则只在注释中说明，不改全局）。

### 2.2 新增组件

`components/ModelTestDialog.vue`：自绘 `el-dialog`（不依赖 `CustomDialog` 的 footer slot）。

- props: `visible`, `modelId`, `modelName`, `modelType`
- 内部按 `modelType` 选择输入模板：
  - `llm` / `intent` / `tts` / `memory` / `rag`：文本框（`el-input type=textarea`），默认值见原型
  - `vllm`：`el-radio-group`（内置示例图 / 上传）+ 问题文本框
  - `asr` / `vad`：`el-radio-group`（内置示例音频 / 上传）
- 点「开始测试」→ 调 `testModel` → 显示 loading → 显示结果（`success` 绿勾 / 失败红叉 + `message` + 耗时）。
- 结果 `:visible.sync` 关闭；测试成功后 emit `success` 让父组件刷新列表状态。
- 弹窗内**不渲染**节点选择、错误码、requestId、说明性文字。

### 2.3 现有页面最小改动（`ModelConfig.vue`）

1. `<el-table-column>` 在「模型名称」后插入一列「连通状态」，模板渲染 LED + 文案。
2. 操作列最前面加一个 `<el-button type="text" size="mini">测试</el-button>`。
3. `<script>` 引入 `ModelTestDialog`，加 `openTest(row)`、`onTestSuccess()`。
4. `<style scoped>` 追加 LED 样式（约 6 行）。
5. **不改动**左侧菜单、搜索栏、表尾批量栏、分页、页脚、任何现有列的顺序与宽度设置。

---

## 3. 后端执行侧（xiaozhi-server）契约

- 沿用 v1.4 方案：manager-api 通过**现有 WS 动作通道**下发 `model_test` 到已配置的服务端节点；服务端不在弹窗中暴露。
- 服务端按模型类型选择真实调用方式：`llm/vllm` 用 HTTP API，`asr` 流式用 WebSocket，`tts` 按 provider 用 HTTP/WebSocket，`vad` 本地推理，`intent/memory` 依赖 LLM 或自身 API，`rag` 在 Java 侧健康检查。
- 所有 provider 复用 `core.utils.*.create_instance` 工厂。
- 安全：日志脱敏（消息日志与 WS headers）、错误文本脱敏、结果不回传密钥、40s 超时、并发上限 4。
- 结果映射为 `{success, message, latencyMs}` 三段，不向上传递错误码与堆栈。

---

## 4. 模型类型与支持范围

`llm / vllm / asr / vad / tts / intent / memory / rag` 全部提供测试。
`slm` 当前无 provider 实现，返回 `success=false, message="该类型暂不支持自动测试"`（前端该类型行不显示测试按钮）。

---

## 5. 分工边界

- **后端 subagent**：只改 `main/manager-api/**`、`main/xiaozhi-server/**`，不动前端。
- **前端 subagent**：只改 `main/manager-web/**`，不动后端。
- 双方都不改 `docs/**` 已确认的方案文档；如需调整契约，先报告再由主 agent 统一裁决。

---

## 6. v1.1 补充：测试音频的格式、上限与可见状态

> 起因：内置示例音频（`wakeup_words_short.wav`，1.56s 的"我在这里哦"）被截断到 1 秒后送入 ASR，
> 多数 provider 返回空文本；同时服务端把任何非 WAV 上传都当裸 PCM 处理、并统一截到 1 秒，
> 用户上传的 M4A 既没有 UI 反馈也没有真正被识别，看起来就像"没上传成功"。

### 6.1 数据形态

- 服务端唯一接受 `16kHz / 16bit / 单声道 PCM`；WAV 会被重采样/降混，压缩容器（M4A/MP3/OGG/WebM/FLAC）
  由服务端 ffmpeg 转码（部署镜像已内置 ffmpeg）。
- 音频上限 `10 秒`（`MAX_AUDIO_BYTES = 320000`）。超过则截断到前 10 秒，并在结果里标注；
  manager-api 对 base64 长度 > 900k 字符的请求直接返回明确提示，避免超长报文打断 WebSocket。
- 网页端用 Web Audio 解码并在浏览器内转成 PCM 后再上传，因此 `audioBase64` 通常是裸 PCM；
  直接调用接口的调用方可以传 WAV 或压缩音频。
- 静音/空音频不再走"识别不到内容"，而是直接返回音频层错误（"音频几乎全是静音…"）。

### 6.2 内置示例音频

- 资源：`main/xiaozhi-server/config/assets/asr_test.wav`，4.1 秒清晰中文「不好意思，我现在有点事情要忙」，
  由 `main/xiaozhi-server/scripts/generate_asr_test_sample.py` 从项目自带 TTS 素材在静音边界切分、重采样生成。
- 前端在单选下方显示示例内容文案，用户能确认"内置音频不是空的"。

### 6.3 上传状态（UI 必需）

`ModelTestDialog` 的上传分支必须有可见状态，禁止只放一个按钮：

| 状态 | 展示 | 是否允许开始测试 |
|---|---|---|
| `idle` | 提示"请先选择音频文件" | 否 |
| `decoding` | "正在解析音频…" | 否 |
| `ready` | 文件名 + `时长 · 原始大小 → 发送大小`，可试听/移除 | 是 |
| `error` | 文件名 + 具体原因（解码失败/静音/空文件） | 否 |

- 结果区额外显示"本次已发送：{size} 的 16kHz 单声道 PCM"。
- 服务端在 ASR/VAD 结果文案里回显实际收到的音频（`内置示例音频 4.1 秒 / 129 KB` 或 `上传音频 …`），
  用于确认"文件确实到达了测试节点"，而不只是浏览器里选过。

