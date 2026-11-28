<template>
  <div class="home-view">
    <header class="page-header">
      <div>
        <p class="page-kicker">{{ formattedDate }}</p>
        <h1>{{ greeting }}，{{ displayName }}</h1>
        <p>{{ statusSummary }}</p>
      </div>
      <el-button type="primary" class="primary-action" @click="addPartnerVisible = true">
        <i class="el-icon-plus"></i>
        添加虚拟伙伴
      </el-button>
    </header>

    <div v-if="loading" class="home-skeleton">
      <el-skeleton :rows="3" animated />
    </div>

    <template v-else>
      <div class="overview-grid">
        <section class="status-card" :class="{ empty: !featuredPartner }">
          <template v-if="featuredPartner">
            <span class="status-chip">
              <i :class="{ offline: !featuredPartner.online }"></i>
              {{ featuredPartner.online ? '一切顺利' : '等待连接' }}
            </span>
            <h2>{{ featuredPartner.name }} {{ featuredPartner.online ? '正在等待你的下一句话' : '暂时离线' }}</h2>
            <p>
              当前人格：<b>{{ featuredPartner.personaName }}</b>
              · {{ featuredPartner.board || '虚拟伙伴终端' }}
              · 最近连接 {{ formatRelativeTime(featuredPartner.lastConnectedAt) }}
            </p>
            <div class="status-actions">
              <el-button type="primary" @click="openPartner(featuredPartner)">管理伙伴</el-button>
              <el-button @click="openChat(featuredPartner)">查看对话</el-button>
            </div>
            <div class="status-visual" aria-hidden="true">
              <span class="orbit"></span>
              <span class="orb"></span>
              <span class="voice-note">
                <b>{{ featuredPartner.personaName }}</b>
                {{ personaExcerpt(featuredPartner.persona, 28) }}
              </span>
            </div>
          </template>
          <template v-else>
            <span class="status-chip"><i class="offline"></i>等待第一个伙伴</span>
            <h2>接入一个终端，让陪伴开始</h2>
            <p>添加虚拟伙伴，为它选择人格，然后完成第一次对话。</p>
            <div class="status-actions">
              <el-button type="primary" @click="addPartnerVisible = true">添加虚拟伙伴</el-button>
              <el-button @click="$router.push('/personas')">先创建人格</el-button>
            </div>
          </template>
        </section>

        <section class="quick-card">
          <div class="section-head">
            <b>快捷开始</b>
          </div>
          <button class="quick-item" type="button" @click="addPartnerVisible = true">
            <span class="quick-icon blue">＋</span>
            <span><b>添加虚拟伙伴</b><small>接入终端、命名并分配人格</small></span>
            <i class="el-icon-arrow-right"></i>
          </button>
          <button class="quick-item" type="button" @click="$router.push('/personas')">
            <span class="quick-icon mint">◇</span>
            <span><b>创建人格</b><small>设置性格、声音、记忆与能力</small></span>
            <i class="el-icon-arrow-right"></i>
          </button>
          <button v-if="canInviteMembers" class="quick-item" type="button" @click="$router.push('/members')">
            <span class="quick-icon warm">◎</span>
            <span><b>邀请空间成员</b><small>与家人或同事一起管理</small></span>
            <i class="el-icon-arrow-right"></i>
          </button>
        </section>
      </div>

      <section class="metric-grid">
        <article class="metric-card">
          <span>虚拟伙伴</span>
          <b>{{ partners.length }}</b>
          <small>当前空间共有 {{ partners.length }} 个终端</small>
        </article>
        <article class="metric-card">
          <span>在线伙伴</span>
          <b>{{ onlineCount }} / {{ partners.length }}</b>
          <small>{{ Math.max(0, partners.length - onlineCount) }} 个处于离线状态</small>
        </article>
        <article class="metric-card">
          <span>人格</span>
          <b>{{ agents.length }}</b>
          <small>{{ assignedPersonaCount }} 个正在使用</small>
        </article>
        <article v-if="canViewMemberStats" class="metric-card">
          <span>空间成员</span>
          <b>{{ members.length }}</b>
          <small>{{ tenantRoleLabel }}正在管理这个空间</small>
        </article>
      </section>

      <div class="content-grid">
        <section>
          <div class="section-head line-head">
            <b>我的伙伴</b>
            <button type="button" @click="$router.push('/partners')">查看全部 {{ partners.length }} 个</button>
          </div>
          <div v-if="recentPartners.length" class="partner-grid">
            <article
              v-for="(partner, index) in recentPartners"
              :key="partner.deviceId"
              class="partner-card"
              :class="{ active: index === 0 && partner.online }"
              @click="openPartner(partner)"
            >
              <div class="partner-card-head">
                <span class="partner-orb" :style="orbStyle(index)">{{ partnerInitial(partner.name) }}</span>
                <div>
                  <h3>{{ partner.name }}</h3>
                  <p>{{ partner.personaName }}</p>
                </div>
                <span class="partner-state" :class="{ offline: !partner.online }">
                  <i></i>{{ partner.statusLabel }}
                </span>
              </div>
              <p class="partner-description">{{ personaExcerpt(partner.persona, 58) }}</p>
              <div class="partner-meta">
                <span>{{ partner.board || '终端设备' }}</span>
                <span>{{ formatRelativeTime(partner.lastConnectedAt) }}</span>
              </div>
              <div class="partner-actions" @click.stop>
                <button type="button" @click="openPartner(partner)">管理伙伴</button>
                <button type="button" @click="openChat(partner)">查看对话</button>
              </div>
            </article>
          </div>
          <div v-else class="empty-panel">
            <span class="empty-icon">◇</span>
            <h3>还没有虚拟伙伴</h3>
            <p>接入第一个终端，为它选择人格，就可以开始对话。</p>
            <el-button type="primary" @click="addPartnerVisible = true">添加虚拟伙伴</el-button>
          </div>
        </section>

        <section class="activity-card">
          <div class="section-head line-head">
            <b>最近动态</b>
            <button type="button" @click="$router.push('/partners')">全部</button>
          </div>
          <div class="timeline">
            <div v-for="item in activities" :key="item.id" class="activity-item">
              <span class="activity-dot" :class="item.type"><i :class="item.icon"></i></span>
              <div>
                <b>{{ item.title }}</b>
                <small>{{ item.description }}</small>
              </div>
            </div>
            <p v-if="!activities.length" class="timeline-empty">添加伙伴后，这里会显示最近的连接与互动。</p>
          </div>
        </section>
      </div>
    </template>

    <AddPartnerDialog :visible.sync="addPartnerVisible" @refresh="loadData" />
    <ChatHistoryDialog
      :visible.sync="chatVisible"
      :agent-id="chatAgentId"
      :agent-name="chatAgentName"
    />
  </div>
