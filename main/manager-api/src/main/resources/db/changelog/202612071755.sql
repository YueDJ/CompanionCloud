-- 为全新部署播种服务端节点地址。
--
-- 背景：202504251422.sql 把 server.websocket 初始化为字符串 'null'，导致
-- 新部署开箱即用时，智控台的模型「测试」与设备 OTA 都不可用，且只报
-- 「无法连接服务端节点」，很难定位。此处的默认值取自 docker-compose
-- 多容器拓扑：容器名 + xiaozhi-server 在容器内真实监听的 8000 端口。
--
-- 只处理「未配置」的情况，绝不覆盖任何已填写的值，原因是该参数对不同
-- 部署拓扑要求不同：
--   · 多容器（docker-compose.companioncloud.yml）→ ws://companioncloud-server:8000/...
--   · 单容器 all-in-one                        → ws://127.0.0.1:8000/...
-- 因此不能按「是否包含 127.0.0.1」去自动纠正，否则会误伤单容器部署。
-- 各场景的正确取值见 DEVICE-SERVER-DEPLOY.md 第 3 节。
UPDATE `sys_params`
SET `param_value` = 'ws://companioncloud-server:8000/xiaozhi/v1/'
WHERE `param_code` = 'server.websocket'
  AND (`param_value` IS NULL OR `param_value` IN ('null', ''));
