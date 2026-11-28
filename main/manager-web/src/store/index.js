import { goToPage } from "@/utils";
import Vue from 'vue';
import Vuex from 'vuex';
import Api from '../apis/api';
import Constant from '../utils/constant';

Vue.use(Vuex)

export default new Vuex.Store({
  state: {
    token: '',
    userInfo: {}, // 添加用户信息存储
    tenant: {},
    authContext: {},
    tenantScope: null,
    pubConfig: { // 添加公共配置存储
      version: '',
      beianIcpNum: 'null',
      beianGaNum: 'null',
      sm2PublicKey: ''
    }
  },
  getters: {
    getToken(state) {
      if (!state.token) {
        state.token = localStorage.getItem('token')
      }
      return state.token
    },
    getUserInfo(state) {
      return state.userInfo
    },
    getPubConfig(state) {
      return state.pubConfig
    }
  },
  mutations: {
    setToken(state, token) {
      state.token = token
      localStorage.setItem('token', token)
    },
    setUserInfo(state, userInfo) {
      state.userInfo = userInfo
      localStorage.setItem('userInfo', JSON.stringify(userInfo))
    },
    setTenant(state, tenant) {
      state.tenant = tenant
    },
    setAuthContext(state, context) {
      state.authContext = context || {}
      localStorage.setItem('authContext', JSON.stringify(state.authContext))
    },
    setTenantScope(state, scope) {
      state.tenantScope = scope || null
      if (scope) {
        localStorage.setItem('tenantScope', JSON.stringify(scope))
      } else {
        localStorage.removeItem('tenantScope')
      }
    },
    clearTenantContext(state) {
      state.tenant = {}
      state.tenantScope = null
      localStorage.removeItem('tenantScope')
    },
    setPubConfig(state, config) {
      state.pubConfig = config
      localStorage.setItem('pubConfig', JSON.stringify(config))
    },
    clearAuth(state) {
      state.token = ''
      state.userInfo = {}
      state.tenant = {}
      state.authContext = {}
      state.tenantScope = null
      localStorage.removeItem('token')
      localStorage.removeItem('userInfo')
      localStorage.removeItem('tenantScope')
      localStorage.removeItem('authContext')
    }
  },
  actions: {
    // 添加 logout action
    logout({ commit }) {
      return new Promise((resolve) => {
        const done = () => {
          commit('clearAuth')
          goToPage(Constant.PAGE.LOGIN, true)
          resolve()
        }
        Api.auth.logoutScope(done, done)
      })
    },
    // 添加获取公共配置的 action
    fetchPubConfig({ commit }) {
      return new Promise((resolve) => {
        Api.user.getPubConfig(({ data }) => {
          if (data.code === 0) {
            commit('setPubConfig', data.data);
          }
          resolve();
        });
      });
    }
  },
  modules: {
  }
})