</template>

<script>
import { mapState } from 'vuex'
import AddPartnerDialog from '@/components/AddPartnerDialog.vue'
import ChatHistoryDialog from '@/components/ChatHistoryDialog.vue'
import {
  formatRelativeTime,
  loadPartners,
  partnerInitial,
  personaExcerpt,
  requestAgents,
  requestMembers
} from '@/utils/partners'

export default {
  name: 'HomeView',
  components: { AddPartnerDialog, ChatHistoryDialog },
  data() {
    return {
      loading: true,
      partners: [],
      agents: [],
      members: [],
      addPartnerVisible: false,
      chatVisible: false,
      chatAgentId: '',
      chatAgentName: ''
    }
  },
  computed: {
    ...mapState({
      userInfo: state => state.userInfo,
      tenant: state => state.tenant
    }),
    displayName() {
      return this.userInfo.username || '朋友'
    },
    greeting() {
      const hour = new Date().getHours()
      if (hour < 6) return '夜深了'
      if (hour < 12) return '早上好'
      if (hour < 18) return '下午好'
      return '晚上好'
    },
    formattedDate() {
      return new Date().toLocaleDateString('zh-CN', {
        year: 'numeric',
        month: 'long',
        day: 'numeric',
        weekday: 'long'
      })
    },
    onlineCount() {
      return this.partners.filter(partner => partner.online).length
    },
    assignedPersonaCount() {
      return new Set(this.partners.map(partner => partner.agentId).filter(Boolean)).size
    },
    featuredPartner() {
      return this.partners.find(partner => partner.online) || this.partners[0] || null
    },
    recentPartners() {
      return this.partners.slice(0, 3)
    },
    statusSummary() {
      if (!this.partners.length) return '还没有虚拟伙伴，添加一个终端就可以开始。'
      const offline = this.partners.length - this.onlineCount
      return offline
        ? `今天有 ${this.onlineCount} 个虚拟伙伴在线，${offline} 个暂时离线。`
        : `今天有 ${this.onlineCount} 个虚拟伙伴在线，一切正常。`
    },
    tenantRoleLabel() {
      const labels = { owner: '所有者', admin: '管理员', member: '成员' }
      return labels[this.tenant.currentUserRole] || '成员'
    },
    canInviteMembers() {
      return this.$store.state.tenantScope?.scopeType === 'platform_scope' ||
        (this.$store.state.tenantScope?.scopeType === 'member_scope' &&
          this.tenant.currentUserRole === 'owner')
    },
    canViewMemberStats() {
      return this.$store.state.tenantScope?.scopeType === 'platform_scope' ||
        this.tenant.currentUserRole === 'owner' ||
        this.tenant.currentUserRole === 'admin'
    },
    activities() {
      const items = this.partners.slice(0, 4).map((partner, index) => ({
        id: `partner-${partner.deviceId}`,
        type: partner.online ? 'success' : 'neutral',
        icon: partner.online ? 'el-icon-connection' : 'el-icon-remove-outline',
        title: `${partner.name}${partner.online ? '当前在线' : '当前离线'}`,
        description: `${partner.personaName} · ${formatRelativeTime(partner.lastConnectedAt)}`
      }))
      if (this.canViewMemberStats && this.members.length > 1) {
        items.push({
          id: 'members',
          type: 'warm',
          icon: 'el-icon-user',
          title: `空间共有 ${this.members.length} 位成员`,
          description: '成员可以协作管理伙伴与人格'
        })
      }
      return items
    }
  },
  mounted() {
    this.loadData()
  },
  methods: {
    formatRelativeTime,
    partnerInitial,
    personaExcerpt,
    async loadData() {
      this.loading = true
      const membersRequest = this.canViewMemberStats
        ? requestMembers()
        : Promise.resolve([])
      const [partners, agents, members] = await Promise.all([
        loadPartners(),
        requestAgents(),
        membersRequest
      ])
      this.partners = partners
      this.agents = agents
      this.members = members
      this.loading = false
    },
    openPartner(partner) {
      this.$router.push({
        path: `/partners/${partner.deviceId}`,
        query: { agentId: partner.agentId || '' }
      })
    },
    openChat(partner) {
      if (!partner.agentId) {
        this.$message.warning('这个伙伴还没有分配人格。')
        return
      }
      this.chatAgentId = partner.agentId
      this.chatAgentName = partner.name
      this.chatVisible = true
    },
    orbStyle(index) {
      const palettes = [
        'linear-gradient(145deg,#dffaf2,#b8cbff)',
        'linear-gradient(145deg,#ffe4d8,#ffb08a)',
        'linear-gradient(145deg,#e3e9ff,#aabfff)'
      ]
      return { background: palettes[index % palettes.length] }
    }
  }
}
</script>

