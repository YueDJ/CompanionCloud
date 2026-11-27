-- Phase 1: business tenant foundation.
-- Existing users are migrated into personal tenants to preserve their previous isolation.

CREATE TABLE IF NOT EXISTS `sys_tenant` (
    `id` VARCHAR(32) NOT NULL COMMENT '租户ID',
    `name` VARCHAR(100) NOT NULL COMMENT '租户名称',
    `code` VARCHAR(64) NOT NULL COMMENT '租户编码',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0停用 1正常',
    `max_devices` INT NOT NULL DEFAULT 100 COMMENT '设备数量上限',
    `max_agents` INT NOT NULL DEFAULT 100 COMMENT '角色数量上限',
    `creator` VARCHAR(32) DEFAULT NULL COMMENT '创建者',
    `create_date` DATETIME DEFAULT NULL COMMENT '创建时间',
    `updater` VARCHAR(32) DEFAULT NULL COMMENT '更新者',
    `update_date` DATETIME DEFAULT NULL COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_tenant_code` (`code`),
    KEY `idx_sys_tenant_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='业务租户';

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_user` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `status`',
    'SELECT ''sys_user.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'tenant_role');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_user` ADD COLUMN `tenant_role` VARCHAR(20) NOT NULL DEFAULT ''member'' COMMENT ''租户内角色'' AFTER `tenant_id`',
    'SELECT ''sys_user.tenant_role already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Stable personal tenant IDs based on user IDs.
INSERT INTO `sys_tenant` (`id`, `name`, `code`, `status`, `max_devices`, `max_agents`,
                          `creator`, `create_date`, `updater`, `update_date`)
SELECT UPPER(SUBSTRING(MD5(CONCAT('companion-cloud-tenant:', u.id)), 1, 32)),
       CONCAT(COALESCE(u.username, '用户'), '的空间'),
       CONCAT('personal-', u.id),
       1, 100, 100, CAST(u.id AS CHAR), NOW(), CAST(u.id AS CHAR), NOW()
FROM `sys_user` u
WHERE u.tenant_id IS NULL
ON DUPLICATE KEY UPDATE `code` = VALUES(`code`);

UPDATE `sys_user` u
SET u.tenant_id = UPPER(SUBSTRING(MD5(CONCAT('companion-cloud-tenant:', u.id)), 1, 32))
WHERE u.tenant_id IS NULL;

UPDATE `sys_user`
SET tenant_role = 'owner'
WHERE tenant_role IS NULL OR tenant_role = '';

-- Agent owned resources.
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `user_id`',
    'SELECT ''ai_agent.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_agent` a
JOIN `sys_user` u ON u.id = a.user_id
SET a.tenant_id = u.tenant_id
WHERE a.tenant_id IS NULL;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent' AND INDEX_NAME = 'idx_ai_agent_tenant_user');
SET @sql = IF(@idx_exists = 0,
    'ALTER TABLE `ai_agent` ADD INDEX `idx_ai_agent_tenant_user` (`tenant_id`, `user_id`)',
    'SELECT ''idx_ai_agent_tenant_user already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Device owned resources.
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_device' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_device` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `user_id`',
    'SELECT ''ai_device.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_device` d
JOIN `sys_user` u ON u.id = d.user_id
SET d.tenant_id = u.tenant_id
WHERE d.tenant_id IS NULL;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_device' AND INDEX_NAME = 'idx_ai_device_tenant_agent');
SET @sql = IF(@idx_exists = 0,
    'ALTER TABLE `ai_device` ADD INDEX `idx_ai_device_tenant_agent` (`tenant_id`, `agent_id`)',
    'SELECT ''idx_ai_device_tenant_agent already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- RAGFlow's tenant id is separate from the business tenant id.
SET @legacy_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_rag_dataset' AND COLUMN_NAME = 'tenant_id');
SET @ragflow_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_rag_dataset' AND COLUMN_NAME = 'ragflow_tenant_id');
SET @sql = IF(@legacy_exists = 1 AND @ragflow_exists = 0,
    'ALTER TABLE `ai_rag_dataset` CHANGE COLUMN `tenant_id` `ragflow_tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''RAGFlow租户ID''',
    'SELECT ''ai_rag_dataset legacy tenant column already migrated'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ragflow_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_rag_dataset' AND COLUMN_NAME = 'ragflow_tenant_id');
SET @legacy_after_rename = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_rag_dataset' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@ragflow_exists = 1 AND @legacy_after_rename = 1,
    'UPDATE `ai_rag_dataset` SET `ragflow_tenant_id` = `tenant_id` WHERE (`ragflow_tenant_id` IS NULL OR `ragflow_tenant_id` = '''') AND `tenant_id` IS NOT NULL',
    'SELECT ''ai_rag_dataset legacy tenant column does not need copying'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_rag_dataset' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_rag_dataset` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属业务租户ID'' AFTER `rag_model_id`',
    'SELECT ''ai_rag_dataset.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_rag_dataset` d
JOIN `sys_user` u ON u.id = d.creator
SET d.tenant_id = u.tenant_id
WHERE d.tenant_id IS NULL;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_rag_dataset' AND INDEX_NAME = 'idx_ai_rag_dataset_tenant_status');
SET @sql = IF(@idx_exists = 0,
    'ALTER TABLE `ai_rag_dataset` ADD INDEX `idx_ai_rag_dataset_tenant_status` (`tenant_id`, `status`)',
    'SELECT ''idx_ai_rag_dataset_tenant_status already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_rag_knowledge_document' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_rag_knowledge_document` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属业务租户ID'' AFTER `dataset_id`',
    'SELECT ''ai_rag_knowledge_document.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_rag_knowledge_document` doc
JOIN `ai_rag_dataset` d ON d.dataset_id = doc.dataset_id
SET doc.tenant_id = d.tenant_id
WHERE doc.tenant_id IS NULL;

-- Tenant-owned cloned voices.
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_voice_clone' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_voice_clone` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `user_id`',
    'SELECT ''ai_voice_clone.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_voice_clone` v
JOIN `sys_user` u ON u.id = v.user_id
SET v.tenant_id = u.tenant_id
WHERE v.tenant_id IS NULL;

-- Voiceprints inherit tenant from their Agent.
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_voice_print' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_voice_print` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `agent_id`',
    'SELECT ''ai_agent_voice_print.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_agent_voice_print` vp
JOIN `ai_agent` a ON a.id = vp.agent_id
SET vp.tenant_id = a.tenant_id
WHERE vp.tenant_id IS NULL;

-- Chat history and audio are tenant-owned to make audit and deletion safe.
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_chat_history' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_chat_history` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `agent_id`',
    'SELECT ''ai_agent_chat_history.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_agent_chat_history` h
JOIN `ai_agent` a ON a.id = h.agent_id
SET h.tenant_id = a.tenant_id
WHERE h.tenant_id IS NULL;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_chat_audio' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_chat_audio` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `id`',
    'SELECT ''ai_agent_chat_audio.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_agent_chat_audio` audio
JOIN `ai_agent_chat_history` h ON h.audio_id = audio.id
SET audio.tenant_id = h.tenant_id
WHERE audio.tenant_id IS NULL;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_chat_title' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_chat_title` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `session_id`',
    'SELECT ''ai_agent_chat_title.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_agent_chat_title` title
JOIN (
    SELECT session_id, MAX(tenant_id) AS tenant_id
    FROM `ai_agent_chat_history`
    WHERE tenant_id IS NOT NULL
    GROUP BY session_id
) history_tenant ON history_tenant.session_id = title.session_id
SET title.tenant_id = history_tenant.tenant_id
WHERE title.tenant_id IS NULL;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_correct_word_file' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_correct_word_file` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `content`',
    'SELECT ''ai_agent_correct_word_file.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_agent_correct_word_file` word_file
JOIN `sys_user` u ON u.id = word_file.creator
SET word_file.tenant_id = u.tenant_id
WHERE word_file.tenant_id IS NULL;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_correct_word_item' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_correct_word_item` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `file_id`',
    'SELECT ''ai_agent_correct_word_item.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_agent_correct_word_item` item
JOIN `ai_agent_correct_word_file` word_file ON word_file.id = item.file_id
SET item.tenant_id = word_file.tenant_id
WHERE item.tenant_id IS NULL;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_correct_word_mapping' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_correct_word_mapping` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `file_id`',
    'SELECT ''ai_agent_correct_word_mapping.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_agent_correct_word_mapping` mapping
JOIN `ai_agent` a ON a.id = mapping.agent_id
SET mapping.tenant_id = a.tenant_id
WHERE mapping.tenant_id IS NULL;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_device_address_book' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_device_address_book` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `has_permission`',
    'SELECT ''ai_device_address_book.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `ai_device_address_book` address_book
JOIN `ai_device` d ON d.mac_address = address_book.mac_address
SET address_book.tenant_id = d.tenant_id
WHERE address_book.tenant_id IS NULL;

-- Tags were historically global. Create one tag copy per tenant that actually used it,
-- then repoint the historical Agent-tag relations to the tenant-owned copy.
SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_tag' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_tag` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `deleted`',
    'SELECT ''ai_agent_tag.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_tag_relation' AND COLUMN_NAME = 'tenant_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `ai_agent_tag_relation` ADD COLUMN `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT ''所属租户ID'' AFTER `tag_id`',
    'SELECT ''ai_agent_tag_relation.tenant_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_tag' AND INDEX_NAME = 'uk_tag_name');
SET @sql = IF(@idx_exists = 1,
    'ALTER TABLE `ai_agent_tag` DROP INDEX `uk_tag_name`',
    'SELECT ''uk_tag_name already removed'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

DROP TEMPORARY TABLE IF EXISTS `tmp_agent_tag_tenant_migration`;
CREATE TEMPORARY TABLE `tmp_agent_tag_tenant_migration` (
    `new_tag_id` VARCHAR(32) NOT NULL,
    `old_tag_id` VARCHAR(32) NOT NULL,
    `tenant_id` VARCHAR(32) NOT NULL,
    PRIMARY KEY (`new_tag_id`),
    KEY `idx_old_tag_tenant` (`old_tag_id`, `tenant_id`)
);

INSERT INTO `tmp_agent_tag_tenant_migration` (`new_tag_id`, `old_tag_id`, `tenant_id`)
SELECT UPPER(SUBSTRING(MD5(CONCAT('companion-cloud-tag:', t.id, ':', a.tenant_id)), 1, 32)),
       t.id,
       a.tenant_id
FROM `ai_agent_tag` t
JOIN `ai_agent_tag_relation` r ON r.tag_id = t.id
JOIN `ai_agent` a ON a.id = r.agent_id
WHERE a.tenant_id IS NOT NULL
GROUP BY t.id, a.tenant_id;

INSERT INTO `ai_agent_tag`
    (`id`, `tag_name`, `sort`, `creator`, `created_at`, `updater`, `updated_at`, `deleted`, `tenant_id`)
SELECT m.new_tag_id, t.tag_name, t.sort, t.creator, t.created_at, t.updater, t.updated_at,
       t.deleted, m.tenant_id
FROM `tmp_agent_tag_tenant_migration` m
JOIN `ai_agent_tag` t ON t.id = m.old_tag_id
ON DUPLICATE KEY UPDATE
    `tag_name` = VALUES(`tag_name`),
    `deleted` = VALUES(`deleted`),
    `tenant_id` = VALUES(`tenant_id`);

UPDATE `ai_agent_tag_relation` r
JOIN `tmp_agent_tag_tenant_migration` m
  ON m.old_tag_id = r.tag_id
JOIN `ai_agent` a
  ON a.id = r.agent_id
 AND a.tenant_id = m.tenant_id
SET r.tag_id = m.new_tag_id,
    r.tenant_id = m.tenant_id;

UPDATE `ai_agent_tag_relation` r
JOIN `ai_agent` a ON a.id = r.agent_id
SET r.tenant_id = a.tenant_id
WHERE r.tenant_id IS NULL;

UPDATE `ai_agent_tag` t
JOIN `sys_user` u ON u.id = t.creator
LEFT JOIN `tmp_agent_tag_tenant_migration` m ON m.old_tag_id = t.id
SET t.tenant_id = u.tenant_id
WHERE t.tenant_id IS NULL
  AND m.old_tag_id IS NULL;

DROP TEMPORARY TABLE IF EXISTS `tmp_agent_tag_tenant_migration`;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_tag' AND INDEX_NAME = 'idx_ai_agent_tag_tenant');
SET @sql = IF(@idx_exists = 0,
    'ALTER TABLE `ai_agent_tag` ADD INDEX `idx_ai_agent_tag_tenant` (`tenant_id`, `deleted`)',
    'SELECT ''idx_ai_agent_tag_tenant already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_tag' AND INDEX_NAME = 'uk_ai_agent_tag_tenant_name');
SET @sql = IF(@idx_exists = 0,
    'ALTER TABLE `ai_agent_tag` ADD UNIQUE INDEX `uk_ai_agent_tag_tenant_name` (`tenant_id`, `tag_name`)',
    'SELECT ''uk_ai_agent_tag_tenant_name already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ai_agent_tag_relation' AND INDEX_NAME = 'idx_ai_agent_tag_relation_tenant');
SET @sql = IF(@idx_exists = 0,
    'ALTER TABLE `ai_agent_tag_relation` ADD INDEX `idx_ai_agent_tag_relation_tenant` (`tenant_id`, `agent_id`)',
    'SELECT ''idx_ai_agent_tag_relation_tenant already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
