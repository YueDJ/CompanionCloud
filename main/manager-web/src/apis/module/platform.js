import { getServiceUrl } from '../api'
import RequestService from '../httpRequest'

function send(builder, callback, failCallback) {
  return builder
    .success((res) => {
      RequestService.clearRequestTime()
      if (callback) callback(res)
    })
    .fail((err) => {
      RequestService.clearRequestTime()
      if (failCallback) failCallback(err)
    })
    .send()
}

const request = (path, method = 'GET', data = null, callback, failCallback) => {
  const builder = RequestService.sendRequest()
    .url(`${getServiceUrl()}${path}`)
    .method(method)
  if (data !== null && data !== undefined) builder.data(data)
  return send(builder, callback, failCallback)
}

export default {
  overview: (callback, failCallback) => request('/platform/overview', 'GET', null, callback, failCallback),
  tenants: (params, callback, failCallback) => {
    const query = new URLSearchParams()
    if (params?.keyword) query.set('keyword', params.keyword)
    if (params?.status !== '' && params?.status !== null && params?.status !== undefined) query.set('status', params.status)
    const suffix = query.toString() ? `?${query}` : ''
    return request(`/platform/tenants${suffix}`, 'GET', null, callback, failCallback)
  },
  tenant: (tenantId, callback, failCallback) => request(`/platform/tenants/${tenantId}`, 'GET', null, callback, failCallback),
  createTenant: (payload, callback, failCallback) => request('/platform/tenants', 'POST', payload, callback, failCallback),
  updateTenantQuotas: (tenantId, payload, callback, failCallback) => request(`/platform/tenants/${tenantId}/quotas`, 'PUT', payload, callback, failCallback),
  transferOwner: (tenantId, username, callback, failCallback) => request(`/platform/tenants/${tenantId}/owner`, 'POST', { username }, callback, failCallback),
  inviteOwner: (tenantId, username, callback, failCallback) => request(`/platform/tenants/${tenantId}/owner/invitation`, 'POST', { username }, callback, failCallback),
  suspendTenant: (tenantId, callback, failCallback) => request(`/platform/tenants/${tenantId}/suspend`, 'POST', null, callback, failCallback),
  restoreTenant: (tenantId, callback, failCallback) => request(`/platform/tenants/${tenantId}/restore`, 'POST', null, callback, failCallback),
  enterTenant: (tenantId, callback, failCallback) => request(`/platform/tenants/${tenantId}/enter`, 'POST', null, callback, failCallback),
  deleteTenant: (tenantId, callback, failCallback) => request(`/platform/tenants/${tenantId}`, 'DELETE', null, callback, failCallback),
  approveDelete: (tenantId, callback, failCallback) => request(`/platform/tenants/${tenantId}/delete/approve`, 'POST', null, callback, failCallback),
  rejectDelete: (tenantId, reason, callback, failCallback) => request(`/platform/tenants/${tenantId}/delete/reject`, 'POST', { reason }, callback, failCallback),
  deleteJobs: (callback, failCallback) => request('/platform/delete-jobs', 'GET', null, callback, failCallback),
  retryDelete: (jobId, callback, failCallback) => request(`/platform/delete-jobs/${jobId}/retry`, 'POST', null, callback, failCallback),
  auditLogs: (params, callback, failCallback) => {
    const query = new URLSearchParams({ limit: params?.limit || 100 })
    if (params?.tenantId) query.set('tenantId', params.tenantId)
    if (params?.action) query.set('action', params.action)
    return request(`/platform/audit-logs?${query}`, 'GET', null, callback, failCallback)
  },
  admins: (callback, failCallback) => request('/platform/admins', 'GET', null, callback, failCallback),
  grantAdmin: (username, callback, failCallback) => request('/platform/admins', 'POST', { username }, callback, failCallback),
  revokeAdmin: (userId, callback, failCallback) => request(`/platform/admins/${userId}`, 'DELETE', null, callback, failCallback),
  restoreAdmin: (userId, callback, failCallback) => request(`/platform/admins/${userId}/restore`, 'POST', null, callback, failCallback)
}