<style lang="scss" scoped>
.home-view {
  color: #15223c;
}

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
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
}

.primary-action {
  height: 42px;
  padding: 0 18px;
  border-radius: 11px;
  font-size: 14px;
  font-weight: 700;
  box-shadow: 0 10px 24px rgba(47, 107, 255, .22);
}

.home-skeleton {
  margin-top: 24px;
  padding: 30px;
  border-radius: 20px;
  background: #fff;
}

.overview-grid {
  margin-top: 24px;
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(280px, .75fr);
  gap: 15px;
}

.status-card {
  position: relative;
  min-height: 228px;
  padding: 26px;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, .85);
  border-radius: 22px;
  background:
    radial-gradient(circle at 81% 32%, rgba(107, 229, 204, .25), transparent 22%),
    linear-gradient(120deg, #eef5ff, #effaf6);
}

.status-card::after {
  content: "";
  position: absolute;
  right: -10px;
  bottom: -92px;
  width: 310px;
  height: 310px;
  border: 1px solid rgba(47, 107, 255, .1);
  border-radius: 50%;
  box-shadow: 0 0 0 45px rgba(47, 107, 255, .025), 0 0 0 90px rgba(47, 107, 255, .018);
}

.status-chip {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 6px 10px;
  color: #4e6078;
  border-radius: 999px;
  background: rgba(255, 255, 255, .72);
  font-size: 12px;
  font-weight: 700;
}

