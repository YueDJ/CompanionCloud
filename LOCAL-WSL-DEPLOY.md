# CompanionCloud 本地 WSL 部署

这套配置用于在 WSL Docker 中运行第一阶段控制台、Manager API、MySQL 和 Redis。
它只开放控制台端口和本机数据库调试端口，不依赖小智云端服务。

## 当前访问地址

- 控制台：<http://127.0.0.1:18002/>
- Manager API：<http://127.0.0.1:18002/xiaozhi/>
- MySQL：`127.0.0.1:13306`

首次注册的账号会自动成为超级管理员，并创建一个属于该账号的个人租户。

## 启动

在 WSL 中执行：

```bash
cd /mnt/c/Users/YDJ/Desktop/CompanionCloud
docker compose -f docker-compose.companioncloud.yml up -d
docker compose -f docker-compose.companioncloud.yml ps
```

如果 OpenAPI 暂时返回 `502`，通常表示 Java 管理端还在启动。可查看日志：

```bash
docker logs -f companioncloud-web
```

看到 `Started AdminApplication` 后即可访问控制台。

## 停止与再次启动

```bash
docker compose -f docker-compose.companioncloud.yml stop
docker compose -f docker-compose.companioncloud.yml start
```

## 查看日志

```bash
docker logs -f companioncloud-web
docker logs -f companioncloud-db
docker logs -f companioncloud-redis
```

## 数据存储

数据保存在 WSL Docker 命名卷中，不位于 Windows 的 `data/` 目录：

- `companioncloud-mysql-data`
- `companioncloud-redis-data`
- `companioncloud-app-data`

上传文件保存在仓库的 `uploadfile/` 目录。

本机开发数据库参数：

```text
用户：root
密码：companioncloud123
数据库：xiaozhi_esp32_server
端口：13306
```

## 重置本地数据

以下命令会永久删除本地账号、角色、设备、知识库和聊天数据，仅在确定需要重新开始时执行：

```bash
cd /mnt/c/Users/YDJ/Desktop/CompanionCloud
docker compose -f docker-compose.companioncloud.yml down
docker volume rm companioncloud-mysql-data companioncloud-redis-data companioncloud-app-data
docker compose -f docker-compose.companioncloud.yml up -d
```

## WSL 运行要求

当前环境使用 WSL 内的 Docker。WSL 在没有活动终端或客户端时可能自动关机，
这会导致控制台暂时无法访问。实际使用时请保留一个 WSL 终端，或先执行一次
`wsl.exe -d Ubuntu` 再启动浏览器。
