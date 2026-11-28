export function buildInviteUrl(invitePath, origin, basePath = '/') {
  const url = new URL(basePath || '/', origin)
  url.hash = invitePath
  url.search = ''
  return url.toString()
}
