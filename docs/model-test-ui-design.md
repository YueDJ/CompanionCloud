# 模型配置「连通性测试」前端交互设计文档

> 版本：v2.0（简化版，按用户逐轮反馈重写）
> 日期：2026-12-06
> 最终原型：`docs/model-test-ui-prototype.html`（已由用户确认）
> 说明：v1.x 中的批量测试、状态演示区、节点选择、错误码展示等内容**已被用户否定，不予实施**。

---

## 1. 设计原则

1. **不新建页面**：完全基于现有 `ModelConfig.vue`，只在上面加功能。
2. **不破坏布局**：左侧分类菜单、搜索栏、表尾批量栏、分页、页脚、现有表格列的顺序与宽度一律不动。
3. **只加两处 UI**：表格新增一列「连通状态」；操作列新增一个「测试」按钮。
4. **一个简洁弹窗**：按模型类型给测试输入，点测试出结果。弹窗内不出现节点选择、错误码、requestId、密钥提示或任何说明性文字。
5. **让 UI 自己说明**：不堆文字说明，靠按钮、输入框、状态色和结果区表达。

---

## 2. 页面改动清单（仅 ModelConfig.vue）

| 位置 | 改动 |
|---|---|
| 表格列 | 在「模型名称」之后新增「连通状态」列（宽 90px），渲染 LED + 文案 |
| 操作列 | 在「修改」之前新增「测试」文字按钮（`type="text" size="mini"`） |
| template 末尾 | 挂载 `<ModelTestDialog>` |
| script | import 组件、注册、data 加 `testDialogVisible/testModel`、methods 加 `openTest/onTestSuccess` |
| style scoped | 追加约 8 行 LED 与测试按钮样式 |

**LED 状态**（数据来自 `row.lastTestStatus`）：

| 值 | 颜色 | 文案 |
|---|---|---|
| `none`（缺省） | 灰 `#c8ced8` | 未测 |
| `running` | 蓝 `#5778ff` 闪烁 | 测试中 |
| `pass` | 绿 `#39b89a` | 正常 |
| `fail` | 红 `#fd5b63` | 异常 |

测试完成后无论成功失败都刷新列表（`ModelTestDialog` emit `finished`，父组件调用 `loadData()`），避免 LED 卡在测试中。

---

## 3. 测试弹窗（ModelTestDialog.vue）

- 宽 600px，自绘 `el-dialog`（不用 `CustomDialog`，因其无 footer slot）。
- header：「测试模型」+ 模型名；footer：「取消」/「开始测试」（测试中显示 loading）。

**按模型类型显示不同输入**（这是用户的核心要求）：

| 模型类型 | 输入控件 | 默认值 |
|---|---|---|
| llm / intent / tts / memory / rag | 文本域 | 各类型一句默认测试文本 |
| vllm | 单选（内置示例图 / 上传）+ 问题文本域 | "请描述这张图片的内容。" |
| asr / vad | 单选（内置示例音频 / 上传）+ 上传状态卡（文件名 / 时长 / 原始大小 → 发送大小 / 试听 / 移除） | 内置示例音频 |

**结果区**：
- 成功：绿勾 + "测试通过" + 耗时 + `message`（模型回复 / 识别文本 / 合成信息）
- 失败：红叉 + "测试失败" + 耗时 + `message`（一句人话原因）
- `message` 由后端给出，**不含密钥、堆栈、错误码、requestId**

**明确不做**：节点选择、批量测试、状态演示区、错误码切换、详情展开、应用配置按钮、说明性文字。

---

## 4. API 与 i18n

- `apis/module/model.js` 新增 `testModel(id, payload)`：`POST /platform/models/test/{id}`，payload `{text, imageBase64, audioBase64}`；不使用自动重试。
- i18n：6 个语言文件补齐新增 key（`check:i18n` 校验通过，各 1601 key）。

---

## 5. 与后端契约

见 `docs/model-test-implementation-contract.md`。前端不关心底层是 HTTP API 还是 WebSocket，由后端按模型类型自动选择。
