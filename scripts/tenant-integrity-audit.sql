-- CompanionCloud tenant integrity audit. Run on a read-only target snapshot.
-- Fixed table-count queries must all report zero; every anomaly query must return no rows.

-- 0 or 1 active owner per tenant, and owner_user_id must agree with the active owner row.
SELECT t.id AS tenant_id, t.owner_user_id, COUNT(m.id) AS active_owner_count
FROM sys_tenant t
LEFT JOIN sys_tenant_member m
  ON m.tenant_id = t.id AND m.status = 'active' AND m.role = 'owner'
WHERE t.status <> 4
GROUP BY t.id, t.owner_user_id
HAVING COUNT(m.id) <> 1
    OR MAX(m.user_id) <> t.owner_user_id
    OR t.owner_user_id IS NULL;

-- Active memberships and pending invitations must point to an existing tenant/user.
SELECT m.id, m.tenant_id, m.user_id
FROM sys_tenant_member m
LEFT JOIN sys_tenant t ON t.id = m.tenant_id
LEFT JOIN sys_user u ON u.id = m.user_id
WHERE m.status = 'active' AND (t.id IS NULL OR u.id IS NULL);

SELECT i.id, i.tenant_id, i.target
FROM sys_tenant_invite i
LEFT JOIN sys_tenant t ON t.id = i.tenant_id
WHERE i.status = 'pending' AND t.id IS NULL;

-- Domain resources must never lose tenant attribution.
SELECT 'ai_agent' AS table_name, COUNT(*) AS null_tenant_rows
FROM ai_agent WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_device', COUNT(*) FROM ai_device WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_chat_history', COUNT(*) FROM ai_agent_chat_history WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_chat_audio', COUNT(*) FROM ai_agent_chat_audio WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_chat_title', COUNT(*) FROM ai_agent_chat_title WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_voice_print', COUNT(*) FROM ai_agent_voice_print WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_tag', COUNT(*) FROM ai_agent_tag WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_tag_relation', COUNT(*) FROM ai_agent_tag_relation WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_correct_word_file', COUNT(*) FROM ai_agent_correct_word_file WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_correct_word_item', COUNT(*) FROM ai_agent_correct_word_item WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_agent_correct_word_mapping', COUNT(*) FROM ai_agent_correct_word_mapping WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_device_address_book', COUNT(*) FROM ai_device_address_book WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_rag_dataset', COUNT(*) FROM ai_rag_dataset WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_rag_knowledge_document', COUNT(*) FROM ai_rag_knowledge_document WHERE tenant_id IS NULL
UNION ALL SELECT 'ai_voice_clone', COUNT(*) FROM ai_voice_clone WHERE tenant_id IS NULL;

-- RAGFlow identity is external and must not be compared with business tenant_id.
SELECT id, tenant_id, ragflow_tenant_id
FROM ai_rag_dataset
WHERE tenant_id = ragflow_tenant_id AND ragflow_tenant_id IS NOT NULL;

-- Agent-scoped child rows without a tenant-owned Agent are orphans.
SELECT CONVERT('ai_agent_plugin_mapping' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS table_name, p.id
FROM ai_agent_plugin_mapping p
LEFT JOIN ai_agent a ON a.id = p.agent_id COLLATE utf8mb4_unicode_ci
WHERE a.id IS NULL
UNION ALL
SELECT CONVERT('ai_agent_context_provider' USING utf8mb4) COLLATE utf8mb4_unicode_ci, c.id
FROM ai_agent_context_provider c
LEFT JOIN ai_agent a ON a.id = c.agent_id COLLATE utf8mb4_unicode_ci
WHERE a.id IS NULL
UNION ALL
SELECT CONVERT('ai_agent_snapshot' USING utf8mb4) COLLATE utf8mb4_unicode_ci, s.id
FROM ai_agent_snapshot s
LEFT JOIN ai_agent a ON a.id = s.agent_id COLLATE utf8mb4_unicode_ci
WHERE a.id IS NULL;

-- No deletion task may report completed while a tenant-owned database row remains.
SELECT j.id AS job_id, j.tenant_id, j.status
FROM sys_tenant_delete_job j
WHERE j.status = 'completed'
  AND (
      EXISTS (SELECT 1 FROM ai_agent a WHERE a.tenant_id = j.tenant_id COLLATE utf8mb4_unicode_ci)
      OR EXISTS (SELECT 1 FROM ai_device d WHERE d.tenant_id = j.tenant_id COLLATE utf8mb4_unicode_ci)
      OR EXISTS (SELECT 1 FROM ai_rag_dataset r WHERE r.tenant_id = j.tenant_id COLLATE utf8mb4_unicode_ci)
      OR EXISTS (SELECT 1 FROM ai_voice_clone v WHERE v.tenant_id = j.tenant_id COLLATE utf8mb4_unicode_ci)
  );
