# 模型服务 · 表格设计规范 v1.0

> 适用范围：`views/ModelConfig.vue` 的「模型服务」列表表格。
> 目标环境：1920×1080 浏览器最大化；全局侧边栏 224px；`.app-viewport` 左右内边距 28px；顶栏 72px，上下内边距 26 / 36px。
> 技术栈：Vue2 + Element UI 2.15 + el-table，SCSS scoped，内网离线（无 CDN、无外部字体）。
> 本文档是**重写依据**，不是增量补丁。凡与旧实现冲突之处，一律以本文档为准。

---

## 0. 结论先行（四个根因 → 四条规则）

| 客户看到的问题 | 真实根因 | 本规范的规则 |
| --- | --- | --- |
| 右侧一大片空白，表格没铺满 | `.page` 上写了 `max-width:1440px`，且列宽用 `min-width` 让 el-table 自己分配，剩余空间不可控 | 容器宽度 → 列宽**显式计算**，去掉 `max-width`，全部列用 `width` 而非 `min-width` |
| 竖向滚动条压住「操作」列最右的删除按钮 | 列宽总和 = 容器满宽，滚动条出现后 body 宽度少 10~17px，最后一列被挤出可视区 | 列宽总和 = **容器宽 − 12px 滚动条槽位**，槽位永远预留 |
| 开关后面「有两个黑点」 | ①「默认」列仅 54px，内容盒 34px < 开关 38px，被 `.cell` 的 `overflow:hidden` 裁切；②全局 `.custom-switch .el-switch__core{width:35px;padding:0 20px}` 在 `border-box` 下把内容宽压成 0，轨道两端圆弧重叠 + 旋钮 `left:100%/margin-left:-18px` 溢出被裁 | ①②**双保险**：控制类列宽 ≥ 76px（内容盒 56px，左右各 9px 余量）＋ 开关**完全自绘**（不继承任何 el-switch 规则） |
| 「模型名称」空一大片、操作按钮被推到很右 | 弹性空间全部灌进「模型名称」一列 | 剩余空间按 **2.0 : 1.25 : 1.55** 分摊到 模型名称 / 接口类型 / 空间可用 三列 |

---

## 1. 基线

### 1.1 内容区宽度（唯一宽度基准）

```
containerW = viewportWidth − 224（侧边栏） − 56（左右 28 padding）
1920 → 1640    1366 → 1086    1280 → 1000
```

**不要用 `window.innerWidth` 做列宽判断**，必须实测 `.surface` 的 `clientWidth`（侧边栏折叠、浏览器滚动条、未来嵌入抽屉时 innerWidth 会骗人）。用 `ResizeObserver` 监听 `.surface`。

### 1.2 纵向空间

```
contentH = 100vh − 72（顶栏） − 26 − 36（上下 padding）
1920×1080 → 946
```

卡片 `.surface` 用 `flex:1; min-height:0` 撑满 946，表体在卡片内滚动，分页常驻卡片底部 → **任何行数下分页都贴底，永远不会被顶出屏幕**。

### 1.3 设计令牌（沿用现有视觉语言，不新增色相）

```scss
--ink:#1b2233;      // 模型名称、标题
--ink-2:#3c4657;    // 正文
--ink-3:#5c667a;    // 表头、模型 ID、接口类型
--muted:#7c8698;    // 说明
--faint:#98a1b2;    // 时间戳、未启用文案
--brand:#2f6bff;    --brand-ink:#2450c8;    --brand-soft:#eef3fe;
--ok:#2f9e7d;       --ok-ink:#23806a;       --bad:#cf4b4b;  --idle:#a5adbb;
--canvas:#f6f8fb;   --surface:#ffffff;
--line:#e9edf4;     --line-soft:#f1f4f9;
--ease:cubic-bezier(.16,1,.3,1);
```

禁用纯黑 `#000` 与死灰 `#888`；最深的文字是 `#1b2233`，最浅的实色文字是 `#a8b0bf`（仅 placeholder）。

---

## A. 列宽系统

### A.1 三档位（按 containerW 判定，不是按屏幕宽度）

