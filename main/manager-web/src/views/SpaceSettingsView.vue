<template>
  <div class="settings-view">
    <header class="page-header">
      <p class="page-kicker">当前多租户边界</p>
      <h1>空间设置</h1>
      <p>空间隔离虚拟伙伴、人格、知识、声音和对话数据。当前阶段使用个人空间边界。</p>
    </header>

    <section class="settings-grid">
      <article class="space-card primary">
        <span class="space-mark">{{ initial }}</span>
        <div>
          <span class="overline">当前空间</span>
          <h2>{{ tenant.name || '我的陪伴空间' }}</h2>
          <p>空间编码：{{ tenant.code || '尚未加载' }}</p>
        </div>
        <span class="role-badge">{{ roleLabel }}</span>
      </article>

      <article class="usage-card" v-for="item in usage" :key="item.label">
        <span>{{ item.label }}</span>
        <b>{{ item.value }}</b>
        <small>{{ item.hint }}</small>
      </article>
    </section>

    <section class="detail-grid">
      <article class="settings-card">
        <div class="card-head"><b>空间身份</b><span>只读</span></div>
        <label>
          <span>空间名称</span>
          <el-input :value="tenant.name || '我的陪伴空间'" disabled />
        </label>
        <label>
          <span>我的空间身份</span>
          <el-input :value="roleLabel" disabled />
        </label>
        <p class="helper">空间重命名、转移所有权和删除空间将在后续版本提供，本阶段不开放危险操作。</p>
      </article>

      <article class="settings-card">
        <div class="card-head"><b>空间边界</b><span>正常</span></div>
        <div class="boundary-list">
          <div><i class="el-icon-s-custom"></i><span><b>虚拟伙伴</b><small>硬件终端与绑定关系只在当前空间可见</small></span></div>
          <div><i class="el-icon-user"></i><span><b>人格</b><small>性格、声音、知识与记忆由当前空间共享</small></span></div>
          <div><i class="el-icon-lock"></i><span><b>访问隔离</b><small>跨空间资源访问由后端租户上下文拦截</small></span></div>
        </div>
      </article>
    </section>
  </div>
</template>

<script>
import { mapState } from 'vuex'
import { loadPartners, requestAgents, requestMembers } from '@/utils/partners'

export default {
  name: 'SpaceSettingsView',
  data() {
    return {
      counts: { partners: 0, personas: 0, members: 0 }
    }
  },
  computed: {
    ...mapState({
      tenant: state => state.tenant
    }),
    initial() {
      return [...(this.tenant.name || '空')][0] || '空'
    },
    roleLabel() {
      return { owner: '空间所有者', admin: '管理员', member: '成员' }[this.tenant.currentUserRole] || '空间成员'
    },
    usage() {
      return [
        { label: '虚拟伙伴', value: this.counts.partners, hint: '当前空间中的硬件终端' },
        { label: '人格', value: this.counts.personas, hint: '可复用的伙伴身份' },
        { label: '空间成员', value: this.counts.members, hint: '可协作的真人账号' }
      ]
    }
  },
  mounted() {
    this.loadUsage()
  },
  methods: {
    async loadUsage() {
      const [partners, personas, members] = await Promise.all([
        loadPartners(),
        requestAgents(),
        requestMembers()
      ])
      this.counts = {
        partners: partners.length,
        personas: personas.length,
        members: members.length
      }
    }
  }
}
</script>

<style lang="scss" scoped>
.settings-view { color: #15223c; }

.page-header {
  max-width: 760px;
}

.page-kicker {
  margin: 0 0 8px;
  color: #8a94a5;
  font-size: 13px;
}

.page-header h1 {
  margin: 0;
  font-size: 31px;
  letter-spacing: -.055em;
}

.page-header p:last-child {
  margin: 9px 0 0;
  color: #7b8697;
  font-size: 14px;
  line-height: 1.7;
}

.settings-grid {
  margin-top: 24px;
  display: grid;
  grid-template-columns: 1.5fr repeat(3, .5fr);
  gap: 13px;
}

.space-card,
.usage-card,
.settings-card {
  border: 1px solid #e8ecf2;
  border-radius: 18px;
  background: #fff;
}

.space-card {
  position: relative;
  min-height: 130px;
  padding: 21px;
  display: flex;
  align-items: center;
  gap: 14px;
  overflow: hidden;
  background: linear-gradient(125deg, #edf4ff, #eefaf6);
}

.space-card::after {
  content: "";
  position: absolute;
  right: -38px;
  top: -55px;
  width: 160px;
  height: 160px;
  border: 1px solid rgba(47, 107, 255, .1);
  border-radius: 50%;
}

.space-mark {
  width: 52px;
  height: 52px;
  flex: none;
  display: grid;
  place-items: center;
  color: #fff;
  border-radius: 16px;
  background: linear-gradient(145deg, #6e91ff, #38c7a3);
  font-size: 17px;
  font-weight: 750;
}

.overline {
  color: #7a879a;
  font-size: 12px;
}

.space-card h2 {
  margin: 5px 0 0;
  font-size: 19px;
}

.space-card p {
  margin: 6px 0 0;
  color: #8994a4;
  font-size: 12px;
}

.role-badge {
  margin-left: auto;
  padding: 6px 9px;
  color: #2d7f6a;
  border-radius: 8px;
  background: rgba(255, 255, 255, .7);
  font-size: 12px;
  font-weight: 650;
}

.usage-card {
  padding: 19px;
}

.usage-card span {
  color: #8791a1;
  font-size: 12px;
}

.usage-card b {
  display: block;
  margin-top: 11px;
  font-size: 27px;
  letter-spacing: -.05em;
}

.usage-card small {
  display: block;
  margin-top: 7px;
  color: #8791a1;
  font-size: 12px;
  line-height: 1.5;
}

.detail-grid {
  margin-top: 14px;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.settings-card {
  padding: 21px;
}

.card-head {
  margin-bottom: 16px;
  display: flex;
  justify-content: space-between;
}

.card-head b { font-size: 15px; }
.card-head span { color: #8c96a5; font-size: 12px; }

.settings-card label {
  margin-bottom: 15px;
  display: block;
}

.settings-card label > span {
  display: block;
  margin-bottom: 8px;
  color: #59677b;
  font-size: 12px;
  font-weight: 650;
  text-align: left;
}

.settings-card .el-input__inner {
  height: 42px;
  border-radius: 10px;
  background: #f8fafc;
}

.helper {
  margin: 0;
  color: #929baa;
  font-size: 12px;
  line-height: 1.7;
}

.boundary-list {
  display: grid;
  gap: 10px;
}

.boundary-list > div {
  padding: 11px;
  display: flex;
  align-items: flex-start;
  gap: 10px;
  border-radius: 11px;
  background: #f7f9fc;
}

.boundary-list i {
  width: 20px;
  color: #2f6bff;
  font-size: 15px;
}

.boundary-list b {
  display: block;
  color: #44546c;
  font-size: 12px;
}

.boundary-list small {
  display: block;
  margin-top: 4px;
  color: #8b95a4;
  font-size: 12px;
}

@media (max-width: 1000px) {
  .settings-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .space-card {
    grid-column: 1 / -1;
  }

  .detail-grid {
    grid-template-columns: 1fr;
  }
}
</style>
