# CompanionCloud 租户管理部署与回滚

## 受控初始化首个平台超级管理员

首次部署只使用一次应用启动钩子，不通过 HTTP 创建管理员。密码通过环境变量提供，避免出现在进程命令行中：

```bash
export COMPANION_BOOTSTRAP_ENABLED=true
export COMPANION_BOOTSTRAP_USERNAME=platform-admin
export COMPANION_BOOTSTRAP_PASSWORD='Use-A-Strong-Password1'
java -jar manager-api.jar
```

确认 `sys_platform_admin` 中存在 `active` 记录后，将 `COMPANION_BOOTSTRAP_ENABLED` 恢复为 `false`。重复执行时用户名和密码必须匹配已有账号，不能利用该钩子重置密码。

## 迁移

本次只新增 changeset：`202611281150` 用于 MySQL 8.4 collation 兼容桥接，`202611281300` 用于租户管理 expand。先备份或使用目标库快照，再启动兼容版本，由 Liquibase 自动执行：

```bash
# 在 WSL 中执行
cd main/manager-api
mvn -B test -DskipTests=false
java -jar target/xiaozhi-esp32-api.jar
```

上线后执行 `scripts/tenant-integrity-audit.sql`：异常聚合 query 必须返回空结果，固定表统计的 `null_tenant_rows` 必须全部为 0。`sys_user.super_admin`、`tenant_id`、`tenant_role` 暂时保留为旧二进制兼容投影，但运行时授权只读取 `sys_platform_admin`、`sys_tenant_member` 和 `sys_tenant.owner_user_id`。

已在 WSL 的 MySQL 8.4 空库验证全部 116 个 changeset，最新记录为 `202611281300`。目标生产库快照必须另行执行并审计，不能以空库结果替代。

## 空间进入与 scope

- 普通成员：`POST /auth/tenants/{tenantId}/select`，scope 类型为 `member_scope`。
- 平台管理员：`POST /platform/tenants/{tenantId}/enter`，scope 类型为 `platform_scope`。
- 客户端只保存并回传 `X-Tenant-Scope` 的不可预测 scope ID。
- 默认有效期 45 分钟，可通过 `companion.tenant.scope-minutes` 配置为 30–60 分钟。
- 退出调用 `POST /auth/tenant-scope/logout`。角色变化、成员移出、账号停用或空间停用会使相关 scope 失效。

## 删除与重试

owner 申请删除后默认进入 7 天冷静期。平台可审批立即开始。后台任务先持久化 `sys_tenant_delete_artifact`，再依次清理 RAGFlow、声音供应商、文件、Redis 和数据库。远端失败时任务进入 `retry`，本地映射保留，最多重试 5 次。

声音供应商当前没有删除 API 适配器。存在外部克隆声音时，任务会明确失败并保留供应商声音 ID，不会提前删除 `ai_voice_clone`。需要先实现供应商删除接口及凭证配置，再人工重试。

## 回滚边界

1. 仅执行 schema expand、尚未产生多管理员或多空间数据时，可以回滚到旧应用；新增表可以保留。
2. 已启用多管理员或多空间后，不支持直接降级旧二进制。应部署新版本前向修复，或执行经过校验的兼容投影脚本。
3. 删除任务一旦进入 `running` 或已经清理外部资源，不能通过应用回滚恢复；必须依据 artifact 快照和供应商侧记录人工核对。
4. 不得重新开放 `/user/register`。回滚邀请启用应通过关闭 invite 创建入口完成，而不是恢复公众注册。

## 尚需真实环境验收

- 真实目标数据库快照上的 Liquibase 迁移、历史 owner/成员回填和数据完整性审计。
- 目标快照上的并发最后管理员保护演练。
- 在目标 Redis 拓扑上的 scope 失效和目标成员移出演练。
- 声音供应商、RAGFlow、对象存储的删除适配器。
- OTA、WebSocket、MQTT+UDP 和实体设备联调。

## 发布前自动化验收

| 检查项 | 2026-11-28 结果 | 发布前要求 |
| --- | --- | --- |
| 后端完整 Maven 回归 | 235 tests，0 failures/errors/skips | 在候选提交上重跑 |
| MySQL 8.4 / Redis 7.4 连接 | WSL Docker 测试通过 | 对目标版本拓扑复测 |
| 管理端契约与 Vitest | 13 + 70 tests，全部通过 | 重跑并确认 0 failure |
| 管理端生产构建 | 成功，保留既有样式与体积警告 | 重新构建并归档产物 |
| 移动端快照与类型检查 | 20 tests 通过，`vue-tsc` 通过 | 重跑 |
| 移动端 H5 构建 | 成功 | 重新构建并归档产物 |
| Liquibase 空库 | 116 changesets 成功 | 记录候选版本执行时间 |
| 完整性审计脚本 | 在 MySQL 8.4 执行成功 | 对目标快照执行并人工复核 |

发布阻断项：

- 任一台目标 MySQL 的 Liquibase 或完整性审计失败。
- 目标 Redis 上发现 scope 失效不能限制到目标空间或其他空间被误伤。
- RAGFlow、声音供应商或文件清理失败却提前删除了可重试定位记录。
- 平台管理员在无 scope 时可调用普通内容接口，或普通成员能管理成员。
- 回滚目标版本时重新开放公众注册。
