<template>
  <div class="select-page">
    <section class="select-card">
      <header>
        <span class="eyebrow">COMPANIONCLOUD</span>
        <h1>选择一个空间</h1>
        <p>你的账号加入了多个空间。每次进入只获得所选空间的短期权限。</p>
      </header>
      <div v-if="loading" class="loading"><el-skeleton :rows="4" animated /></div>
      <div v-else class="space-list">
        <button
          v-for="space in memberships"
          :key="space.tenantId"
          type="button"
          class="space-card"
          @click="selectSpace(space)"
        >
          <span class="space-avatar">{{ initial(space.tenantName) }}</span>
          <span class="space-copy">
            <b>{{ space.tenantName }}</b>
            <small>{{ roleLabel(space.role) }} · {{ space.tenantId }}</small>
          </span>
          <i class="el-icon-arrow-right"></i>
        </button>
      </div>
      <button type="button" class="text-button" @click="logout">退出登录</button>
    </section>
  </div>
</template>

<script>
import Api from '@/apis/api'
import { emptyMembershipRoute, safeMemberRedirect } from '@/utils/navigationPolicy'

export default {
  name: 'SpaceSelectView',
  data() {
    return { memberships: [], loading: true }
  },
  mounted() {
    Api.auth.getContext(({ data }) => {
      this.loading = false
      if (data.code === 0 && data.data) {
        this.memberships = data.data.memberships || []
        this.$store.commit('setAuthContext', data.data)
        if (data.data.currentScope) {
          this.$store.commit('setTenantScope', data.data.currentScope)
          this.$router.replace('/home')
          return
        }
        if (this.memberships.length === 0) {
          this.$router.replace(emptyMembershipRoute(data.data.platformAdmin))
        }
      }
    }, () => { this.loading = false })
  },
  methods: {
    initial(name) {
      return [...(name || '空')][0] || '空'
    },
    roleLabel(role) {
      return { owner: '所有者', admin: '管理员', member: '成员' }[role] || '成员'
    },
    selectSpace(space) {
      Api.auth.selectTenant(space.tenantId, ({ data }) => {
        if (data.code !== 0) return
        this.$store.commit('setTenantScope', data.data)
        this.$store.commit('setTenant', {
          id: space.tenantId,
          name: space.tenantName,
          currentUserRole: space.role,
          scopeType: data.data.scopeType,
          platformMode: false
        })
        this.$router.replace(safeMemberRedirect(this.$route.query.redirect))
      })
    },
    logout() {
      this.$store.dispatch('logout')
    }
  }
}
</script>

<style lang="scss" scoped>
.select-page {
  min-height: 100vh;
  padding: 30px;
  display: grid;
  place-items: center;
  background: radial-gradient(circle at 20% 20%, #e5f6f1, transparent 30%), #eef3fa;
  color: #15223c;
}

.select-card {
  width: min(650px, 100%);
  padding: 38px;
  border: 1px solid #e4e9f1;
  border-radius: 26px;
  background: #fff;
  box-shadow: 0 30px 80px rgba(35, 62, 112, .12);
}

.eyebrow {
  color: #2f6bff;
  font-size: 12px;
  font-weight: 750;
  letter-spacing: .12em;
}

h1 { margin: 12px 0 8px; font-size: 34px; letter-spacing: -.06em; }
header p { margin: 0 0 25px; color: #7b8799; font-size: 14px; line-height: 1.7; }
.space-list { display: grid; gap: 10px; }

.space-card {
  width: 100%;
  padding: 16px;
  display: flex;
  align-items: center;
  gap: 13px;
  color: #25354f;
  border: 1px solid #e6ebf2;
  border-radius: 14px;
  background: #fbfcfe;
  text-align: left;
  cursor: pointer;
}

.space-card:hover { border-color: #b8cafb; background: #f5f8ff; }
.space-avatar {
  width: 43px; height: 43px; flex: none; display: grid; place-items: center;
  color: #fff; border-radius: 13px; background: linear-gradient(145deg, #4167d8, #3bc3a0);
}
.space-copy { flex: 1; min-width: 0; }
.space-copy b { display: block; font-size: 14px; }
.space-copy small { display: block; margin-top: 5px; color: #8994a6; font-size: 12px; }
.text-button { margin-top: 22px; border: 0; background: transparent; color: #7d899b; cursor: pointer; }
</style>
