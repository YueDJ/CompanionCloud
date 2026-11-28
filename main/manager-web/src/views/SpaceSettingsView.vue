<template>
  <div class="settings-view">
    <header class="page-header">
      <p class="page-kicker">空间信息与使用情况</p>
      <h1>空间设置</h1>
      <p>查看当前空间的基础信息和使用情况。</p>
    </header>

    <section class="settings-grid" :class="{ 'with-members': canViewMemberStats }">
      <article class="space-card primary">
        <span class="space-mark">{{ initial }}</span>
        <div>
          <span class="overline">当前空间</span>
          <h2>{{ tenant.name || '我的陪伴空间' }}</h2>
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
        <div class="identity-list">
          <div class="identity-row">
            <span>空间名称</span>
            <strong>{{ tenant.name || '我的陪伴空间' }}</strong>
            <el-tooltip content="如需修改空间名称，请联系平台管理员" placement="top">
              <i class="el-icon-warning-outline identity-help" aria-label="空间名称修改说明"></i>
            </el-tooltip>
          </div>
          <div class="identity-row">
            <span>我的空间身份</span>
            <strong>{{ roleLabel }}</strong>
          </div>
        </div>
      </article>
    </section>

    <section v-if="canManageDeletion" class="danger-zone">
      <div>
        <span class="danger-kicker">危险操作</span>
        <h2>删除这个空间</h2>
        <p v-if="deletionStatus.jobStatus">
          当前状态：{{ deletionStatus.jobStatus }} · 计划删除时间：{{ formatDate(deletionStatus.deleteAfter) }}
          <span v-if="deletionStatus.lastError"> · {{ deletionStatus.lastError }}</span>
        </p>
        <p v-else>提交申请后进入 7 天冷静期，由平台超级管理员审批并执行可重试的异步清理。</p>
      </div>
      <div class="danger-actions">
        <el-button v-if="deletionStatus.jobStatus === 'pending'" @click="cancelDeletion">取消删除申请</el-button>
        <template v-else-if="!deletionStatus.jobStatus">
          <el-input v-model="deleteReason" placeholder="申请原因（可选）" />
          <el-button type="danger" :loading="deleting" @click="requestDeletion">提交删除申请</el-button>
        </template>
      </div>
    </section>
  </div>
</template>

<script>
import { mapState } from 'vuex'
import { loadPartners, requestAgents, requestMembers } from '@/utils/partners'
import Api from '@/apis/api'

export default {
  name: 'SpaceSettingsView',
  data() {
    return {
      counts: { partners: 0, personas: 0, members: 0 },
      deletionStatus: {},
      deleteReason: '',
      deleting: false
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
    canManageDeletion() {
      return this.$store.state.tenantScope?.scopeType === 'member_scope' &&
        this.tenant.currentUserRole === 'owner'
    },
    canViewMemberStats() {
      return this.$store.state.tenantScope?.scopeType === 'platform_scope' ||
        this.tenant.currentUserRole === 'owner' ||
        this.tenant.currentUserRole === 'admin'
    },
    usage() {
      const items = [
        { label: '虚拟伙伴', value: this.counts.partners, hint: '当前空间中的硬件终端' },
        { label: '人格', value: this.counts.personas, hint: '可复用的伙伴身份' }
      ]
      if (this.canViewMemberStats) {
        items.push({ label: '空间成员', value: this.counts.members, hint: '可协作的真人账号' })
      }
      return items
    }
  },
  mounted() {
    this.loadUsage()
    if (this.canManageDeletion) this.loadDeletionStatus()
  },
  methods: {
    async loadUsage() {
      const membersRequest = this.canViewMemberStats
        ? requestMembers()
        : Promise.resolve([])
      const [partners, personas, members] = await Promise.all([
        loadPartners(),
        requestAgents(),
        membersRequest
      ])
      this.counts = {
        partners: partners.length,
        personas: personas.length,
        members: members.length
      }
    },
    loadDeletionStatus() {
      Api.tenant.deletionStatus(({ data }) => {
        if (data.code === 0) this.deletionStatus = data.data || {}
      })
    },
    formatDate(value) {
      return value ? new Date(value).toLocaleString('zh-CN') : '待平台审批'
    },
    requestDeletion() {
      this.$confirm(`提交「${this.tenant.name}」删除申请？冷静期内可以取消。`, '删除空间', {
        type: 'warning',
        confirmButtonText: '提交申请'
      }).then(() => {
        this.deleting = true
        Api.tenant.requestDeletion(this.deleteReason, ({ data }) => {
          this.deleting = false
          if (data.code === 0) {
            this.deletionStatus = data.data
            this.$message.success('删除申请已提交')
          }
        }, (err) => {
          this.deleting = false
          this.$message.error(err?.data?.msg || '删除申请失败')
        })
      })
    },
    cancelDeletion() {
      Api.tenant.cancelDeletion(({ data }) => {
        if (data.code === 0) {
          this.deletionStatus = data.data
          this.$message.success('删除申请已取消')
        }
      })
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
  grid-template-columns: minmax(240px, 1.5fr) repeat(2, minmax(130px, .65fr));
  gap: 13px;
}

.settings-grid.with-members {
  grid-template-columns: minmax(240px, 1.5fr) repeat(3, minmax(130px, .65fr));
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
  grid-template-columns: minmax(0, 1fr);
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

.identity-list {
  display: grid;
  gap: 1px;
  overflow: hidden;
  border: 1px solid #edf0f5;
  border-radius: 12px;
  background: #edf0f5;
}

.identity-row {
  min-height: 48px;
  padding: 0 14px;
  display: flex;
  align-items: center;
  gap: 10px;
  background: #fff;
}

.identity-row > span {
  width: 112px;
  flex: none;
  color: #7c8798;
  font-size: 12px;
}

.identity-row strong {
  color: #34445c;
  font-size: 13px;
  font-weight: 650;
}

.identity-help {
  margin-left: auto;
  color: #8c98aa;
  font-size: 15px;
  cursor: help;
}

.danger-zone {
  margin-top: 14px;
  padding: 21px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  border: 1px solid #f0dada;
  border-radius: 18px;
  background: #fffafa;
}

.danger-kicker {
  color: #bd5555;
  font-size: 12px;
  font-weight: 750;
}

.danger-zone h2 {
  margin: 6px 0;
  font-size: 18px;
}

.danger-zone p {
  margin: 0;
  color: #8a7777;
  font-size: 12px;
  line-height: 1.65;
}

.danger-actions {
  min-width: 310px;
  display: flex;
  gap: 8px;
}

@media (max-width: 1000px) {
  .settings-grid,
  .settings-grid.with-members {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .space-card {
    grid-column: 1 / -1;
  }

  .detail-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 800px) {
  .danger-zone {
    align-items: flex-start;
    flex-direction: column;
  }

  .danger-actions {
    min-width: 0;
    width: 100%;
  }
}
</style>
