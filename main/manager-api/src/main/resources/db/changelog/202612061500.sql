-- Persist the latest model connectivity test status for the model list LED.
ALTER TABLE `ai_model_config`
    ADD COLUMN `last_test_status` VARCHAR(16) NOT NULL DEFAULT 'none'
        COMMENT 'Latest connectivity test status: none/pass/fail',
    ADD COLUMN `last_test_time` DATETIME NULL
        COMMENT 'Latest connectivity test time';
