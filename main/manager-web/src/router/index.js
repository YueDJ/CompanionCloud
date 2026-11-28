import Vue from 'vue'
import VueRouter from 'vue-router'
import Api from '../apis/api'

Vue.use(VueRouter)

const routes = [
  {
    path: '/',
    name: 'welcome',
    meta: { public: true },
    component: function () {
      return import('../views/LoginView.vue')
    }
  },
  {
    path: '/role-config',
    name: 'RoleConfig',
    component: function () {
      return import('../views/roleConfig.vue')
    }
  },
  {
    path: '/voice-print',
    name: 'VoicePrint',
    component: function () {
      return import('../views/VoicePrint.vue')
    }
  },
  {
    path: '/login',
    name: 'login',
    meta: { public: true },
    component: function () {
      return import('../views/LoginView.vue')
    }
  },
  {
    path: '/home',
    name: 'home',
    component: function () {
      return import('../views/HomeView.vue')
    }
  },
  {
    path: '/partners',
    name: 'partners',
    component: function () {
      return import('../views/PartnersView.vue')
    }
  },
  {
    path: '/partners/:deviceId',
    name: 'partnerDetail',
    component: function () {
      return import('../views/PartnerDetailView.vue')
    }
  },
  {
    path: '/personas',
    name: 'personas',
    component: function () {
      return import('../views/PersonasView.vue')
    }
  },
  {
    path: '/members',
    name: 'members',
    component: function () {
      return import('../views/MembersView.vue')
    }
  },
  {
    path: '/space-settings',
    name: 'spaceSettings',
    component: function () {
      return import('../views/SpaceSettingsView.vue')
    }
  },
  {
    path: '/platform',
    name: 'platform',
    component: function () {
      return import('../views/PlatformView.vue')
    }
  },
  {
    path: '/about',
    name: 'about',
    component: function () {
      return import('../views/AboutView.vue')
    }
  },
  {
    path: '/space-select',
    name: 'spaceSelect',
    component: function () {
      return import('../views/SpaceSelectView.vue')
    }
  },
  {
    path: '/no-space',
    name: 'noSpace',
    component: function () {
      return import('../views/NoSpaceView.vue')
    }
  },
  {
    path: '/invite/:token',
    name: 'invitationAccept',
    meta: { public: true },
    component: function () {
      return import('../views/InvitationAcceptView.vue')
    }
  },
  {
    path: '/retrieve-password',
    name: 'RetrievePassword',
    meta: { public: true },
    component: function () {
      return import('../views/retrievePassword.vue')
    }
  },
  // 设备管理页面路由
  {
    path: '/device-management',
    name: 'DeviceManagement',
    component: function () {
      return import('../views/DeviceManagement.vue')
    }
  },
  // 添加用户管理路由
  {
    path: '/user-management',
    name: 'UserManagement',
    component: function () {
      return import('../views/UserManagement.vue')
    }
  },
  {
    path: '/model-config',
    name: 'ModelConfig',
    meta: { requiresPlatformAdmin: true },
    component: function () {
      return import('../views/ModelConfig.vue')
    }
  },
  {
    path: '/params-management',
    name: 'ParamsManagement',
    component: function () {
      return import('../views/ParamsManagement.vue')
    }
  },
  {
    path: '/knowledge-base-management',
    name: 'KnowledgeBaseManagement',
    component: function () {
      return import('../views/KnowledgeBaseManagement.vue')
    }
  },
  {
    path: '/server-side-management',
    name: 'ServerSideManager',
    component: function () {
      return import('../views/ServerSideManager.vue')
    }
  },
  {
    path: '/ota-management',
    name: 'OtaManagement',
    component: function () {
      return import('../views/OtaManagement.vue')
    }
  },
  {
    path: '/voice-resource-management',
    name: 'VoiceResourceManagement',
    component: function () {
      return import('../views/VoiceResourceManagement.vue')
    }
  },
  {
    path: '/voice-clone-management',
    name: 'VoiceCloneManagement',
    component: function () {
      return import('../views/VoiceCloneManagement.vue')
    }
  },
  {
    path: '/dict-management',
    name: 'DictManagement',
    component: function () {
      return import('../views/DictManagement.vue')
    }
  },
  {
    path: '/provider-management',
    name: 'ProviderManagement',
    component: function () {
      return import('../views/ProviderManagement.vue')
    }
  },
  // 添加默认角色管理路由
  {
    path: '/agent-template-management',
    name: 'AgentTemplateManagement',
    component: function () {
      return import('../views/AgentTemplateManagement.vue')
    }
  },
  // 添加模板快速配置路由
  {
    path: '/template-quick-config',
    name: 'TemplateQuickConfig',
    component: function () {
      return import('../views/TemplateQuickConfig.vue')
    }
  },
  // 功能配置页面路由
  {
    path: '/feature-management',
    name: 'FeatureManagement',
    component: function () {
      return import('../views/FeatureManagement.vue')
    }
  },
  // 替换词管理
  {
    path: '/replacement-word-management',
    name: 'ReplacementWordManagement',
    component: function () {
      return import('../views/ReplacementWordManagement.vue')
    }
  },
  // 通讯录管理页面路由
  {
    path: '/address-book-management',
    name: 'AddressBookManagement',
    component: function () {
      return import('../views/AddressBookManagement.vue')
    }
  },
]
const router = new VueRouter({
  base: process.env.VUE_APP_PUBLIC_PATH || '/',
  routes
})

