# 对外 WebSocket 地址参数改造计划

## 背景

`server.websocket` 当前同时被两个完全不同的使用方读取：

| 使用方 | 代码位置 | 需要什么地址 |
| --- | --- | --- |
| 设备 OTA 下发（含控制台测试页拨号） | `OTAController.java:87`、`DeviceServiceImpl.java:255` | **公网可达**的 `ws://` / `wss://` 地址 |
| 控制台模型连通性测试 | `ModelTestService`（manager-api 容器内发起连接） | **容器内可达**的地址 |

一个参数承担两种语义，导致历史上两次改坏：

1. 填 `ws://127.0.0.1:18000/...` → 容器内指向自己，模型测试失败，设备也连不上
2. 为修测试改成 `ws://companioncloud-server:8000/...` → 容器内通了，但设备拿到 Docker 内部容器名，外网无法解析，OTA 拨号失败
3. 又改回公网 `ws://134.175.170.137/xiaozhi/v1/` → 两边都通，但依赖云主机 hairpin NAT 与 80 端口 WS 反代，属于基础设施巧合，不是程序自适应

## 目标

- 对外地址由**界面配置**，不再依赖手工改库或改代码
- 内外地址彻底解耦，任一侧改动不影响另一侧
- 保持向后兼容：新参数留空时回退旧参数，老部署不中断

## 设计

### 参数

新增 `sys_params` 条目：

| param_code | 默认值 | 用途 |
| --- | --- | --- |
| `server.websocket_public` | 空字符串 | 对外地址，给设备 / OTA / 测试页下发 |
| `server.websocket` | 保持原值 | 对内地址，给 manager-api 模型测试使用 |

前端无需改动：`ParamsManagement.vue` 已按 `server.` 前缀自动分组，新参数会自动出现在
**参数管理 → server → 根分组**，可直接编辑。

### 读取规则

```
OTA / DeviceServiceImpl:
    public = getValue("server.websocket_public")
    wsUrl = isBlank(public) ? getValue("server.websocket") : public

ModelTestService:
    wsUrl = getValue("server.websocket")     // 不变
```

`public` 留空时回退旧参数，保证升级过程中不会出现「新参数还没填、老参数被清空」的断档。

### 支持多节点

现有 `server.websocket` 支持 `;` 分隔多节点并随机选择。`server.websocket_public` 沿用同样规则：
按 `;` 拆分，随机选一个下发。

## 改动清单

### 1. 数据库迁移

新增 `db/changelog/<timestamp>.sql`：

```sql
INSERT INTO `sys_params` (`id`, `param_code`, `param_value`, `value_type`, `param_type`, `remark`)
SELECT <unused_id>, 'server.websocket_public', '', 'string', 1,
       '对外 WebSocket 地址，供设备与 OTA 使用；多个用;分隔；留空时回退 server.websocket'
WHERE NOT EXISTS (SELECT 1 FROM `sys_params` WHERE `param_code` = 'server.websocket_public');
```

在 `db.changelog-master.yaml` 追加对应 changeSet。采用「不存在才插入」，避免重复执行覆盖用户配置。

### 2. Java 改动

- `Constant.java`：新增 `SERVER_WEBSOCKET_PUBLIC`
- `OTAController.java`：健康检查与地址读取改用「public 优先、回退旧参数」
- `DeviceServiceImpl.java`：`DeviceReportRespDTO.Websocket.setUrl()` 使用同一规则
- `ModelTestService.java`：**不改**，继续读 `server.websocket`

抽一个私有方法避免两处重复判断，例如：

```java
private String resolvePublicWebsocket() {
    String external = sysParamsService.getValue(Constant.SERVER_WEBSOCKET_PUBLIC, true);
    return StrUtil.isBlank(external)
        ? sysParamsService.getValue(Constant.SERVER_WEBSOCKET, true)
        : external;
}
```

### 3. 单元测试

覆盖四种情况：

- public 有值 → 返回 public
- public 为空 → 回退 server.websocket
- public 为多节点 → 返回其中一个且格式正确
- 两者都为空 → 保持现有错误提示，不返回空串

### 4. 云端落地

| 参数 | 目标值 |
| --- | --- |
| `server.websocket_public` | `ws://134.175.170.137/xiaozhi/v1/` |
| `server.websocket` | `ws://companioncloud-server:8000/xiaozhi/v1/` |

并清理两个参数的 Redis 缓存：

```bash
docker exec companioncloud-redis redis-cli -a "$RP" --no-auth-warning \
  HDEL sys:params server.websocket server.websocket_public
```

### 5. 镜像重建注意事项

云端 `~/CompanionCloud` 源码目录是旧版本（曾导致 web 容器被降级，Java 应用因
`lastTestStatus` 字段不匹配启动失败）。重建 web 镜像前必须：

- 先把正确源码同步到云端；或
- 采用「基于现有镜像叠加 jar」的方式，避免 compose 触发 build

重建命令必须带 `--no-build`：

```bash
docker compose -f docker-compose.prod.yml --profile device-server \
  up -d --no-build --force-recreate companioncloud-web
```

## 验证

| 场景 | 预期 |
| --- | --- |
| 控制台模型测试 DeepSeek | success，读容器名地址 |
| OTA POST 返回设备配置 | `websocket.url` 为公网地址 |
| 测试页用 `http://134.175.170.137/xiaozhi/ota/` 拨号 | 已连接，WS 为 `ws://134.175.170.137/...` |
| 界面修改 `server.websocket_public` 为其他地址 | 设备侧跟随变化，模型测试不受影响 |
| 清空 `server.websocket_public` | 回退旧地址，不报错 |

## 回滚

保留当前镜像标签。回滚只需：

1. `server.websocket_public` 置空
2. 恢复 `server.websocket` 为公网地址（当前线上值）
3. 清缓存

代码层面可保留新逻辑不动，因为回退分支会生效。

## 状态

- [ ] 数据库迁移
- [ ] Java 改动 + 单元测试
- [ ] 本地验证
- [ ] 云端部署
- [ ] 云端 E2E 验证