| 档位 | containerW | 场景 | 是否允许横向滚动 |
| --- | --- | --- | --- |
| **XL** | ≥ 1500 | 1920 屏（1640） | 否 |
| **L** | 1180 ~ 1499 | 1366 屏（1086） | 否 |
| **M** | 980 ~ 1179 | 1280 屏（1000） | 否 |
| **S** | < 980 | 更窄 / 侧栏展开挤压 | 是（表格最小宽 988，出现横向滚动） |

### A.2 分配算法（三步，可直接实现）

```
1) avail  = containerW − 12                 // 12 = 竖向滚动条槽位，永远预留
2) fixed  = sel + id + status + enabled + default + action + (isTTS ? voice : 0)
3) pool   = avail − fixed                   // 剩余空间
   name  = pool × 2.00/4.80
   iface = pool × 1.25/4.80
   space = pool × 1.55/4.80
   // 取整后把误差补给 name，保证 fixed + pool === avail（1px 不差）
```

权重含义：模型名称最长、最能承压（2.0）；接口类型是短枚举（1.25）；空间可用要同时放开关 + 名称（1.55）。
浮点误差补到 `name`，**保证列宽总和恒等于 avail**——这是「不出现横向滚动条」的数学前提。

### A.3 各档位列宽实测值（px，可直接抄进代码）

**XL · 1920 屏 · container 1640 · avail 1628**

| 列 | 选择框 | 模型ID | 模型名称 | 连通状态 | 接口类型 | 启用 | 默认 | 空间可用 | 操作 | 合计 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 宽 | 44 | 172 | **407** | 128 | **254** | 76 | 76 | **315** | 156 | **1628** |

**XL · TTS 页（多「语音管理」）· avail 1628**

| 列 | 选择框 | 模型ID | 模型名称 | 连通状态 | 接口类型 | 启用 | 默认 | 空间可用 | 语音管理 | 操作 | 合计 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 宽 | 44 | 172 | **370** | 128 | **231** | 76 | 76 | **287** | 88 | 156 | **1628** |

**L · 1366 屏 · container 1086 · avail 1074**

| 列 | 选择框 | 模型ID | 模型名称 | 连通状态 | 接口类型 | 启用 | 默认 | 空间可用 | 操作 | 合计 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 宽 | 44 | 152 | **195** | 120 | **121** | 72 | 72 | **150** | 148 | **1074** |

**L · TTS 页 · avail 1074**

| 列 | 选择框 | 模型ID | 模型名称 | 连通状态 | 接口类型 | 启用 | 默认 | 空间可用 | 语音管理 | 操作 | 合计 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 宽 | 44 | 152 | **160** | 120 | **99** | 72 | 72 | **123** | 84 | 148 | **1074** |

**M · 1280 屏 · container 1000 · avail 988**

| 列 | 选择框 | 模型ID | 模型名称 | 连通状态 | 接口类型 | 启用 | 默认 | 空间可用 | 操作 | 合计 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 宽 | 40 | 140 | **174** | 112 | **108** | 70 | 70 | **134** | 140 | **988** |

**M · TTS 页 · avail 988**

| 列 | 选择框 | 模型ID | 模型名称 | 连通状态 | 接口类型 | 启用 | 默认 | 空间可用 | 语音管理 | 操作 | 合计 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 宽 | 40 | 140 | **155** | 112 | **97** | 70 | 70 | **120** | 44 | 140 | **988** |

> M 档 TTS 的「语音管理」退化为 **40px 图标按钮**（tooltip「语音管理」），把 32px 还给接口类型列，才能使接口类型留在 96px 下限之上、同时不出现横向滚动。

### A.4 列宽红线（任何改动都不得突破）

| 列 | 内容最小需求 | 下限 | 说明 |
| --- | --- | --- | --- |
| 选择框 | 14 复选框 + 2×15 padding | 40 | 40 时 padding 13，仍不贴边 |
| 模型ID | 等宽 12px × 14 字符 ≈ 101 | 140 | `LLM_ChatGLM_LLM` 不换行，超出省略 + title |
| 模型名称 | 13px 加粗，≥ 10 汉字 | 150 | 弹性列，见 A.5 |
| 连通状态 | 7 点 + 8 gap + 「测试中」3 字 ≈ 62，双行 | 112 | 双行：主行 12.5 / 副行 11 |
| 接口类型 | `openai-compatible` 截断到 `openai-com…` | 96 | 单行省略 + title |
| **启用** | 开关 38 + 锁图标 14 + gap 4 = 56，**加左右 padding 20 → 76** | **70** | 70 时 padding 各 6，开关左右各余 4px；**< 70 视为缺陷** |
| **默认** | 开关 38 + padding 20 | **70** | 旧版 54px = 34px 内容盒 → 必然裁切，禁止 |
| 空间可用 | 开关 38 + 8 + 名称 6 字 ≈ 72 | 120 | 名称单行省略 + title |
| 语音管理 | 文字按钮 72 | 84 | 窄档退化为 40 图标钮 |
| 操作 | 测试 34 + 3×24 图标 + 3×2 gap + padding-right 16 ≈ 124 | 140 | **right padding 至少 16**，见 C.2 |

