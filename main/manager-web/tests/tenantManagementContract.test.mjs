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
