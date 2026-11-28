<template>
  <div class="app-shell">
    <aside class="app-sidebar" :class="{ 'mobile-open': mobileNavOpen }">
      <button class="sidebar-close" type="button" aria-label="关闭导航" @click="mobileNavOpen = false">
        <i class="el-icon-close"></i>
      </button>
      <button class="brand-button" type="button" @click="navigate('/home')">
        <span class="brand-mark" aria-hidden="true"></span>
        <span class="brand-name">CompanionCloud</span>
      </button>

      <button v-if="navigationCapabilities.showSpaceNavigation" class="space-switcher" type="button" @click="openSpaceSwitcher">
        <span class="space-avatar">{{ spaceInitial }}</span>
        <span class="space-copy">
          <b>{{ tenantName }}</b>
          <small>{{ roleLabel }} · {{ memberCount }} 位成员</small>
        </span>
        <i class="el-icon-arrow-right"></i>
      </button>

      <nav class="app-nav" aria-label="主导航">
        <section v-if="primaryNavigation.length" class="nav-group">
          <p>空间</p>
          <button
            v-for="item in primaryNavigation"
            :key="item.path"
            type="button"
            class="nav-item"
            :class="{ active: isActive(item) }"
            @click="navigate(item.path)"
          >
            <i :class="item.icon"></i>
            <span>{{ item.label }}</span>
            <em v-if="item.badge">{{ item.badge }}</em>
          </button>
        </section>

        <section v-if="resourceNavigation.length" class="nav-group">
          <p>伙伴资源</p>
          <button
            v-for="item in resourceNavigation"
            :key="item.path"
            type="button"
            class="nav-item"
            :class="{ active: isActive(item) }"
            @click="navigate(item.path)"
          >
            <i :class="item.icon"></i>
            <span>{{ item.label }}</span>
          </button>
        </section>

        <section class="nav-group">
          <p>管理</p>
          <button
            v-for="item in managementNavigation"
            :key="item.path"
            type="button"
            class="nav-item"
            :class="{ active: isActive(item) }"
            @click="navigate(item.path)"
          >
            <i :class="item.icon"></i>
            <span>{{ item.label }}</span>
          </button>
        </section>
      </nav>

      <div class="sidebar-footer">
        <div class="health-card">
          <span class="health-dot"></span>
          <div>
            <b>空间服务正常</b>
            <small>伙伴与人格服务运行中</small>
          </div>
        </div>
        <button class="attribution" type="button" @click="navigate('/about')">
          基于 xiaozhi-esp32-server 构建 · MIT
        </button>
      </div>
    </aside>
    <button
      v-if="mobileNavOpen"
      type="button"
      class="nav-overlay"
      aria-label="关闭导航"
      @click="mobileNavOpen = false"
    ></button>

    <section class="app-main">
      <header class="app-topbar">
        <button type="button" class="mobile-menu-button" aria-label="打开导航" @click="mobileNavOpen = true">
          <i class="el-icon-s-unfold"></i>
        </button>
        <div class="breadcrumbs">
          <span>{{ tenantName }}</span>
          <i class="el-icon-arrow-right"></i>
          <b>{{ currentTitle }}</b>
        </div>
        <div class="topbar-actions">
          <el-input
            v-if="navigationCapabilities.showSpaceNavigation"
            v-model="search"
            class="global-search"
            prefix-icon="el-icon-search"
            placeholder="搜索伙伴"
            clearable
            @keyup.enter.native="submitSearch"
          >
            <template slot="suffix"><kbd>Ctrl K</kbd></template>
          </el-input>
          <el-tooltip v-if="navigationCapabilities.showSpaceNavigation" content="通知" placement="bottom">
            <button type="button" class="icon-button" aria-label="通知" @click="showNotifications">
              <i class="el-icon-bell"></i>
              <span class="notification-dot"></span>
            </button>
          </el-tooltip>
          <el-dropdown trigger="click" @command="handleUserCommand">
            <button type="button" class="user-button">
              <span class="user-avatar">{{ userInitial }}</span>
              <span class="user-copy">
                <b>{{ userInfo.username || "当前用户" }}</b>
                <small>{{ roleLabel }}</small>
              </span>
              <i class="el-icon-arrow-down"></i>
            </button>
            <el-dropdown-menu slot="dropdown">
              <el-dropdown-item command="password">修改密码</el-dropdown-item>
              <el-dropdown-item command="language">切换语言</el-dropdown-item>
              <el-dropdown-item command="about">关于与许可</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </el-dropdown>
        </div>
      </header>

      <div v-if="platformMode" class="platform-mode-bar">
        <span class="platform-mode-mark"><i class="el-icon-s-platform"></i></span>
        <div>
          <b>平台管理员模式</b>
          <small>目标空间：{{ tenantName }} · {{ tenant.id }}</small>
        </div>
        <button type="button" @click="returnToPlatform">
          <i class="el-icon-back"></i> 返回全部空间
        </button>
      </div>

      <main class="app-viewport">
        <slot></slot>
      </main>
    </section>

    <ChangePasswordDialog v-model="passwordDialogVisible" />
  </div>