### A.5 「模型名称空一大片」的解法

弹性空间**不再由单列独吞**，而是按 2.0 : 1.25 : 1.55 摊到三列：

- 1920 下模型名称 407（≈ 27 个汉字），接口类型 254，空间可用 315 —— 三列都「略有富余但不空」，视觉重心落在左半屏，操作列稳定在 156 的位置，不会随窗口宽度大幅漂移。
- 若将来再加文本列（如「版本」），只需在权重表里加一项并重跑 A.2 算法，**不改任何硬编码**。

### A.6 el-table 落地方式（关键：不要用 min-width）

```js
// 全部列用 width，不用 min-width —— min-width 会让 el-table 在滚动条出现后
// 重新分配宽度，导致「表格比容器宽 1~17px」→ 横向滚动条 / 列抖动
<el-table :data="rows" :style="{ width: total + 'px' }" class="model-table">
  <el-table-column type="selection" :width="w.sel" align="center" />
  <el-table-column prop="id"        :width="w.id"    label="模型ID" />
  <el-table-column prop="modelName" :width="w.name"  label="模型名称" />
  ...
</el-table>
```

同时：

- `.page { width:100%; max-width:none; }` —— **删掉 `max-width:1440px`**（旧的右侧空白根因）。
- `th/td` 加 `overflow:visible`（至少控制类列），只让 `.cell` 里的**文本节点**省略。
- `:fit="true"` 保留，但因为所有列都是 `width`，el-table 没有可拉伸列，不会擅自加宽。
- 列宽变化后 `this.$refs.table.doLayout()`；`ResizeObserver` 里做 120ms 防抖。

```js
function resolveColumns(containerW, isTTS) {
  const tier = containerW >= 1500 ? 'XL' : containerW >= 1180 ? 'L' : 'M';
  const BASE = {
    XL: { sel:44, id:172, status:128, en:76, df:76, act:156, voice:88 },
    L:  { sel:44, id:152, status:120, en:72, df:72, act:148, voice:84 },
    M:  { sel:40, id:140, status:112, en:70, df:70, act:140, voice:44 },
  }[tier];
  const avail = Math.max(containerW - 12, 988); // S 档：最小 988，允许横滚
  const voice = isTTS ? BASE.voice : 0;
  const fixed = BASE.sel + BASE.id + BASE.status + BASE.en + BASE.df + BASE.act + voice;
  const pool  = avail - fixed;
  const name  = Math.round(pool * 2.00 / 4.80);
  const iface = Math.round(pool * 1.25 / 4.80);
  const space = pool - name - iface;          // 吃误差，保证总和 === avail
  return { ...BASE, voice, name, iface, space, avail };
}
```

---

## B. 开关控件规范

### B.1 为什么旧开关会「长黑点」

两个原因叠加，缺一不可：

1. **列宽不足**：「默认」列 54px，扣掉 `.cell` 左右各 10px → 内容盒 34px，而开关 38px。`.el-table .cell` 是 `overflow:hidden`，右侧 4px 轨道 + 旋钮阴影被裁掉 → 轨道右端变成一块**深色直角残留**，和左侧圆端一起看起来像「两个黑点」。
2. **全局样式污染**：`AddModelDialog` 里的 `.custom-switch .el-switch__core{ width:35px; padding:0 20px; border-radius:20px }`。`box-sizing:border-box` 下 35px 宽塞 40px 水平 padding，内容宽度被压到 0，两端 20px 的圆角互相重叠成一坨黑；旋钮又用 `left:100%; margin-left:-18px` 定位，跑出轨道再被裁 → 视觉上只剩两个深色残点。

### B.2 结论：开关**全部自绘**，一行 el-switch 都不许用

