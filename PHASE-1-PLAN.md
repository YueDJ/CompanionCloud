# CompanionCloud Phase 1 Plan

## 1. Goal

Build the first production-oriented backend slice for a companion robot platform on top of
`xiaozhi-esp32-server` without changing the Xiaozhi device protocol and without removing existing
features.

The first phase delivers:

- Business tenants as the primary ownership boundary.
- One tenant per user in phase 1.
- Tenant members with `owner`, `admin`, or `member` roles.
- Tenant-owned roles (the existing `ai_agent` model).
- Tenant-owned devices and device-to-role switching.
- Tenant-owned knowledge bases and cloned voices.
- Existing personality, TTS voice, KB retrieval, chat, OTA, WebSocket, and MQTT components remain
  reusable.

## 2. Why This Boundary

The upstream repository already models:

- `ai_agent` as a role.
- `ai_device.agent_id` as the device's active role.
- Personality through `system_prompt` and memory settings.
- Voice through TTS model and voice identifiers.
- Knowledge bases through RAGFlow and Agent plugin mappings.

The missing capability was not role configuration; it was tenant ownership and tenant-wide sharing.
Phase 1 therefore extends the management plane instead of introducing a second role model or a
custom hardware protocol.

## 3. Implemented Architecture

### Tenant model

- New `sys_tenant` table.
- `sys_user.tenant_id` and `sys_user.tenant_role`.
- Every newly registered user receives a personal tenant and becomes its owner.
- Existing users are migrated to deterministic personal tenants so their previous isolation is
  preserved.

### Tenant enforcement

- A MyBatis tenant interceptor adds `tenant_id` to the following business tables:
  - `ai_agent`
  - `ai_device`
  - `ai_rag_dataset`
  - `ai_rag_knowledge_document`
  - `ai_voice_clone`
  - `ai_agent_voice_print`
  - `ai_agent_chat_history`
  - `ai_agent_chat_audio`
  - `ai_agent_chat_title`
  - `ai_agent_tag`
  - `ai_agent_tag_relation`
  - `ai_agent_correct_word_file`
  - `ai_agent_correct_word_item`
  - `ai_agent_correct_word_mapping`
  - `ai_device_address_book`
- Platform catalog tables remain global, including model providers, model configurations, public
  TTS voices, role templates, OTA firmware, system parameters, and dictionaries.
- Normal business requests use the authenticated user's tenant. Request parameters cannot select a
  different tenant.
- Trusted service-key and public device flows use short, explicit system scopes:
  - OTA device resolution.
  - Python server runtime configuration.
  - Chat history/audio reporting.
  - One-time media download links after the original permission check.
  - Background RAG document synchronization.

### Roles and permissions

- `owner`: manage tenant members and all tenant resources.
- `admin`: manage tenant resources.
- `member`: access tenant resources but cannot modify them.
- Platform `superAdmin`: retain global administration.

Phase 1 intentionally uses fixed tenant roles instead of a configurable RBAC engine.

### Device and role behavior

- A device has exactly one active role at a time.
- Multiple devices may share one role.
- `PUT /device/update/{id}` now accepts an optional `agentId` to switch the active role.
- Bind and switch operations verify that device and role belong to the same tenant.
- Device resources are visible tenant-wide instead of only to the user who originally bound them.

### Knowledge and voice behavior

- Knowledge bases are tenant-visible.
- The existing RAGFlow tenant identifier is separated from the business tenant:
  - `ragflow_tenant_id`: vendor-side RAGFlow tenant.
  - `tenant_id`: CompanionCloud business tenant.
- Cloned voices are tenant-visible. Global public timbres remain platform-shared.
- Role tags, replacement-word files, chat titles, and device address books now carry tenant
  ownership instead of leaking through global views or caches.
- Runtime Agent configuration rechecks KB and cloned-voice ownership before handing configuration
  to the Python service.
- Existing RAG and TTS registries/provider abstractions are retained.

## 4. New APIs

All APIs require a normal authenticated user unless stated otherwise.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/tenant/current` | Current tenant and membership role |
| GET | `/tenant/members` | List members in the current tenant |
| POST | `/tenant/members` | Create a member in the current tenant; owner only |
| PUT | `/tenant/members/{userId}/role` | Change admin/member role; owner only |
| PUT | `/device/update/{deviceId}` | Update alias/auto-update and optionally switch `agentId` |

Existing `/agent`, `/device`, `/datasets`, `/voiceClone`, `/config`, and `/ota` routes remain in
service.

## 5. Migration Strategy

Migration file:

`main/manager-api/src/main/resources/db/changelog/202611281200.sql`

The migration:

1. Creates `sys_tenant`.
2. Adds tenant ownership to users.
3. Creates one personal tenant per existing user.
4. Backfills agents, devices, knowledge bases/documents, cloned voices, voiceprints, and chat
   history/audio.
5. Preserves the original RAGFlow tenant ID under `ragflow_tenant_id`.
6. Adds tenant-aware composite indexes for agents, devices, and knowledge bases.

Rollout must use a database backup or snapshot. The migration is designed to preserve data, but it
changes `ai_rag_dataset` column semantics and must be verified on a staging copy first.

## 6. Verification

Completed in this workspace:

- `mvn -DskipTests compile`: successful.
- `mvn test`: 210 tests, 0 failures, 0 errors.
- Added tests for:
  - Tenant context nesting and cleanup.
  - Tenant SQL bypass safety.
  - Tenant business-table selection.
  - Same-tenant resource sharing.
  - Cross-tenant device access and unbinding denial.
  - Cross-tenant KB plugin mapping removal at runtime.
  - Cross-tenant KB retrieval request rejection.
  - Cross-tenant tag assignment rejection.
  - Cross-tenant device calling rejection.

Required before production rollout:

1. Run Liquibase against a copy of the actual target database.
2. Verify there are no duplicate normalized device MAC identities before enforcing a global unique
   device identity constraint.
3. Test tenant A cannot access tenant B by guessing agent, device, KB, voice, session, or audio IDs.
4. Test owner/admin/member behavior through the actual management UI.
5. Verify OTA and WebSocket/MQTT device connections still work with unchanged firmware.
6. Verify RAG document sync still works after the `ragflow_tenant_id` split.

## 7. Deliberately Deferred

The following are not part of phase 1:

- Tenant deletion and member removal workflows.
- Tenant plan/quota enforcement, although quota fields exist as placeholders.
- Per-tenant model credentials and billing.
- A configurable RBAC permission editor.
- Cross-tenant resource transfer.
- Management UI redesign.
- Museum open-set speaker diarization and primary-speaker selection.

The museum multi-speaker work is a later audio-layer program. It should add anonymous session
speaker clusters and active-speaker selection while reusing the current ASR/LLM/RAG/TTS components.
It should not be forced into the current enrolled-speaker verification model.

## 8. Acceptance Criteria

Phase 1 is complete when:

- New users are automatically assigned to tenants.
- Tenant members can see shared tenant resources.
- Role and device ownership can never cross tenant boundaries.
- A device can be reassigned to another role in the same tenant.
- Personality, voice, and multiple KB bindings continue to reach the Python runtime configuration.
- Existing device protocol paths and historical features remain operational.
- Java compilation and all automated tests pass.