</template>

<script>
import { mapState } from 'vuex'
import Api from '@/apis/api'
import featureManager from '@/utils/featureManager'
import { getNavigationCapabilities } from '@/utils/navigationPolicy'
import ChangePasswordDialog from './ChangePasswordDialog.vue'

const ROUTE_TITLES = {
  home: '总览',
  partners: '我的伙伴',
  partnerDetail: '伙伴详情',
  personas: '人格库',
  members: '成员与权限',
  spaceSettings: '空间设置',
  about: '关于与许可',
  knowledgeBaseManagement: '知识库',
  KnowledgeBaseItem: '知识库内容',
  voiceCloneManagement: '声音与音色',
  voiceResourceManagement: '声音与音色',
  addressBookManagement: '通讯录',
  modelConfig: '模型配置',
  agentTemplateManagement: '人格模板',
  featureManagement: '功能配置',
  paramsManagement: '参数管理',
  dictManagement: '字典管理',
  providerManagement: '供应商配置',
  serverSideManagement: '服务端管理',
  otaManagement: 'OTA 管理',
  userManagement: '平台用户',
  RoleConfig: '人格设置',
  VoicePrint: '声纹'
}

export default {
  name: 'AppShell',
  components: { ChangePasswordDialog },
  data() {
    return {
      search: '',
      mobileNavOpen: false,
      passwordDialogVisible: false,
      features: {
        knowledgeBase: false,
        voiceClone: false,
        addressBook: false
      },
      partnerCount: 0,
      personaCount: 0
    }
  },
  computed: {
    ...mapState({
      userInfo: state => state.userInfo,
      tenant: state => state.tenant,
      tenantScope: state => state.tenantScope,
      authContext: state => state.authContext
    }),
    platformMode() {
      return Boolean(this.tenantScope && this.tenantScope.scopeType === 'platform_scope')
    },
    isPlatformAdmin() {
      return Boolean(this.userInfo.platformAdmin || this.userInfo.superAdmin || this.authContext.platformAdmin)
    },
    navigationCapabilities() {
      return getNavigationCapabilities({
        platformAdmin: this.isPlatformAdmin,
        platformMode: this.platformMode,
        memberships: this.authContext.memberships,
        tenantRole: this.tenant.currentUserRole
      })
    },
    hasMultipleSpaces() {
      return (this.authContext.memberships || []).length > 1
    },
    tenantName() {
      if (this.$route.name === 'platform') return '平台控制台'
      return this.tenant.name || this.$t('system.name') || '我的陪伴空间'
    },
    memberCount() {
      return this.tenant.memberCount || 0
    },
    roleLabel() {
      if (this.platformMode) return '平台超级管理员'
      if (this.$route.name === 'platform' && this.isPlatformAdmin) return '平台超级管理员'
      const labels = { owner: '空间所有者', admin: '管理员', member: '成员' }
      return labels[this.tenant.currentUserRole] || '空间成员'
    },
    spaceInitial() {
      return [...(this.tenantName || '空间')][0] || '空'
    },
    userInitial() {
      return [...(this.userInfo.username || '用')][0] || '用'
    },
    currentTitle() {
      return ROUTE_TITLES[this.$route.name] || 'CompanionCloud'
    },
    primaryNavigation() {
      if (!this.navigationCapabilities.showSpaceNavigation) return []
      return [
        { path: '/home', label: '总览', icon: 'el-icon-s-home', names: ['home'] },
        { path: '/partners', label: '我的伙伴', icon: 'el-icon-s-custom', names: ['partners', 'partnerDetail'], badge: this.partnerCount }
      ]
    },
    resourceNavigation() {
      if (!this.navigationCapabilities.showSpaceNavigation) return []
      const items = [
        { path: '/personas', label: '人格库', icon: 'el-icon-user', names: ['personas', 'RoleConfig'], badge: this.personaCount }
      ]
      if (this.features.knowledgeBase) {
        items.push({ path: '/knowledge-base-management', label: '知识库', icon: 'el-icon-document', names: ['knowledgeBaseManagement', 'KnowledgeBaseItem'] })
      }
      if (this.features.voiceClone) {
        items.push({ path: '/voice-clone-management', label: '声音与音色', icon: 'el-icon-microphone', names: ['voiceCloneManagement', 'voiceResourceManagement'] })
      }
      if (this.features.addressBook) {
        items.push({ path: '/address-book-management', label: '通讯录', icon: 'el-icon-notebook-2', names: ['addressBookManagement'] })
      }
      return items
    },
    managementNavigation() {
      const items = []
      if (this.navigationCapabilities.showMemberManagement) {
        items.push({ path: '/members', label: '成员与权限', icon: 'el-icon-user-solid', names: ['members'] })
      }
      if (this.navigationCapabilities.showSpaceSettings) {
        items.push({ path: '/space-settings', label: '空间设置', icon: 'el-icon-setting', names: ['spaceSettings'] })
      }
      if (this.navigationCapabilities.showPlatformManagement) {
        items.push({ path: '/platform', label: '平台管理', icon: 'el-icon-s-tools', names: ['platform'] })
      }
      return items
    }
  },
  mounted() {
    this.loadShellContext()
    window.addEventListener('keydown', this.handleShortcut)
  },
  beforeDestroy() {
    window.removeEventListener('keydown', this.handleShortcut)
  },
  watch: {
    '$route.path'() {
      this.mobileNavOpen = false
    }
  },
  methods: {
    async loadShellContext() {
      await featureManager.waitForInitialization()
      this.features = featureManager.getConfig()

      if (!this.tenantScope || !this.tenantScope.scopeId) {
        return
      }

      Api.tenant.getCurrent(({ data }) => {
        if (data.code === 0 && data.data) {
          this.$store.commit('setTenant', data.data)
        }
      })
      Api.tenant.getMembers(({ data }) => {
        if (data.code === 0 && Array.isArray(data.data)) {
          this.$store.commit('setTenant', {
            ...this.tenant,
            memberCount: data.data.length
          })
        }
      })
      Api.device.getAllPartners(({ data }) => {
        if (data.code === 0 && Array.isArray(data.data)) {
          this.partnerCount = data.data.length
        }
      })
      Api.agent.getAgentList(({ data }) => {
        if (data && data.code === 0 && Array.isArray(data.data)) {
          this.personaCount = data.data.length
        }
      })
    },
    isActive(item) {
      return item.names.includes(this.$route.name)
    },
    openSpaceSwitcher() {
      if (this.platformMode) {
        this.returnToPlatform()
        return
      }
      if (!this.tenantScope || !this.tenantScope.scopeId) {
        this.enterMemberSpace('/space-settings')
        return
      }
      if (!this.hasMultipleSpaces) {
        this.navigate('/space-settings')
        return
      }
      Api.auth.logoutScope(() => {
        this.$store.commit('clearTenantContext')
        this.$router.push('/space-select')
      }, () => {
        this.$store.commit('clearTenantContext')
        this.$router.push('/space-select')
      })
    },
    navigate(path) {
      this.mobileNavOpen = false
      if (path === '/platform') {
        if (this.tenantScope && this.tenantScope.scopeId) {
          this.returnToPlatform()
        } else if (this.$route.path !== path) {
          this.$router.push(path)
        }
        return
      }
      if (path !== '/platform' && (!this.tenantScope || !this.tenantScope.scopeId)
          && this.navigationCapabilities.hasMemberships) {
        this.enterMemberSpace(path)
        return
      }
      if (this.$route.path !== path) this.$router.push(path)
    },
    enterMemberSpace(targetPath = '/home') {
      const memberships = this.authContext.memberships || []
      if (memberships.length === 0) {
        this.$router.push('/platform')
        return
      }
      if (memberships.length > 1) {
        this.$router.push({ name: 'spaceSelect', query: { redirect: targetPath } })
        return
      }
      const membership = memberships[0]
      Api.auth.selectTenant(membership.tenantId, ({ data }) => {
        if (data.code !== 0) return
        this.$store.commit('setTenantScope', data.data)
        this.$store.commit('setTenant', {
          id: membership.tenantId,
          name: membership.tenantName,
          currentUserRole: membership.role,
          scopeType: data.data.scopeType,
          platformMode: false
        })
        this.$router.push(targetPath)
      })
    },
    submitSearch() {
      const keyword = this.search.trim()
      if (!keyword) return
      this.$router.push({ path: '/partners', query: { q: keyword } })
    },
    showNotifications() {
      this.$message.info('目前没有需要处理的新通知。')
    },
    handleShortcut(event) {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        const input = this.$el.querySelector('.global-search input')
        if (input) input.focus()
      }
    },
    handleUserCommand(command) {
      if (command === 'logout') {
        this.$store.dispatch('logout')
      } else if (command === 'password') {
        this.passwordDialogVisible = true
      } else if (command === 'language') {
        const order = ['zh_CN', 'zh_TW', 'en', 'de', 'vi', 'pt_BR']
        const next = order[(order.indexOf(this.$i18n.locale) + 1) % order.length]
        import('@/i18n').then(({ changeLanguage }) => changeLanguage(next))
      } else if (command === 'about') {
        this.$router.push('/about')
      }
    },
    returnToPlatform() {
      Api.auth.logoutScope(() => {
        this.$store.commit('clearTenantContext')
        this.$router.push('/platform')
      }, () => {
        this.$store.commit('clearTenantContext')
        this.$router.push('/platform')
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.app-shell {
  width: 100%;
  min-height: 100vh;
  box-sizing: border-box;
  display: grid;
  grid-template-columns: 264px minmax(0, 1fr);
  background: #f4f7fb;
  color: #15223c;
}

.app-sidebar {
  position: fixed;
  inset: 0 auto 0 0;
  z-index: 2100;
  width: 264px;
  box-sizing: border-box;
  padding: 24px 18px 18px;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
  background: #fff;
  border-right: 1px solid #e8ecf2;
}

.sidebar-close,
.mobile-menu-button,
.nav-overlay {
  border: 0;
  font: inherit;
}

.sidebar-close {
  display: none;
  position: absolute;
  top: 18px;
  right: 16px;
  width: 32px;
  height: 32px;
  place-items: center;
  color: #738095;
  border-radius: 9px;
  background: #f2f5f9;
  cursor: pointer;
}

.mobile-menu-button {
  display: none;
  width: 36px;
  height: 36px;
  margin-right: 9px;
  flex: none;
  place-items: center;
  color: #526178;
  border: 1px solid #e4e9f0;
  border-radius: 10px;
  background: #fff;
  font-size: 16px;
  cursor: pointer;
}

.nav-overlay {
  position: fixed;
  inset: 0;
  z-index: 2110;
  background: rgba(16, 26, 45, .38);
  backdrop-filter: blur(2px);
}

.brand-button,
.space-switcher,
.nav-item,
.icon-button,
.user-button,
.attribution {
  border: 0;
  font: inherit;
  cursor: pointer;
}

.brand-button {
  height: 42px;
  padding: 0 8px;
  display: flex;
  align-items: center;
  gap: 11px;
  background: transparent;
  color: #15223c;
  font-size: 18px;
  font-weight: 750;
  letter-spacing: -.03em;
}

.brand-mark {
  position: relative;
  width: 37px;
  height: 37px;
  flex: none;
  border-radius: 13px;
  background: #14213d;
}

.brand-mark::before,
.brand-mark::after {
  content: "";
  position: absolute;
  border-radius: 50%;
}

.brand-mark::before {
  left: 13px;
  top: 13px;
  width: 11px;
  height: 11px;
  background: #38c7a3;
  box-shadow: 0 0 0 5px rgba(56, 199, 163, .16);
}

.brand-mark::after {
  left: 23px;
  top: 18px;
  width: 4px;
  height: 4px;
  background: #ff9b72;
}

.space-switcher {
  margin: 24px 0 20px;
  padding: 12px;
  display: flex;
  align-items: center;
  gap: 10px;
  text-align: left;
  border: 1px solid #e8ecf2;
  border-radius: 15px;
  background: #fbfcfe;
}

.space-avatar {
  width: 34px;
  height: 34px;
  flex: none;
  display: grid;
  place-items: center;
  color: #fff;
  border-radius: 11px;
  background: linear-gradient(145deg, #6e91ff, #38c7a3);
  font-size: 14px;
  font-weight: 750;
}

.space-copy,
.user-copy {
  min-width: 0;
  display: flex;
  flex: 1;
  flex-direction: column;
}

.space-copy b,
.user-copy b {
  overflow: hidden;
  color: #263550;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.space-copy small,
.user-copy small {
  margin-top: 3px;
  color: #8791a2;
  font-size: 12px;
}

.space-switcher > i {
  color: #9aa3b1;
  font-size: 12px;
}

.nav-group {
  margin-bottom: 21px;
}

.nav-group > p {
  margin: 0 10px 8px;
  color: #9da6b5;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: .1em;
}

.nav-item {
  width: 100%;
  height: 42px;
  margin-bottom: 3px;
  padding: 0 12px;
  display: flex;
  align-items: center;
  gap: 11px;
  color: #667287;
  background: transparent;
  border-radius: 12px;
  font-size: 14px;
  font-weight: 600;
  text-align: left;
}

.nav-item:hover {
  color: #2f6bff;
  background: #f4f7ff;
}

.nav-item.active {
  color: #245de9;
  background: #edf3ff;
  font-weight: 700;
}

.nav-item i {
  width: 18px;
  font-size: 17px;
}

.nav-item span {
  white-space: nowrap;
}

.nav-item em {
  min-width: 22px;
  margin-left: auto;
  padding: 3px 6px;
  color: #7c8697;
  background: #edf1f7;
  border-radius: 7px;
  font-size: 12px;
  font-style: normal;
  text-align: center;
}

.sidebar-footer {
  margin-top: auto;
  padding-top: 18px;
}

.health-card {
  padding: 13px;
  display: flex;
  gap: 10px;
  border-radius: 14px;
  background: linear-gradient(145deg, #eef8f5, #edf3ff);
}

.health-dot {
  width: 8px;
  height: 8px;
  margin-top: 4px;
  flex: none;
  border-radius: 50%;
  background: #38c7a3;
  box-shadow: 0 0 0 4px rgba(56, 199, 163, .12);
}

.health-card b {
  display: block;
  color: #31435d;
  font-size: 12px;
}

.health-card small {
  display: block;
  margin-top: 4px;
  color: #7f8b9d;
  font-size: 12px;
  line-height: 1.5;
}

.attribution {
  width: 100%;
  margin-top: 12px;
  padding: 4px 2px;
  color: #a1a9b6;
  background: transparent;
  font-size: 12px;
  text-align: left;
}

.app-main {
  min-width: 0;
  min-height: 100vh;
  box-sizing: border-box;
  grid-column: 2;
}

.app-topbar {
  position: sticky;
  top: 0;
  z-index: 2000;
  height: 72px;
  box-sizing: border-box;
  padding: 0 28px;
  display: flex;
  align-items: center;
  background: rgba(255, 255, 255, .88);
  border-bottom: 1px solid #e8ecf2;
  backdrop-filter: blur(16px);
}

.breadcrumbs {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 180px;
  color: #8b94a3;
  font-size: 13px;
  text-align: left;
}

.breadcrumbs i {
  font-size: 12px;
}

.breadcrumbs b {
  color: #34445c;
  font-weight: 650;
}

.topbar-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 10px;
}

.global-search {
  width: 300px;
}

.global-search ::v-deep .el-input__inner {
  height: 38px;
  background: #f8fafc;
  border-color: #e4e9f0;
  border-radius: 11px;
  color: #4e5d73;
  font-size: 13px;
}

.global-search kbd {
  margin-right: 6px;
  padding: 2px 5px;
  color: #98a1af;
  background: #eef1f5;
  border-radius: 5px;
  font-size: 12px;
}

.icon-button {
  position: relative;
  width: 38px;
  height: 38px;
  display: grid;
  place-items: center;
  color: #677489;
  border: 1px solid #e4e9f0;
  border-radius: 11px;
  background: #fff;
  font-size: 16px;
}

.notification-dot {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #ff9b72;
}

.user-button {
  height: 42px;
  padding: 4px 9px 4px 5px;
  display: flex;
  align-items: center;
  gap: 9px;
  color: #3d4d65;
  border: 1px solid #e4e9f0;
  border-radius: 12px;
  background: #fff;
  text-align: left;
}

.user-avatar {
  width: 31px;
  height: 31px;
  flex: none;
  display: grid;
  place-items: center;
  color: #fff;
  border-radius: 50%;
  background: linear-gradient(145deg, #14213d, #38527f);
  font-size: 12px;
  font-weight: 750;
}

.user-copy small {
  margin-top: 2px;
  font-size: 12px;
}

.user-button > i {
  color: #9aa3b1;
  font-size: 12px;
}

.platform-mode-bar {
  margin: 12px 28px 0;
  padding: 10px 14px;
  display: flex;
  align-items: center;
  gap: 11px;
  color: #fff;
  border-radius: 12px;
  background: linear-gradient(100deg, #172541, #2c5ca5);
  box-shadow: 0 10px 28px rgba(25, 50, 92, .15);
}

.platform-mode-mark {
  width: 34px;
  height: 34px;
  flex: none;
  display: grid;
  place-items: center;
  color: #7de0c9;
  border-radius: 10px;
  background: rgba(255, 255, 255, .09);
}

.platform-mode-bar > div {
  min-width: 0;
  flex: 1;
}

.platform-mode-bar b,
.platform-mode-bar small {
  display: block;
}

.platform-mode-bar small {
  margin-top: 3px;
  color: rgba(255, 255, 255, .62);
  font-size: 11px;
}

.platform-mode-bar button {
  padding: 7px 10px;
  color: #fff;
  border: 1px solid rgba(255, 255, 255, .18);
  border-radius: 8px;
  background: rgba(255, 255, 255, .08);
  cursor: pointer;
}

.app-viewport {
  min-height: calc(100vh - 72px);
  padding: 26px 28px 36px;
  box-sizing: border-box;
  text-align: left;
}

/* Existing management pages keep their logic while inheriting the new shell. */
.app-viewport ::v-deep .header {
  display: none !important;
}

.app-viewport ::v-deep .welcome {
  min-width: 0;
  min-height: 0;
  height: auto;
  background: transparent;
  overflow: visible;
}

.app-viewport ::v-deep .main-wrapper {
  height: auto;
  min-height: calc(100vh - 190px);
  width: 100%;
  padding: 0 !important;
  box-sizing: border-box;
}

.app-viewport ::v-deep .operation-bar {
  padding: 0 0 14px;
}

.app-viewport ::v-deep .content-panel,
.app-viewport ::v-deep .content-area,
.app-viewport ::v-deep .el-card {
  border-radius: 18px;
}

.app-viewport ::v-deep .el-card {
  border-color: #e8ecf2;
  box-shadow: none;
}

.app-viewport ::v-deep .el-footer {
  display: none;
}

@media (max-width: 1100px) {
  .app-shell {
    grid-template-columns: 232px minmax(0, 1fr);
  }

  .app-sidebar {
    width: 232px;
  }

  .global-search {
    width: 220px;
  }

  .user-copy {
    display: none;
  }
}

@media (max-width: 760px) {
  .app-shell {
    display: block;
  }

  .app-sidebar {
    z-index: 2120;
    width: min(82vw, 300px);
    transform: translateX(-105%);
    box-shadow: 18px 0 55px rgba(24, 43, 76, .16);
    transition: transform .22s ease;
  }

  .app-sidebar.mobile-open {
    transform: translateX(0);
  }

  .sidebar-close,
  .mobile-menu-button {
    display: grid;
  }

  .app-main {
    width: 100%;
    grid-column: auto;
  }

  .app-topbar {
    height: 64px;
    padding: 0 12px;
  }

  .breadcrumbs {
    min-width: 0;
    flex: 1;
    overflow: hidden;
    white-space: nowrap;
  }

  .breadcrumbs span {
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .global-search {
    display: none;
  }

  .topbar-actions {
    gap: 6px;
  }

  .user-button {
    width: 40px;
    padding: 4px;
    justify-content: center;
  }

  .user-button > i {
    display: none;
  }

  .app-viewport {
    min-height: calc(100vh - 64px);
    padding: 18px 14px 30px;
  }

  .app-viewport ::v-deep .welcome,
  .app-viewport ::v-deep .main-wrapper,
  .app-viewport ::v-deep .content-panel,
  .app-viewport ::v-deep .content-area,
  .app-viewport ::v-deep .operation-bar {
    width: 100% !important;
    min-width: 0 !important;
  }

  .app-viewport ::v-deep .content-area {
    max-width: 100%;
    overflow-x: auto !important;
  }

  .app-viewport ::v-deep .content-panel {
    max-width: 100%;
    overflow: hidden !important;
  }
}
</style>
