import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import test from 'node:test'

const root = resolve(import.meta.dirname, '..')
const repo = resolve(root, '..', '..')
const read = path => readFileSync(resolve(root, path), 'utf8')

test('public registration pages, routes and clients are removed', () => {
  assert.equal(existsSync(resolve(root, 'src/views/register.vue')), false)
  assert.equal(existsSync(resolve(repo, 'main/manager-mobile/src/pages/register/index.vue')), false)
  assert.doesNotMatch(read('src/router/index.js'), /path:\s*['"]\/register['"]/)
  assert.doesNotMatch(read('src/apis/module/user.js'), /\/user\/register/)
  assert.doesNotMatch(read('src/views/LoginView.vue'), /goToRegister|创建个人空间/)
})

test('tenant scope comes from server state and is sent only as an opaque header', () => {
  const request = read('src/apis/httpRequest.js')
  assert.match(request, /X-Tenant-Scope/)
  assert.match(request, /tenantScope/)
  assert.doesNotMatch(request, /tenantId.*header/i)
})

test('platform mode remains visibly distinct and provides a full-space return action', () => {
  const shell = read('src/components/AppShell.vue')
  assert.match(shell, /平台管理员模式/)
  assert.match(shell, /返回全部空间/)
  assert.match(shell, /logoutScope/)
  assert.match(shell, /clearTenantContext/)
})

test('model services are available only to platform administrators', () => {
  const shell = read('src/components/AppShell.vue')
  const router = read('src/router/index.js')
  const api = read('src/apis/module/model.js')
  const platformController = read(
    '../manager-api/src/main/java/xiaozhi/modules/model/controller/PlatformModelController.java'
  )

  assert.match(shell, /showPlatformManagement[\s\S]*path: '\/model-config', label: '模型服务'/)
  assert.match(router, /name: 'ModelConfig',[\s\S]*requiresPlatformAdmin: true/)
  assert.match(router, /verifyPlatformAdmin\(next, scope\)/)
  assert.match(router, /data\.data\.platformAdmin/)
  assert.match(router, /!requiresPlatformAdmin/)
  assert.match(platformController, /@RequiresPermissions\("sys:role:superAdmin"\)/)
  assert.match(platformController, /@RequestMapping\("\/platform\/models"\)/)
  assert.match(api, /platform\/models\/list/)
  assert.match(read('src/apis/module/timbre.js'), /platform\/ttsVoice/)
})

test('persona configuration consumes the platform-approved space catalog', () => {
  const roleConfig = read('src/views/roleConfig.vue')
  const platformConfig = read('src/views/ModelConfig.vue')
  const editDialog = read('src/components/ModelEditDialog.vue')
  const addDialog = read('src/components/AddModelDialog.vue')
  const api = read('src/apis/module/model.js')
  const controller = read('../manager-api/src/main/java/xiaozhi/modules/model/controller/ModelController.java')

  assert.match(roleConfig, /Api\.model\.getSpaceCatalog/)
  assert.doesNotMatch(roleConfig, /Api\.model\.getModelNames\(/)
  assert.doesNotMatch(roleConfig, /models\.slice\(4\)/)
  assert.match(roleConfig, /capabilityField\(capability\.capability\)/)
  assert.match(roleConfig, /roleConfig\.capability\.\$\{capability\.capability\}/)
  assert.doesNotMatch(roleConfig, /roleConfig\.vad.*roleConfig\.asr/s)
  assert.match(platformConfig, /handleSpaceAvailabilityChange/)
  assert.match(editDialog, /spaceDisplayName/)
  assert.match(addDialog, /spaceDisplayName/)
  assert.match(api, /models\/space-catalog/)
  assert.match(api, /platform\/models\/list/)
  assert.match(api, /platform\/models\/space-availability/)
  assert.match(controller, /@GetMapping\("\/space-catalog"\)/)
})

test('dual-role users keep member navigation after opening the platform console', () => {
  const shell = read('src/components/AppShell.vue')
  const platform = read('src/views/PlatformView.vue')

  assert.doesNotMatch(shell, /setAuthContext', \{\}\)/)
  assert.match(shell, /showSpaceNavigation/)
  assert.match(shell, /showPlatformManagement/)
  assert.match(platform, /返回我的空间/)
  assert.match(platform, /getContext/)
})

test('pure platform administrators are routed to platform from empty membership views', () => {
  const spaceSelect = read('src/views/SpaceSelectView.vue')
  assert.match(spaceSelect, /emptyMembershipRoute/)
  assert.doesNotMatch(spaceSelect, /replace\('\/no-space'\)/)
})

test('owner invitations use hash routing and existing accounts accept with the current login', () => {
  const platform = read('src/views/PlatformView.vue')
  const members = read('src/views/MembersView.vue')
  const invitation = read('src/views/InvitationAcceptView.vue')

  assert.match(platform, /buildInviteUrl\([\s\S]*window\.location\.origin/)
  assert.match(members, /buildInviteUrl\([\s\S]*window\.location\.origin/)
  assert.match(platform, /VUE_APP_PUBLIC_PATH \|\| '\/'/)
  assert.match(members, /VUE_APP_PUBLIC_PATH \|\| '\/'/)
  assert.doesNotMatch(members, /window\.location\.origin.*invitePath/)
  assert.match(invitation, /loggedInAsTarget/)
  assert.match(invitation, /使用当前账号接受邀请/)
  assert.match(invitation, /pendingInvitationPath/)
})

test('platform delete review exposes both approval and rejection', () => {
  const platform = read('src/views/PlatformView.vue')
  const api = read('src/apis/module/platform.js')

  assert.match(platform, /驳回删除申请/)
  assert.match(platform, /command === 'reject'/)
  assert.match(api, /delete\/reject/)
})

test('candidate search is remote, debounced and server-scoped', () => {
  const component = read('src/components/UserCandidateSelect.vue')
  const auth = read('src/apis/module/auth.js')

  assert.match(auth, /auth\/user-candidates/)
  assert.match(component, /setTimeout\(\(\) => this\.search\(keyword, requestId\), 280\)/)
  assert.match(component, /requestId !== this\.requestId/)
  assert.doesNotMatch(component, /tenantId|scope:\s*['"]SYSTEM/)
})

test('owner and member forms reuse candidate search and block existing members', () => {
  const platform = read('src/views/PlatformView.vue')
  const members = read('src/views/MembersView.vue')

  assert.match(platform, /<UserCandidateSelect[\s\S]*createForm\.ownerUsername/)
  assert.match(platform, /<UserCandidateSelect[\s\S]*transferUsername/)
  assert.match(members, /<UserCandidateSelect/)
  assert.match(members, /block-existing-member/)
  assert.match(members, /platform_scope/)
})

test('pending and expired invitations can be regenerated', () => {
  const api = read('src/apis/module/tenant.js')
  const members = read('src/views/MembersView.vue')

  assert.match(api, /resendInvitation\(inviteId/)
  assert.match(api, /members\/invitations\/\$\{inviteId\}\/resend/)
  assert.match(members, /row\.status !== 'accepted' && row\.role !== 'owner'/)
  assert.match(members, /resendInvite\(row\)/)
  assert.match(members, /旧链接已失效/)
  assert.match(members, /buildInviteUrl\(/)
})

test('new invitation accounts have a read-only target username', () => {
  const invitation = read('src/views/InvitationAcceptView.vue')

  assert.match(invitation, /<el-input :value="info\.target" disabled \/>/)
  assert.doesNotMatch(invitation, /v-model="form\.username"/)
})

test('ordinary members do not see space member statistics', () => {
  const shell = read('src/components/AppShell.vue')
  const home = read('src/views/HomeView.vue')
  const settings = read('src/views/SpaceSettingsView.vue')

  assert.match(shell, /v-if="showMemberStats"/)
  assert.match(shell, /currentUserRole === 'owner'/)
  assert.match(shell, /currentUserRole === 'admin'/)
  assert.match(home, /v-if="canViewMemberStats"/)
  assert.match(settings, /if \(this\.canViewMemberStats\)/)
  assert.match(settings, /class="settings-grid" :class="\{ 'with-members': canViewMemberStats \}"/)
})

test('space settings and sidebar remove implementation-only display details', () => {
  const shell = read('src/components/AppShell.vue')
  const settings = read('src/views/SpaceSettingsView.vue')

  assert.doesNotMatch(settings, /空间编码/)
  assert.doesNotMatch(settings, /空间边界/)
  assert.doesNotMatch(shell, /空间服务正常/)
  assert.doesNotMatch(shell, /基于 xiaozhi-esp32-server 构建/)
  assert.match(settings, /如需修改空间名称，请联系平台管理员/)
  assert.doesNotMatch(settings, /<el-input :value="tenant\.name/)
  assert.match(shell, /grid-template-columns: 224px minmax\(0, 1fr\)/)
  assert.match(shell, /grid-template-columns: 18px minmax\(0, 1fr\) auto/)
  assert.match(shell, /justify-items: start/)
  assert.match(shell, /\.nav-item span \{[\s\S]*text-align: left/)
  assert.match(shell, /\.brand-button \{[\s\S]*width: 100%;[\s\S]*padding: 0;/)
  assert.match(shell, /\.brand-name \{[\s\S]*flex: 1;[\s\S]*text-align: left;/)
  assert.doesNotMatch(
    shell.match(/\.brand-name\s*\{([^}]*)\}/)?.[1] || '',
    /text-overflow:\s*ellipsis/
  )
  assert.match(shell, /\.app-nav \{[\s\S]*width: 100%;[\s\S]*padding: 0;/)
  assert.match(shell, /\.app-nav\.platform-admin-nav \{[\s\S]*margin-top: 30px;/)
  assert.match(shell, /platform-admin-nav': !navigationCapabilities\.showSpaceNavigation/)
  assert.doesNotMatch(shell, /<p>空间<\/p>|<p>伙伴资源<\/p>|<p>管理<\/p>/)
  assert.doesNotMatch(shell, /\.nav-group > p\s*\{/)
  assert.match(shell, /this\.navigate\('\/home'\)/)
})

test('platform quota terminology and adjustment follow companion and persona concepts', () => {
  const platform = read('src/views/PlatformView.vue')
  const api = read('src/apis/module/platform.js')

  assert.match(platform, /label="伙伴配额"><el-input-number v-model="createForm\.maxDevices"/)
  assert.match(platform, /label="人格配额"><el-input-number v-model="createForm\.maxAgents"/)
  assert.match(platform, /label="成员 \/ 人格"/)
  assert.match(platform, /label="伙伴" width="80"/)
  assert.ok(
    platform.indexOf('伙伴配额">') < platform.indexOf('人格配额">'),
    '伙伴配额必须显示在人格配额之前'
  )
  assert.match(platform, /伙伴配额.*detail\.deviceCount.*detail\.maxDevices/s)
  assert.match(platform, /伙伴配额.*detail\.deviceCount[\s\S]*人格配额.*detail\.agentCount/s)
  assert.match(platform, /当前已使用 \{\{ quotaForm\.deviceCount \}\} 个伙伴、[\s\S]*\{\{ quotaForm\.agentCount \}\} 个人格/)
  assert.match(platform, /@click="openQuotaEdit"/)
  assert.match(platform, /saveQuotas\(\)/)
  assert.match(api, /updateTenantQuotas/)
  assert.match(api, /tenants\/\$\{tenantId\}\/quotas/)
})
