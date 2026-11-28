-- CompanionCloud M1: platform roles, tenant memberships, invitations, audit and deletion jobs.
-- Expand-only migration. Legacy sys_user.super_admin, tenant_id and tenant_role remain as projections.

CREATE TABLE IF NOT EXISTS `sys_platform_admin` (
    `id` BIGINT NOT NULL COMMENT '平台管理员记录ID',
    `user_id` BIGINT NOT NULL COMMENT '真人账号ID',
    `status` VARCHAR(20) NOT NULL DEFAULT 'active' COMMENT 'active/suspended',
    `granted_by` BIGINT DEFAULT NULL COMMENT '授予人',
    `granted_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '授予时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_platform_admin_user` (`user_id`),
    KEY `idx_platform_admin_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台超级管理员';

INSERT INTO `sys_platform_admin` (`id`, `user_id`, `status`, `granted_by`, `granted_at`, `updated_at`)
SELECT u.id, u.id, 'active', NULL, NOW(), NOW()
FROM `sys_user` u
WHERE u.super_admin = 1
ON DUPLICATE KEY UPDATE `status` = 'active', `updated_at` = NOW();

CREATE TABLE IF NOT EXISTS `sys_tenant_member` (
    `id` BIGINT NOT NULL COMMENT '成员关系ID',
    `tenant_id` VARCHAR(32) NOT NULL COMMENT '空间ID',
    `user_id` BIGINT NOT NULL COMMENT '真人账号ID',
    `role` VARCHAR(20) NOT NULL COMMENT 'owner/admin/member',
    `status` VARCHAR(20) NOT NULL DEFAULT 'active' COMMENT 'active/removed',
    `version` INT NOT NULL DEFAULT 1 COMMENT '权限版本',
    `joined_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
    `removed_at` DATETIME DEFAULT NULL COMMENT '移出时间',
    `removed_by` BIGINT DEFAULT NULL COMMENT '移出操作人',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `active_identity` VARCHAR(70) GENERATED ALWAYS AS (
        CASE WHEN `status` = 'active' THEN CONCAT(`tenant_id`, ':', `user_id`) ELSE NULL END
    ) STORED COMMENT '有效关系唯一标识',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_tenant_member_active` (`active_identity`),
    KEY `idx_tenant_member_user` (`user_id`, `status`),
    KEY `idx_tenant_member_tenant_role` (`tenant_id`, `status`, `role`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='空间成员关系';

CREATE TABLE IF NOT EXISTS `sys_tenant_invite` (
    `id` BIGINT NOT NULL COMMENT '邀请ID',
    `tenant_id` VARCHAR(32) NOT NULL COMMENT '空间ID',
    `invited_by` BIGINT DEFAULT NULL COMMENT '邀请人',
    `target_type` VARCHAR(20) NOT NULL DEFAULT 'username' COMMENT 'username/email/phone',
    `target` VARCHAR(128) NOT NULL COMMENT '规范化目标',
    `role` VARCHAR(20) NOT NULL COMMENT 'owner/admin/member',
    `token_hash` CHAR(64) NOT NULL COMMENT '一次性令牌SHA-256摘要',
    `status` VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT 'pending/accepted/expired/revoked',
    `expires_at` DATETIME NOT NULL COMMENT '过期时间',
    `accepted_at` DATETIME DEFAULT NULL COMMENT '接受时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_tenant_invite_token_hash` (`token_hash`),
    KEY `idx_tenant_invite_target` (`tenant_id`, `target_type`, `target`, `status`),
    KEY `idx_tenant_invite_expiry` (`status`, `expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='空间一次性邀请';

CREATE TABLE IF NOT EXISTS `sys_platform_audit` (
    `id` BIGINT NOT NULL COMMENT '审计ID',
    `actor_user_id` BIGINT DEFAULT NULL COMMENT '操作人账号ID',
    `actor_username` VARCHAR(64) DEFAULT NULL COMMENT '操作人用户名快照',
    `actor_platform_role` VARCHAR(32) DEFAULT NULL COMMENT '操作人平台角色',
    `tenant_id` VARCHAR(32) DEFAULT NULL COMMENT '目标空间ID',
    `tenant_name` VARCHAR(100) DEFAULT NULL COMMENT '目标空间名称快照',
    `action` VARCHAR(100) NOT NULL COMMENT '操作类型',
    `result` VARCHAR(20) NOT NULL COMMENT '结果',
    `request_id` VARCHAR(64) DEFAULT NULL COMMENT '请求标识',
    `request_method` VARCHAR(16) DEFAULT NULL COMMENT 'HTTP方法',
    `request_path` VARCHAR(512) DEFAULT NULL COMMENT '请求路径',
    `client_ip` VARCHAR(64) DEFAULT NULL COMMENT '客户端地址',
    `details_json` JSON DEFAULT NULL COMMENT '关键资源ID与数量，不含敏感内容',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (`id`),
    KEY `idx_platform_audit_tenant_time` (`tenant_id`, `created_at`),
    KEY `idx_platform_audit_actor_time` (`actor_user_id`, `created_at`),
    KEY `idx_platform_audit_action_time` (`action`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台与跨空间审计';

CREATE TABLE IF NOT EXISTS `sys_tenant_delete_job` (
    `id` BIGINT NOT NULL COMMENT '删除任务ID',
    `tenant_id` VARCHAR(32) NOT NULL COMMENT '目标空间ID',
    `status` VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT 'pending/running/retry/completed/failed',
    `current_step` VARCHAR(64) DEFAULT NULL COMMENT '当前清理步骤',
    `resource_counts` JSON DEFAULT NULL COMMENT '资源数量快照',
    `last_error` VARCHAR(1000) DEFAULT NULL COMMENT '最近错误',
    `retry_count` INT NOT NULL DEFAULT 0 COMMENT '重试次数',
    `next_retry_at` DATETIME DEFAULT NULL COMMENT '下次重试时间',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `active_tenant_id` VARCHAR(32) GENERATED ALWAYS AS (
        CASE WHEN `status` IN ('pending', 'running', 'retry') THEN `tenant_id` ELSE NULL END
    ) STORED COMMENT '有效删除任务唯一空间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_tenant_delete_active_job` (`active_tenant_id`),
    KEY `idx_tenant_delete_due` (`status`, `next_retry_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='空间删除异步任务';

CREATE TABLE IF NOT EXISTS `sys_tenant_delete_artifact` (
    `id` BIGINT NOT NULL COMMENT '资源定位快照ID',
    `job_id` BIGINT NOT NULL COMMENT '删除任务ID',
    `resource_type` VARCHAR(64) NOT NULL COMMENT '数据库表、文件、Redis、RAGFlow、声音供应商',
    `resource_id` VARCHAR(191) NOT NULL COMMENT '资源ID',
    `tenant_id` VARCHAR(32) NOT NULL COMMENT '空间ID',
    `locator` TEXT DEFAULT NULL COMMENT '不含敏感内容的定位信息',
    `status` VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT 'pending/deleted/skipped/failed',
    `attempts` INT NOT NULL DEFAULT 0 COMMENT '尝试次数',
    `last_error` VARCHAR(1000) DEFAULT NULL COMMENT '最近错误',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_delete_artifact` (`job_id`, `resource_type`, `resource_id`),
    KEY `idx_delete_artifact_status` (`job_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='删除资源定位快照';

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_tenant' AND COLUMN_NAME = 'owner_user_id');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_tenant` ADD COLUMN `owner_user_id` BIGINT DEFAULT NULL COMMENT ''唯一owner账号ID'' AFTER `code`',
    'SELECT ''sys_tenant.owner_user_id already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_tenant' AND COLUMN_NAME = 'delete_requested_at');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_tenant` ADD COLUMN `delete_requested_at` DATETIME DEFAULT NULL COMMENT ''删除申请时间'' AFTER `update_date`',
    'SELECT ''sys_tenant.delete_requested_at already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_tenant' AND COLUMN_NAME = 'delete_requested_by');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_tenant` ADD COLUMN `delete_requested_by` BIGINT DEFAULT NULL COMMENT ''删除申请人'' AFTER `delete_requested_at`',
    'SELECT ''sys_tenant.delete_requested_by already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_tenant' AND COLUMN_NAME = 'delete_approved_at');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_tenant` ADD COLUMN `delete_approved_at` DATETIME DEFAULT NULL COMMENT ''删除审批时间'' AFTER `delete_requested_by`',
    'SELECT ''sys_tenant.delete_approved_at already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_tenant' AND COLUMN_NAME = 'delete_approved_by');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_tenant` ADD COLUMN `delete_approved_by` BIGINT DEFAULT NULL COMMENT ''删除审批人'' AFTER `delete_approved_at`',
    'SELECT ''sys_tenant.delete_approved_by already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_tenant' AND COLUMN_NAME = 'delete_after');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_tenant` ADD COLUMN `delete_after` DATETIME DEFAULT NULL COMMENT ''冷静期结束时间'' AFTER `delete_approved_by`',
    'SELECT ''sys_tenant.delete_after already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_tenant' AND COLUMN_NAME = 'delete_completed_at');
SET @sql = IF(@col_exists = 0,
    'ALTER TABLE `sys_tenant` ADD COLUMN `delete_completed_at` DATETIME DEFAULT NULL COMMENT ''删除完成时间'' AFTER `delete_after`',
    'SELECT ''sys_tenant.delete_completed_at already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `sys_tenant` t
JOIN (
    SELECT tenant_id, MIN(id) AS owner_user_id
    FROM `sys_user`
    WHERE tenant_id IS NOT NULL AND tenant_role = 'owner'
    GROUP BY tenant_id
) legacy_owner ON legacy_owner.tenant_id = t.id
SET t.owner_user_id = legacy_owner.owner_user_id
WHERE t.owner_user_id IS NULL;

INSERT INTO `sys_tenant_member`
    (`id`, `tenant_id`, `user_id`, `role`, `status`, `version`, `joined_at`, `created_at`, `updated_at`)
SELECT
    (ABS(CRC32(CONCAT(u.tenant_id, ':', u.id))) * 100000 + u.id),
    u.tenant_id,
    u.id,
    CASE WHEN u.id = t.owner_user_id THEN 'owner'
         WHEN u.tenant_role IN ('admin', 'member') THEN u.tenant_role
         ELSE 'member' END,
    'active',
    1,
    COALESCE(u.create_date, NOW()),
    NOW(),
    NOW()
FROM `sys_user` u
JOIN `sys_tenant` t ON t.id = u.tenant_id
WHERE u.tenant_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM `sys_tenant_member` m
      WHERE m.tenant_id = u.tenant_id AND m.user_id = u.id AND m.status = 'active'
  );

SET @idx_exists = (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_tenant' AND INDEX_NAME = 'idx_sys_tenant_owner');
SET @sql = IF(@idx_exists = 0,
    'ALTER TABLE `sys_tenant` ADD INDEX `idx_sys_tenant_owner` (`owner_user_id`)',
    'SELECT ''idx_sys_tenant_owner already exists'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Public self-registration is permanently retired. Historical parameter rows remain harmless
-- in older binaries only until this migration is applied; no application code reads this flag.
DELETE FROM `sys_params` WHERE `param_code` = 'server.allow_user_register';
