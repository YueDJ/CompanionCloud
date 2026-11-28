-- Separate platform-only model services from choices that are safe to expose
-- to space users. Only currently enabled defaults are seeded, with neutral
-- product labels; platform administrators explicitly publish additional models.

ALTER TABLE `ai_model_config`
    ADD COLUMN `space_available` TINYINT NOT NULL DEFAULT 0
        COMMENT 'Whether the model can be selected by space users',
    ADD COLUMN `space_display_name` VARCHAR(100) NULL
        COMMENT 'User-facing label shown in the space model catalog';

UPDATE `ai_model_config`
SET `space_available` = 1,
    `space_display_name` = CASE LOWER(`model_type`)
        WHEN 'llm' THEN '标准对话'
        WHEN 'vllm' THEN '视觉理解'
        WHEN 'tts' THEN '标准声音'
        WHEN 'memory' THEN '标准记忆'
        ELSE `model_name`
    END
WHERE `is_enabled` = 1
  AND `is_default` = 1
  AND LOWER(`model_type`) IN ('llm', 'vllm', 'tts', 'memory');
