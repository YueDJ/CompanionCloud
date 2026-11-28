import { describe, expect, it } from 'vitest'
import { buildInviteUrl } from '../src/utils/inviteLink.js'

describe('invite links', () => {
  it('uses the hash router for member and owner invitations', () => {
    expect(buildInviteUrl('/invite/token-123', 'http://127.0.0.1:18002'))
      .toBe('http://127.0.0.1:18002/#/invite/token-123')
  })

  it('does not retain an old invite path or query string in the base URL', () => {
    expect(buildInviteUrl(
      '/invite/token-456',
      'http://127.0.0.1:18002',
      '/'
    )).toBe('http://127.0.0.1:18002/#/invite/token-456')
  })

  it('preserves a configured subpath deployment', () => {
    expect(buildInviteUrl(
      '/invite/token-789',
      'http://127.0.0.1:18002',
      '/companion/'
    )).toBe('http://127.0.0.1:18002/companion/#/invite/token-789')
  })
})