.status-chip i,
.partner-state i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #38c7a3;
  box-shadow: 0 0 0 4px rgba(56, 199, 163, .12);
}

.status-chip i.offline,
.partner-state.offline i {
  background: #a3adba;
  box-shadow: none;
}

.status-card h2 {
  max-width: 450px;
  margin: 18px 0 8px;
  font-size: 27px;
  letter-spacing: -.05em;
}

.status-card p {
  max-width: 450px;
  margin: 0;
  color: #6c798d;
  font-size: 13px;
  line-height: 1.7;
}

.status-actions {
  margin-top: 22px;
  display: flex;
  gap: 9px;
}

.status-actions .el-button {
  height: 36px;
  padding: 0 14px;
  border-radius: 10px;
  font-size: 13px;
}

.status-visual {
  position: absolute;
  right: 35px;
  top: 36px;
  width: 210px;
  height: 150px;
}

.status-visual .orb {
  position: absolute;
  right: 38px;
  top: 15px;
  width: 112px;
  height: 112px;
  border-radius: 50%;
  background:
    radial-gradient(circle at 31% 24%, rgba(255, 255, 255, .94), transparent 20%),
    linear-gradient(145deg, #8ae7d4, #5c86f1 57%, #746ce7);
  box-shadow: 0 24px 50px rgba(67, 108, 218, .26);
}

.status-visual .orbit {
  position: absolute;
  right: -12px;
  top: 38px;
  width: 210px;
  height: 78px;
  border: 1px solid rgba(47, 107, 255, .16);
  border-radius: 50%;
  transform: rotate(-16deg);
}

.voice-note {
  position: absolute;
  right: -2px;
  bottom: 2px;
  padding: 9px 11px;
  color: #6a788d;
  border-radius: 11px;
  background: rgba(255, 255, 255, .84);
  box-shadow: 0 12px 30px rgba(49, 78, 124, .1);
  font-size: 12px;
}

.voice-note b {
  display: block;
  margin-bottom: 3px;
  color: #22324e;
  font-size: 12px;
}

.quick-card {
  padding: 21px;
  border: 1px solid #e8ecf2;
  border-radius: 22px;
  background: #fff;
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.section-head b {
  font-size: 15px;
}

.section-head button {
  padding: 0;
  color: #2f6bff;
  border: 0;
  background: transparent;
  font-size: 12px;
  font-weight: 650;
  cursor: pointer;
}

.quick-item {
  width: 100%;
  min-height: 56px;
  display: flex;
  align-items: center;
  gap: 11px;
  color: #47566e;
  border: 0;
  border-bottom: 1px solid #f0f2f6;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.quick-item:last-child {
  border-bottom: 0;
}

.quick-icon {
  width: 32px;
  height: 32px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 9px;
  font-size: 14px;
  font-weight: 750;
}

.quick-icon.blue { color: #2f6bff; background: #edf3ff; }
.quick-icon.mint { color: #229c7b; background: #eaf9f4; }
.quick-icon.warm { color: #ce7f58; background: #fff2eb; }

.quick-item > span:nth-child(2) {
  display: flex;
  flex: 1;
  flex-direction: column;
}

.quick-item b {
  font-size: 13px;
}

.quick-item small {
  margin-top: 4px;
  color: #929baa;
  font-size: 12px;
}

.quick-item > i {
  color: #a2aab7;
  font-size: 12px;
}

.metric-grid {
  margin-top: 15px;
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 13px;
}

.metric-card {
  padding: 17px 18px;
  border: 1px solid #e8ecf2;
  border-radius: 16px;
  background: #fff;
}

.metric-card span {
  color: #8791a1;
  font-size: 12px;
}

.metric-card b {
  display: block;
  margin-top: 8px;
  font-size: 25px;
  letter-spacing: -.05em;
}

.metric-card small {
  display: block;
  margin-top: 6px;
  color: #5c9b86;
  font-size: 12px;
}

.content-grid {
  margin-top: 22px;
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(260px, .55fr);
  gap: 15px;
}

.line-head {
  margin-bottom: 12px;
}

.partner-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.partner-card {
  min-height: 205px;
  padding: 17px;
  border: 1px solid #e8ecf2;
  border-radius: 18px;
  background: #fff;
  cursor: pointer;
  transition: transform .18s ease, box-shadow .18s ease, border-color .18s ease;
}

.partner-card:hover,
.partner-card.active {
  border-color: rgba(47, 107, 255, .28);
  box-shadow: 0 14px 32px rgba(47, 107, 255, .07);
  transform: translateY(-2px);
}

.partner-card-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.partner-orb {
  width: 42px;
  height: 42px;
  flex: none;
  display: grid;
  place-items: center;
  color: #52627f;
  border-radius: 13px;
  font-size: 14px;
  font-weight: 750;
}

.partner-card-head > div {
  min-width: 0;
  flex: 1;
}

.partner-card h3 {
  margin: 0;
  overflow: hidden;
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.partner-card-head p {
  margin: 4px 0 0;
  color: #8c96a6;
  font-size: 12px;
}

.partner-state {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #4d8977;
  font-size: 12px;
}

.partner-description {
  height: 34px;
  margin: 16px 0 12px;
  overflow: hidden;
  color: #8a94a3;
  font-size: 12px;
  line-height: 1.65;
}

.partner-meta {
  display: flex;
  justify-content: space-between;
  color: #9aa3b1;
  font-size: 12px;
}

.partner-actions {
  margin-top: 14px;
  padding-top: 12px;
  display: flex;
  justify-content: space-between;
  border-top: 1px solid #f0f2f6;
}

.partner-actions button {
  padding: 0;
  color: #2f6bff;
  border: 0;
  background: transparent;
  font-size: 12px;
  font-weight: 650;
  cursor: pointer;
}

.partner-actions button:last-child {
  color: #7d899c;
}

.activity-card {
  padding: 19px;
  border: 1px solid #e8ecf2;
  border-radius: 18px;
  background: #fff;
}

.timeline {
  margin-top: 13px;
}

.activity-item {
  display: grid;
  grid-template-columns: 27px minmax(0, 1fr);
  gap: 10px;
  padding-bottom: 15px;
  position: relative;
}

.activity-item:not(:last-child)::before {
  content: "";
  position: absolute;
  left: 13px;
  top: 24px;
  width: 1px;
  height: calc(100% - 10px);
  background: #eef1f5;
}

.activity-dot {
  width: 27px;
  height: 27px;
  display: grid;
  place-items: center;
  border-radius: 8px;
  font-size: 12px;
}

.activity-dot.success { color: #219a79; background: #eaf9f4; }
.activity-dot.neutral { color: #7b8799; background: #f1f4f8; }
.activity-dot.warm { color: #cf8059; background: #fff2eb; }

.activity-item b {
  display: block;
  color: #3e4d64;
  font-size: 12px;
  line-height: 1.5;
}

.activity-item small {
  display: block;
  margin-top: 3px;
  color: #98a1ae;
  font-size: 12px;
  line-height: 1.5;
}

.timeline-empty {
  color: #98a1ae;
  font-size: 12px;
  line-height: 1.7;
}

.empty-panel {
  padding: 38px 25px;
  border: 1px dashed #dce3ed;
  border-radius: 18px;
  background: rgba(255, 255, 255, .72);
  text-align: center;
}

.empty-icon {
  width: 42px;
  height: 42px;
  display: grid;
  place-items: center;
  margin: 0 auto 12px;
  color: #2f6bff;
  border-radius: 13px;
  background: #edf3ff;
  font-size: 18px;
}

.empty-panel h3 {
  margin: 0;
  font-size: 16px;
}

.empty-panel p {
  margin: 8px 0 17px;
  color: #8791a1;
  font-size: 13px;
}

@media (max-width: 1180px) {
  .overview-grid,
  .content-grid {
    grid-template-columns: 1fr;
  }

  .partner-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .page-header {
    align-items: flex-start;
    gap: 16px;
    flex-direction: column;
  }

  .metric-grid,
  .partner-grid {
    grid-template-columns: 1fr;
  }

  .status-visual {
    display: none;
  }
}
</style>
