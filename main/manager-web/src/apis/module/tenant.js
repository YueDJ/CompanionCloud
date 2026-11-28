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

  createMember(payload, callback, failCallback) {
    RequestService.sendRequest()
      .url(`${getServiceUrl()}/tenant/members`)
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
        RequestService.reAjaxFun(() => this.createMember(payload, callback, failCallback))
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
  }
}