用 `<button class="sw">` + `<span class="sw-dot">`，类名与 `el-switch` 无任何重名，**不可能被全局样式命中**。

| 项 | 值 |
| --- | --- |
| 轨道 | 38 × 20，`border-radius:10px`，`box-sizing:border-box`，`padding:0`，`border:0` |
| 圆点 | 16 × 16，`border-radius:50%`，`top:2px; left:2px`（四边内缩 2） |
| 滑动距离 | `translateX(18px)`（= 38 − 16 − 2×2），**只用 transform** |
| 关闭轨道 | `#c8d0dd`，hover `#bac4d3` |
| 开启轨道 | `#2f6bff`，hover `#2459e0` |
| 锁定轨道（默认模型 + 已启用） | `#9db4f7`（品牌色混白 40%），`cursor:default`，禁用 hover |
| 圆点 | `#ffffff`，`box-shadow:0 1px 2px rgba(23,34,58,.28), 0 0 0 .5px rgba(23,34,58,.06)` |
| 锁定图标 | 开关右侧 4px，14px `el-icon-lock`，色 `#98a1b2` |
| 焦点环 | `box-shadow:0 0 0 3px rgba(47,107,255,.18)`（仅 `:focus-visible`） |
| 动效 | `background .2s var(--ease)`，`transform .24s var(--ease)` |

### B.3 完整 SCSS

```scss
// 尺寸写死成变量，任何地方都不许用 calc 改它
$sw-w: 38px; $sw-h: 20px; $sw-dot: 16px; $sw-inset: 2px;
$sw-travel: $sw-w - $sw-dot - $sw-inset * 2; // 18px

.sw {
  position: relative;                 // 圆点定位基准，不用 left:100%
  flex: none;
  display: inline-block;
  width: $sw-w;  height: $sw-h;
  padding: 0; border: 0;              // 关键：清掉任何继承来的 padding/border
  border-radius: $sw-h / 2;
  background: #c8d0dd;
  box-sizing: border-box;
  cursor: pointer;
  vertical-align: middle;
  -webkit-tap-highlight-color: transparent;
  transition: background .2s var(--ease);

  .sw-dot {
    position: absolute;
    top: $sw-inset; left: $sw-inset;  // 四边等距内缩，永不贴边
    width: $sw-dot; height: $sw-dot;
    border-radius: 50%;
    background: #fff;
    box-shadow: 0 1px 2px rgba(23, 34, 58, .28), 0 0 0 .5px rgba(23, 34, 58, .06);
    transition: transform .24s var(--ease);
    will-change: transform;
  }

  &:hover { background: #bac4d3; }

  &:focus { outline: 0; }
  &:focus-visible { box-shadow: 0 0 0 3px rgba(47, 107, 255, .18); }

  &.is-on {
    background: var(--brand);
    &:hover { background: #2459e0; }
    .sw-dot { transform: translateX($sw-travel); }
  }

  // 锁定：默认模型且已启用。保持「开」的语义，但不可操作
  &.is-locked {
    background: #9db4f7;
    cursor: default;
    pointer-events: none;            // 点击交给外层 tooltip 解释原因
    .sw-dot { transform: translateX($sw-travel); }
  }
}
```

模板：

```html
<div class="sw-wrap">
  <button type="button" class="sw" :class="{ 'is-on': row.isEnabled === 1, 'is-locked': isLocked(row) }">
    <span class="sw-dot"></span>
  </button>
  <i v-if="isLocked(row)" class="el-icon-lock sw-lock"></i>  <!-- 14px，#98a1b2 -->
</div>
```

### B.4 为什么圆点「永远」完整

1. **不参与外部布局挤压**：`flex:none`，宽高写死，父级 `.sw-wrap` 是 `inline-flex`，不会被文案压缩。
2. **不越界**：旋钮靠 `top/left = 2px` 内缩定位，位移用 `transform`（不影响盒模型、不改变 `scrollWidth`），最大位移后右边缘恰好 = 38 − 2 = 36，仍在轨道内。
3. **不被裁**：控制类列单元格 `overflow: visible`；且列宽 ≥ 70，内容盒 ≥ 56 > 38，左右各留 ≥ 9px 物理余量。
4. **不受全局样式影响**：类名 `sw` / `sw-dot`，与 `el-switch__core` 完全不同族。