// 全局处理重复导航，改为刷新页面
const originalPush = VueRouter.prototype.push
VueRouter.prototype.push = function push(location) {
  return originalPush.call(this, location).catch(err => {
    if (err.name === 'NavigationDuplicated') {
      // 如果是重复导航，刷新页面
      window.location.reload()
    } else {
      // 其他错误正常抛出
      throw err
    }
  })
}

// 匿名可访问的路由白名单
const anonRouteNames = new Set(['login', 'RetrievePassword', 'welcome', 'invitationAccept'])

function readSessionJson(key) {
  try {
    return JSON.parse(localStorage.getItem(key) || '{}')
  } catch (e) {
    return {}
  }
}

function hasPlatformAdminSession() {
  const userInfo = readSessionJson('userInfo')
  const authContext = readSessionJson('authContext')
  return Boolean(userInfo.platformAdmin || userInfo.superAdmin || authContext.platformAdmin)
}

function leavePlatformOnlyRoute(next, scope) {
  next({
    name: scope ? 'home' : 'spaceSelect',
    replace: true
  })
}

function verifyPlatformAdmin(next, scope) {
  const deny = () => leavePlatformOnlyRoute(next, scope)
  Api.auth.getContext(({ data }) => {
    if (data.code !== 0 || !data.data || !data.data.platformAdmin) {
      deny()
      return
    }
    localStorage.setItem('authContext', JSON.stringify(data.data))
    next()
  }, deny)
}

// 路由守卫
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('token');
  const isAnonRoute = anonRouteNames.has(to.name);
  const scope = localStorage.getItem('tenantScope')
  const requiresPlatformAdmin = Boolean(to.meta && to.meta.requiresPlatformAdmin)

  if (to.name === 'invitationAccept') {
    next()
    return
  }

  if (isAnonRoute && token) {
    next({ name: 'home', replace: true })
    return
  }

  if (!isAnonRoute && !token) {
    next({
      name: 'login',
      replace: true
    })
    return
  }

  if (requiresPlatformAdmin) {
    verifyPlatformAdmin(next, scope)
    return
  }

  const exemptScopeRoutes = new Set(['platform', 'spaceSelect', 'noSpace', 'invitationAccept'])
  if (!isAnonRoute && !scope && !exemptScopeRoutes.has(to.name) && !requiresPlatformAdmin) {
    next({ name: hasPlatformAdminSession() ? 'platform' : 'spaceSelect', replace: true })
    return
  }

  next()
})

export default router
