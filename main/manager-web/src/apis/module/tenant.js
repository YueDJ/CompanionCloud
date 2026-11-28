import { getServiceUrl } from '../api'
import RequestService from '../httpRequest'

export default {
  getCurrent(callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/current`)
      .method('GET')
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .networkFail(() => {
        RequestService.reAjaxFun(() => this.getCurrent(callback, failCallback))
      })
      .send()
  },

  getMembers(callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/members`)
      .method('GET')
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .networkFail(() => {
        RequestService.reAjaxFun(() => this.getMembers(callback, failCallback))
      })
      .send()
  },

  createInvitation(payload, callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/members/invitations`)
      .method('POST')
      .data(payload)
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .networkFail(() => {
        RequestService.reAjaxFun(() => this.createInvitation(payload, callback, failCallback))
      })
      .send()
  },

  getInvitations(callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/members/invitations`)
      .method('GET')
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .send()
  },

  resendInvitation(inviteId, callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/members/invitations/${inviteId}/resend`)
      .method('POST')
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .networkFail(() => {
        RequestService.reAjaxFun(() => this.resendInvitation(inviteId, callback, failCallback))
      })
      .send()
  },

  revokeInvitation(inviteId, callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/members/invitations/${inviteId}`)
      .method('DELETE')
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .send()
  },

  updateMemberRole(userId, role, callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/members/${userId}/role`)
      .method('PUT')
      .data({ role })
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .networkFail(() => {
        RequestService.reAjaxFun(() => this.updateMemberRole(userId, role, callback, failCallback))
      })
      .send()
  },

  removeMember(userId, callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/members/${userId}`)
      .method('DELETE')
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .send()
  },

  requestDeletion(reason, callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/current/delete-request`)
      .method('POST')
      .data({ reason })
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .send()
  },

  cancelDeletion(callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/current/delete-cancel`)
      .method('POST')
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .send()
  },

  deletionStatus(callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/current/deletion-status`)
      .method('GET')
      .success((res) => {
        RequestService.clearRequestTime()
        callback(res)
      })
      .fail((err) => {
        RequestService.clearRequestTime()
        if (failCallback) failCallback(err)
      })
      .send()
  }
}