三态一览：**关闭**（灰轨+左点）· **开启**（蓝轨+右点）· **锁定**（浅蓝轨+右点+🔒，不可点）。
空间可用列的开关同款，只是不带锁定态。

---

## C. 滚动条处理

### C.1 核心：12px 槽位，永远预留

```
列宽总和 === containerW − 12
```

- 竖向滚动条出现：占掉 body 的 10px，剩余 2px 是白缝 → 列宽总和仍 ≤ body 宽度 → **不产生横向滚动条**。
- 竖向滚动条消失：右侧自然留 12px 白边，与卡片右侧 12px 内边刚好一致，视觉上就是「表格右内边距」，不空。

**不要再使用 `scrollbar-gutter: stable`**（旧实现同时在用 JS 预留 + `stable`，等于预留两次，反而把列挤窄）。二者只能取其一，本规范取「JS 预留 12px + 无 `stable`」。

滚动条本体（Webkit，内网 Chromium 内核）：

```scss
.el-table__body-wrapper::-webkit-scrollbar { width: 10px; height: 10px; }
.el-table__body-wrapper::-webkit-scrollbar-track { background: transparent; }
.el-table__body-wrapper::-webkit-scrollbar-thumb {
  background: rgba(92, 102, 122, .26);
  border: 3px solid transparent;
  background-clip: content-box;
  border-radius: 999px;
}
.el-table__body-wrapper::-webkit-scrollbar-thumb:hover { background: rgba(92, 102, 122, .42); background-clip: content-box; }
```

（10px 轨道 + 3px 透明边框 = 视觉 4px 细条，但**占满 10px 布局宽度**，与 12px 预算吻合。）

### C.2 「操作」列不被遮挡的三重保证

1. **列宽预算**：156px 已含 `padding-right:16px`；内容右边缘距列右边界 16px。
2. **槽位隔离**：操作列右边界距容器右边界还有 12px → 按钮距卡片右边 ≥ 28px，滚动条只可能落在最后 12px 里，**物理上碰不到按钮**。
3. **兜底**：`td:last-child .cell { padding-right:16px; }`，并且 `td:last-child { overflow: visible }`，即使出现意外，图标也不会被 `overflow` 切掉。

```scss
.model-table ::v-deep td.el-table__cell:last-child .cell,
.model-table ::v-deep th.el-table__cell:last-child .cell { padding-right: 16px; }
```

> 反例（旧实现）：操作列 `padding: 0 6px` + `align:right` + 列宽 = 满宽 → 滚动条直接压在删除图标上。

### C.3 横向滚动条（仅 S 档出现）

- **只在表体内滚**：`.el-table__header-wrapper { overflow: hidden }`，竖向滚动只发生在 `.el-table__body-wrapper`；表头永远固定可见。
- **表头表体同步**：el-table 原生同步 body→header 的横向 `scrollLeft`，不要自造双滚动容器。
- **分页常驻**：`.tfoot` 在 `.el-table` **之外**（卡片底部，`flex:none`），横向滚动时不动，永远可见。
- S 档给 body 一个 `min-width: 988px` 的滚动提示：`scrollbar` 常显（不要 `overlay` 自动隐藏），让用户知道可以横滚。
- 横向滚动条占 10px 高度 → 表体底部 padding 加 2px，避免最后一行贴着滚动条。
- 不要给表格加 `border-collapse: separate` 或阴影，横向滚动时会出现拖影。

### C.4 表格垂直结构

```
.surface (flex column, flex:1, min-height:0, overflow:hidden, radius 12)
├─ .el-table (flex:1, min-height:0, display:flex, flex-direction:column)
│   ├─ header-wrapper  (flex:none, 46px)
│   └─ body-wrapper    (flex:1, overflow-y:auto, overflow-x:auto)
└─ .tfoot (flex:none, 58px, border-top)
```

行少时表体留有空白（自然），行多时只在 `body-wrapper` 内滚动 —— **页面本身永不出现滚动条**。

---

## D. 间距与层级

### D.1 尺寸表

