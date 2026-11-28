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
  const invitation = read('src/views/InvitationAcceptView.vue')

  assert.match(platform, /url\.hash\s*=\s*this\.invitePath/)
  assert.match(platform, /writeText\(inviteUrl\)/)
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
