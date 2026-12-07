# 部署说明（源码包）

版本：2026-12-07 的 `main`，含 `b5333e61 fix(模型测试): 修复内置示例音频为空与上传音频未真正送达`

这就是仓库 `main` 分支该提交的完整源码，没有任何"补丁"或预编译产物。服务器上构建出来的东西
与仓库代码完全一致，不存在两套代码。

## 目录与用途

| 路径 | 说明 |
|---|---|
| `docker-compose.companioncloud.yml` | 唯一编排文件：web（前端+API）、db、redis，`device-server` 用 profile 单独起 |
| `Dockerfile-web` | 多阶段构建：node 编前端 → maven 编后端 → nginx+JRE 运行镜像 |
| `Dockerfile-server` / `Dockerfile-server-base` | 设备服务端（xiaozhi-server，Python）运行镜像 |
| `main/manager-web/` | 前端源码 |
| `main/manager-api/` | 后端源码（Spring Boot） |
| `main/xiaozhi-server/` | 设备服务端源码，**本次 ASR 修复在这里**，含 `config/assets/asr_test.wav` |
| `docs/docker/nginx.conf`、`docs/docker/start.sh` | web 镜像内使用的 nginx 配置与启动脚本 |

`main/digital-human/`、`design/`、`docs/images/` 只在本地调试/文档里用得到，compose 部署不需要，
嫌包大可以先删掉再上传，不影响构建。

## 部署

前置：服务器已装 Docker 与 Docker Compose 插件。

```bash
# 1. 上传并解压
unzip companioncloud-src-20261207.zip -d /opt
cd /opt/companioncloud

# 2. 起控制台（前端 + API + MySQL + Redis）
docker compose -f docker-compose.companioncloud.yml up -d --build

# 3. 看是否起来
docker compose -f docker-compose.companioncloud.yml logs -f companioncloud-web
```

访问 `http://<服务器IP>:18002`，首个注册账号会成为超级管理员（也可用环境变量
`COMPANION_BOOTSTRAP_*` 预置，见 compose 文件）。数据库表由后端 Liquibase 首次启动自动创建。

设备服务端（需要连真实设备或跑模型测试时才起）：

```bash
# 先准备配置（一次性）
mkdir -p main/xiaozhi-server/data
cp main/xiaozhi-server/config_from_api.yaml main/xiaozhi-server/data/.config.yaml
# 编辑 data/.config.yaml：填 server.secret、manager-api.url、server.vision_explain
# 详细步骤见 DEVICE-SERVER-DEPLOY.md

docker compose -f docker-compose.companioncloud.yml --profile device-server up -d --build
```

### 首次构建要拉的东西（心里有个数）

| 镜像 / 依赖 | 用途 | 体积 |
|---|---|---|
| `node:22-alpine` | 编前端 | ~200 MB |
| `maven:3.9.4-eclipse-temurin-21` | 编后端 | ~500 MB |
| `bellsoft/liberica-runtime-container:jre-21-glibc` | web 运行 | ~200 MB |
| `mysql:8.4`、`redis:7.4-alpine` | 依赖服务 | ~1.2 GB |
| `ghcr.io/xinnan-tech/xiaozhi-esp32-server:server-base` | **设备服务端基础镜像（Python 依赖都在里面）** | ~10.8 GB |

前四个只在 `--build` 时需要；最后一个只有起 `device-server` 才需要。如果服务器上已经有
`companioncloud-server:local` 这个镜像，说明基础镜像已经在了，重建只是把源码复制进镜像，很快。
反过来说，如果那台机器从来没构建过设备服务端，第一次要拉 10.8 GB —— 这也是我之前想用"补丁"
绕开的东西，但绕开的代价是代码不同步，不值得。

## 更新

源码包更新就是替换源码后重建，没有额外步骤：

```bash
# 方式 A：服务器上有 git 仓库
git pull && docker compose -f docker-compose.companioncloud.yml up -d --build

# 方式 B：重新上传新源码包覆盖目录
docker compose -f docker-compose.companioncloud.yml up -d --build
```

数据在 Docker 卷里（`companioncloud-mysql-data` / `companioncloud-redis-data` / `companioncloud-app-data`），
重建容器不影响；别执行 `down -v` 就行。

## 本次修复怎么验

「模型服务」→ 任一 ASR 模型 →「测试」：

1. 选内置示例音频，应看到提示「示例内容：「不好意思，我现在有点事情要忙」，约 4 秒」，
   结果里带 `（内置示例音频 4.1 秒 / 129 KB）`；
2. 上传一个 Windows 录音的 `.m4a`，卡片应立刻显示
   `4.1 秒 · 原始 512 KB → 发送 129 KB（16kHz 单声道 PCM）`，可试听；
   结果里带 `（上传音频 4.1 秒 / 129 KB）`。

如果第 2 步卡片能出现"已就绪"，但结果里没有音频信息，说明 `device-server` 还是旧代码
（镜像没重建），重新 `--profile device-server up -d --build` 即可。

## 一点说明

- `.env` 没有打进包（仓库里本就不跟踪）。compose 里用到的 `COMPANION_BOOTSTRAP_*` 都有默认值，
  不建 `.env` 也能跑；要改端口/密码直接编辑 `docker-compose.companioncloud.yml`。
- 上传的文件落在 `./uploadfile`，跟当前目录走。
- 数据库端口只绑 `127.0.0.1:13306`，外部连不上；排查时用 SSH 隧道。
- 仓库里有部分文件是以 CRLF 提交的（Windows 历史原因），本包原样保留，没有擅自改换行。
  YAML / Dockerfile / Python 不受影响；只有在 Linux 上直接执行 `./docker-setup.sh` 这类脚本时
  可能报 `bad interpreter`，先 `sed -i 's/\r$//' docker-setup.sh` 即可。用 `docker compose`
  按上面步骤部署不依赖这些脚本。
