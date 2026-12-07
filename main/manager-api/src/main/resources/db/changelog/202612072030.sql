-- 新增「讯飞语音听写(流式版)」ASR 模型。
--
-- 与 ASR_XunfeiStream 是两条不同的讯飞产品线，授权互不相通：
--   ASR_XunfeiStream  -> xunfei_stream  -> wss://iat.cn-huabei-1.xf-yun.com/v1
--                        （语音听写大模型 V2.0，domain=slm / spark_asr_v2）
--   ASR_XunfeiIat     -> xunfei_iat     -> wss://iat-api.xfyun.cn/v2/iat
--                        （语音听写(流式版)，domain=iat）
-- 讯飞账号通常默认开通的是后者（每日另有免费额度），只配前者会得到 11201 licc failed。
--
-- 采用「不存在才插入」而非 delete+insert：迁移以后被重复执行时，
-- 不会覆盖用户已经填好的 app_id / api_key / api_secret。

INSERT INTO `ai_model_provider`
  (`id`, `model_type`, `provider_code`, `name`, `fields`, `sort`, `creator`, `create_date`, `updater`, `update_date`)
SELECT 'SYSTEM_ASR_XunfeiIat', 'ASR', 'xunfei_iat', '讯飞语音听写(流式版)',
       '[{"key":"app_id","label":"应用ID","type":"string"},{"key":"api_key","label":"API_KEY","type":"password"},{"key":"api_secret","label":"API_SECRET","type":"password"},{"key":"domain","label":"识别领域","type":"string"},{"key":"language","label":"识别语言","type":"string"},{"key":"accent","label":"方言","type":"string"},{"key":"dwa","label":"动态修正","type":"string"},{"key":"vad_eos","label":"静音断句(ms)","type":"string"},{"key":"output_dir","label":"输出目录","type":"string"}]',
       22, 1, NOW(), 1, NOW()
WHERE NOT EXISTS (SELECT 1 FROM `ai_model_provider` WHERE `id` = 'SYSTEM_ASR_XunfeiIat');

INSERT INTO `ai_model_config`
  (`id`, `model_type`, `model_code`, `model_name`, `is_default`, `is_enabled`,
   `config_json`, `doc_link`, `remark`, `sort`)
SELECT 'ASR_XunfeiIat', 'ASR', 'XunfeiIat', '讯飞语音听写(流式版)', 0, 1,
       '{"type": "xunfei_iat", "app_id": "", "api_key": "", "api_secret": "", "domain": "iat", "language": "zh_cn", "accent": "mandarin", "dwa": "wpgs", "vad_eos": "10000", "output_dir": "tmp/"}',
       'https://xfyun.cn/doc/asr/voicedictation/API.html',
       '讯飞「语音听写(流式版)」WebAPI，端点 wss://iat-api.xfyun.cn/v2/iat，domain 固定为 iat。\n1. 登录 https://console.xfyun.cn/ 找到对应应用\n2. 在「语音听写(流式版)」服务页获取 AppID、APIKey、APISecret\n3. 注意：它与「语音听写大模型(中英)V2.0」是两个独立产品，授权互不相通\n4. dwa 填 wpgs 开启动态修正；留空则只返回整句最终结果',
       22
WHERE NOT EXISTS (SELECT 1 FROM `ai_model_config` WHERE `id` = 'ASR_XunfeiIat');
