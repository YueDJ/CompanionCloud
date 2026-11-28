import Api from '@/apis/api'

const REQUEST_TIMEOUT_MS = 15000

function withFallback(promise, fallback) {
  return Promise.race([
    promise,
    new Promise(resolve => {
      window.setTimeout(() => resolve(fallback), REQUEST_TIMEOUT_MS)
    })
  ])
}

export function requestAllPartners() {
  return withFallback(new Promise((resolve) => {
    Api.device.getAllPartners(({ data }) => {
      resolve(data && data.code === 0 && Array.isArray(data.data) ? data.data : [])
    }, () => resolve([]))
  }), [])
}

export function requestAgents() {
  return withFallback(new Promise((resolve) => {
    Api.agent.getAgentList((response) => {
      const payload = response && response.data
      const agents = payload && payload.code === 0
        ? (Array.isArray(payload.data) ? payload.data : [])
        : []
      resolve(agents)
    }, () => resolve([]))
  }), [])
}

export function requestMembers() {
  return withFallback(new Promise((resolve) => {
    Api.tenant.getMembers(({ data }) => {
      resolve(data && data.code === 0 && Array.isArray(data.data) ? data.data : [])
    }, () => resolve([]))
  }), [])
}

export function requestDeviceStatuses(partners) {
  const agentIds = [...new Set(partners.map(partner => partner.agentId).filter(Boolean))]
  const pending = Promise.all(agentIds.map(agentId => new Promise((resolve) => {
    Api.device.getDeviceStatus(agentId, ({ data }) => {
      let status = {}
      if (data && data.code === 0 && data.data) {
        try {
          status = typeof data.data === 'string' ? JSON.parse(data.data) : data.data
        } catch (error) {
          status = {}
        }
      }
      resolve({ agentId, status })
    }, () => resolve({ agentId, status: {} }))
  }))).then(results => {
    const statusByDevice = {}
    results.forEach(({ status }) => {
      Object.entries(status || {}).forEach(([clientId, value]) => {
        const mac = clientId.split('@@@')[1]
        if (!mac) return
        const normalizedMac = mac.replace(/_/g, ':').toLowerCase()
        const isOnline = value && (
          value.isAlive === true ||
          (value.isAlive == null && value.exists === true)
        )
        statusByDevice[normalizedMac] = Boolean(isOnline)
      })
    })
    return statusByDevice
  })
  return withFallback(pending, {})
}

export async function loadPartners() {
  const [partners, agents] = await Promise.all([requestAllPartners(), requestAgents()])
  const agentMap = Object.fromEntries(agents.map(agent => [agent.id, agent]))
  const statusByDevice = await requestDeviceStatuses(partners)
  return partners.map(partner => normalizePartner(partner, agentMap[partner.agentId], statusByDevice))
    .sort((a, b) => {
      if (a.online !== b.online) return a.online ? -1 : 1
      return (b.lastConnectedAt || 0) - (a.lastConnectedAt || 0)
    })
}

export function normalizePartner(partner, agent, statusByDevice) {
  const mac = (partner.macAddress || '').toLowerCase()
  return {
    ...partner,
    deviceId: partner.id,
    name: partner.alias || agent?.agentName || partner.board || '虚拟伙伴',
    personaName: partner.agentName || agent?.agentName || '未分配人格',
    persona: agent || null,
    online: Boolean(statusByDevice[mac]),
    statusLabel: statusByDevice[mac] ? '在线' : '离线',
    lastConnectedAt: partner.lastConnectedAtTimestamp || 0
  }
}

export function formatRelativeTime(timestamp) {
  if (!timestamp) return '暂无连接记录'
  const delta = Math.max(0, Date.now() - Number(timestamp))
  const minute = 60 * 1000
  const hour = 60 * minute
  const day = 24 * hour
  if (delta < minute) return '刚刚'
  if (delta < hour) return `${Math.floor(delta / minute)} 分钟前`
  if (delta < day) return `${Math.floor(delta / hour)} 小时前`
  if (delta < 30 * day) return `${Math.floor(delta / day)} 天前`
  return new Date(Number(timestamp)).toLocaleDateString('zh-CN')
}

export function maskMac(macAddress) {
  if (!macAddress) return '未登记'
  const normalized = macAddress.replace(/_/g, ':')
  const parts = normalized.split(':')
  if (parts.length < 3) return normalized
  return `${parts.slice(0, 2).join(':')}:••:••:${parts[parts.length - 1]}`
}

export function partnerInitial(name) {
  return [...(name || '伴')][0] || '伴'
}

export function personaExcerpt(agent, maxLength = 90) {
  const text = (agent && agent.systemPrompt) || '还没有填写人格介绍。'
  return text.length > maxLength ? `${text.slice(0, maxLength)}…` : text
}
