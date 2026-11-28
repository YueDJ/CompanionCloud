export function getNavigationCapabilities({
  platformAdmin = false,
  platformMode = false,
  memberships = [],
  tenantRole = ''
} = {}) {
  const hasMemberships = Array.isArray(memberships) && memberships.length > 0
  const hasSpaceContext = platformMode || hasMemberships

  return {
    hasMemberships,
    hasSpaceContext,
    showSpaceNavigation: hasSpaceContext,
    showMemberManagement: platformMode || tenantRole === 'owner' || tenantRole === 'admin',
    showSpaceSettings: hasSpaceContext,
    showPlatformManagement: Boolean(platformAdmin)
  }
}

const MEMBER_REDIRECTS = new Set([
  '/home',
  '/partners',
  '/personas',
  '/members',
  '/space-settings',
  '/knowledge-base-management',
  '/voice-clone-management',
  '/address-book-management'
])

export function safeMemberRedirect(value, fallback = '/home') {
  return typeof value === 'string' && MEMBER_REDIRECTS.has(value) ? value : fallback
}

export function emptyMembershipRoute(platformAdmin) {
  return platformAdmin ? '/platform' : '/no-space'
}
