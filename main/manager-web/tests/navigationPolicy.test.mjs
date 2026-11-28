import { describe, expect, it } from 'vitest'
import {
  emptyMembershipRoute,
  getNavigationCapabilities,
  safeMemberRedirect
} from '../src/utils/navigationPolicy.js'

describe('navigation policy', () => {
  it('shows only platform management for a platform-only administrator', () => {
    expect(getNavigationCapabilities({ platformAdmin: true })).toEqual({
      hasMemberships: false,
      hasSpaceContext: false,
      showSpaceNavigation: false,
      showMemberManagement: false,
      showSpaceSettings: false,
      showPlatformManagement: true
    })
  })

  it('shows both space and platform navigation for a dual-role owner', () => {
    const capabilities = getNavigationCapabilities({
      platformAdmin: true,
      memberships: [{ tenantId: 'tenant-a', role: 'owner' }],
      tenantRole: 'owner'
    })

    expect(capabilities.showSpaceNavigation).toBe(true)
    expect(capabilities.showMemberManagement).toBe(true)
    expect(capabilities.showSpaceSettings).toBe(true)
    expect(capabilities.showPlatformManagement).toBe(true)
  })

  it('shows member management while a platform administrator enters a target space', () => {
    const capabilities = getNavigationCapabilities({
      platformAdmin: true,
      platformMode: true,
      memberships: [],
      tenantRole: 'owner'
    })

    expect(capabilities.showSpaceNavigation).toBe(true)
    expect(capabilities.showMemberManagement).toBe(true)
    expect(capabilities.showSpaceSettings).toBe(true)
  })

  it('shows read-only member navigation to admins but not ordinary members', () => {
    const admin = getNavigationCapabilities({
      memberships: [{ tenantId: 'tenant-a', role: 'admin' }],
      tenantRole: 'admin'
    })
    const member = getNavigationCapabilities({
      memberships: [{ tenantId: 'tenant-a', role: 'member' }],
      tenantRole: 'member'
    })

    expect(admin.showMemberManagement).toBe(true)
    expect(member.showMemberManagement).toBe(false)
  })

  it('routes a platform-only user back to platform instead of the no-space page', () => {
    expect(emptyMembershipRoute(true)).toBe('/platform')
    expect(emptyMembershipRoute(false)).toBe('/no-space')
  })

  it('preserves only known member pages after selecting a space', () => {
    expect(safeMemberRedirect('/personas')).toBe('/personas')
    expect(safeMemberRedirect('/space-settings')).toBe('/space-settings')
    expect(safeMemberRedirect('https://example.com')).toBe('/home')
    expect(safeMemberRedirect('/platform')).toBe('/home')
  })
})