| 元素 | 值 |
| --- | --- |
| 表头高 | 46px（`th` padding 0，line-height 46，或 44 + 1px 下边框，取 46 含边框） |
| 行高 | `clamp(56px, (contentH − 182 − 46 − 58) / 行数, 66px)`。1920×1080 下 10 行 → **65.8 ≈ 66px**，正好铺满、页脚贴底、**不出现半截行**；行数多时回落到 56px 并在表体内滚动 |
| 文本列内边距 | 左 12 / 右 12 |
| 控制列（启用/默认）内边距 | 左 10 / 右 10（70px 档：6 / 6） |
| 操作列内边距 | 左 8 / 右 16 |
| 卡片圆角 / 边框 | 12px / 1px `#e9edf4` |
| 卡片内分隔线 | `#f1f4f9`（行）、`#e9edf4`（表头下、分页上） |
| 表头背景 | `#fbfcfe` |
| 行 hover | `#f8fafd` |
| 选中行 | `#f5f8ff`（配合左侧 2px `#2f6bff` 伪元素，可选） |

### D.2 文字层级

| 位置 | 字号 | 字重 | 颜色 | 其他 |
| --- | --- | --- | --- | --- |
| 模型ID | 12px | 400 | `#5c667a` | 等宽 `ui-monospace, Consolas`；`letter-spacing:0`；单行省略 + `title` |
| 模型名称 | 13px | 600 | `#1b2233` | 单行省略 + `title`；行高 18 |
| 「默认」角标（名称后） | 10px | 600 | `#2450c8` on `#eef3fe` | 高 17，radius 4，padding 0 5，与名称 gap 7 |
| 连通状态·主行 | 12.5px | 600 | 通过 `#23806a` / 异常 `#b84646` / 测试中 `#2450c8` / 未测 `#5c667a` | 行高 17 |
| 连通状态·副行（时间） | 11px | 400 | `#98a1b2` | 行高 15，`MM-DD HH:mm`，测试中不显示 |
| 状态圆点 | 7px | — | 同上 + `box-shadow:0 0 0 3px` 同色 14% 光晕 | 与文案 gap 8 |
| 接口类型 | 12.5px | 400 | `#5c667a` | 单行省略，`title` 显示全称 |
| 空间可用·名称（开） | 12px | 550 | `#23806a` | 与开关 gap 8，单行省略 |
| 空间可用·名称（关） | 12px | 400 | `#98a1b2` | 文案「平台专属」 |
| 表头 | 12px | 600 | `#5c667a` | `letter-spacing:.01em`，不换行 |
| 操作·「测试」 | 12px | 600 | `#2450c8` | 文本按钮，hover `#eef3fe` |
| 操作·图标按钮 | 13px 图标 | — | `#9aa3b3`（hover `#1b2233`；删除 hover `#cf4b4b` on `#fbeced`） | 24×26，radius 6 |

### D.3 对齐

- 文本列：左对齐（模型ID / 名称 / 接口类型 / 空间可用）。
- 控制列：居中（启用 / 默认）。
- 操作列：**右对齐**，按钮组内部 gap 2，最后一颗按钮右边缘对齐列右内边距线。
- 数字/时间不单独立列，随状态副行左对齐，避免参差。

---

## E. 验收清单（重写后逐条对照）

- [ ] 1920×1080 最大化：表格右边缘与卡片右边缘间距 = 12px，**无**横向滚动条，**无**大块空白。
- [ ] `.page` 中已无 `max-width`。
- [ ] 9 列 / 10 列（TTS）列宽总和 = 1628（1920）；1366 屏 = 1074；1280 屏 = 988。
- [ ] 竖向滚动条出现后，操作列 3 个图标完整可见，删除按钮右边缘距滚动条 ≥ 16px。
- [ ] 开关在任何缩放下都是完整圆角胶囊 + 完整圆点，**无**黑点、无被切边。
- [ ] 默认模型（已启用）显示为浅蓝锁定态 + 锁图标，点击有 tooltip 说明，不弹确认框。
- [ ] 全局搜索 `.el-switch` 在 ModelConfig.vue 中零命中。
- [ ] 1280 / 1366 屏无横向滚动条；< 980 才出现，且表头固定、分页常驻。
- [ ] 模型名称 407 / 接口类型 254 / 空间可用 315（1920），三列均有可见余白但不空。
- [ ] 切换 Tab 到 TTS（多一列）后不出现横向滚动条（1920 / 1366 / 1280 三档均已验证）。
- [ ] 行 hover 背景 `#f8fafd`，过渡 `.16s var(--ease)`，无位移、无弹跳。
