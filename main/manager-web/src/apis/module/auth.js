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

export default {
  getContext(callback, failCallback) {
    return send(RequestService.sendRequest()
      .url(`${getServiceUrl()}/auth/context`)
      .method('GET'), callback, failCallback)
  },
  selectTenant(tenantId, callback, failCallback) {
    return send(RequestService.sendRequest()
      .url(`${getServiceUrl()}/auth/tenants/${tenantId}/select`)
      .method('POST'), callback, failCallback)
  },
  logoutScope(callback, failCallback) {
    return send(RequestService.sendRequest()
      .url(`${getServiceUrl()}/auth/tenant-scope/logout`)
      .method('POST'), callback, failCallback)
  },
  userCandidates(keyword, callback, failCallback) {
    return send(RequestService.sendRequest()
      .url(`${getServiceUrl()}/auth/user-candidates?keyword=${encodeURIComponent(keyword)}`)
      .method('GET'), callback, failCallback)
  },
  getInvitation(token, callback, failCallback) {
    return send(RequestService.sendRequest()
      .url(`${getServiceUrl()}/auth/invitations/${encodeURIComponent(token)}`)
      .method('GET'), callback, failCallback)
  },
  acceptInvitation(token, payload, callback, failCallback) {
    return send(RequestService.sendRequest()
      .url(`${getServiceUrl()}/auth/invitations/${encodeURIComponent(token)}/accept`)
      .method('POST')
      .data(payload), callback, failCallback)
  }
}
