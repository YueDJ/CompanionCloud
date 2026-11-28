<template>
  <div class="partners-view">
    <header class="page-header">
      <div>
        <p class="page-kicker">虚拟伙伴 · 硬件终端</p>
        <h1>我的伙伴</h1>
        <p>{{ subTitle }}</p>
      </div>
      <el-button type="primary" class="primary-action" @click="addPartnerVisible = true">
        <i class="el-icon-plus"></i>
        添加虚拟伙伴
      </el-button>
    </header>

    <section class="toolbar">
      <div class="filter-tabs">
        <button
          v-for="filter in filters"
          :key="filter.value"
          type="button"
          :class="{ active: activeFilter === filter.value }"
          @click="activeFilter = filter.value"
        >
          {{ filter.label }}
          <span>{{ countByFilter(filter.value) }}</span>
        </button>
      </div>
      <el-input
        v-model="keyword"
        class="partner-search"
        prefix-icon="el-icon-search"
        placeholder="搜索伙伴、人格或终端"
        clearable
      />
    </section>

    <div v-if="loading" class="loading-panel">
      <el-skeleton :rows="5" animated />
    </div>

    <div v-else-if="filteredPartners.length" class="partner-grid">
      <article
        v-for="(partner, index) in filteredPartners"
        :key="partner.deviceId"
        class="partner-card"
        @click="openPartner(partner)"
      >
        <div class="card-head">
          <span class="partner-orb" :style="orbStyle(index)">{{ partnerInitial(partner.name) }}</span>
          <div class="title-block">
            <h2>{{ partner.name }}</h2>
            <p>{{ partner.personaName }}</p>
          </div>
          <span class="status" :class="{ offline: !partner.online }">
            <i></i>{{ partner.online ? '在线' : '离线' }}
          </span>
        </div>

        <p class="persona-copy">{{ personaExcerpt(partner.persona, 82) }}</p>

        <div class="device-facts">
          <span><i class="el-icon-monitor"></i>{{ partner.board || '终端设备' }}</span>
          <span><i class="el-icon-time"></i>{{ formatRelativeTime(partner.lastConnectedAt) }}</span>
        </div>

        <div class="card-footer" @click.stop>
          <button type="button" class="secondary-button" @click="openPersona(partner)">配置人格</button>
          <button type="button" class="text-button" @click="openChat(partner)">查看对话</button>
          <button type="button" class="icon-link" aria-label="管理伙伴" @click="openPartner(partner)">
            <i class="el-icon-arrow-right"></i>
          </button>
        </div>
      </article>
    </div>

    <div v-else class="empty-state">
      <span class="empty-icon">◇</span>
      <h2>{{ partners.length ? '没有符合筛选条件的伙伴' : '还没有虚拟伙伴' }}</h2>
      <p>
        {{ partners.length
          ? '换一个关键词，或切换到其他状态查看。'
          : '接入第一个终端，为它选择一个人格，就可以开始对话。' }}
      </p>
      <el-button v-if="!partners.length" type="primary" @click="addPartnerVisible = true">
        添加虚拟伙伴
      </el-button>
    </div>

    <AddPartnerDialog :visible.sync="addPartnerVisible" @refresh="loadData" />
    <ChatHistoryDialog
      :visible.sync="chatVisible"
      :agent-id="chatAgentId"
      :agent-name="chatAgentName"
    />
  </div>
</template>

<script>
import AddPartnerDialog from '@/components/AddPartnerDialog.vue'
import ChatHistoryDialog from '@/components/ChatHistoryDialog.vue'
import {
  formatRelativeTime,
  loadPartners,
  partnerInitial,
  personaExcerpt
} from '@/utils/partners'

export default {
  name: 'PartnersView',
  components: { AddPartnerDialog, ChatHistoryDialog },
  data() {
    return {
      loading: true,
      partners: [],
      activeFilter: 'all',
      keyword: this.$route.query.q || '',
      addPartnerVisible: false,
      chatVisible: false,
      chatAgentId: '',
      chatAgentName: '',
      filters: [
        { value: 'all', label: '全部' },
        { value: 'online', label: '在线' },
        { value: 'offline', label: '离线' }
      ]
    }
  },
  computed: {
    subTitle() {
      const online = this.partners.filter(partner => partner.online).length
      return `${this.partners.length} 个虚拟伙伴，${online} 个在线。每个伙伴由一个人格赋予独特的回应方式。`
    },
    filteredPartners() {
      const keyword = this.keyword.trim().toLowerCase()
      return this.partners.filter(partner => {
        const matchesStatus = this.activeFilter === 'all' ||
          (this.activeFilter === 'online' && partner.online) ||
          (this.activeFilter === 'offline' && !partner.online)
        const haystack = [partner.name, partner.personaName, partner.board, partner.macAddress]
          .filter(Boolean).join(' ').toLowerCase()
        return matchesStatus && (!keyword || haystack.includes(keyword))
      })
    }
  },
  watch: {
    '$route.query.q'(value) {
      this.keyword = value || ''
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
      this.partners = await loadPartners()
      this.loading = false
    },
    countByFilter(filter) {
      if (filter === 'online') return this.partners.filter(partner => partner.online).length
      if (filter === 'offline') return this.partners.filter(partner => !partner.online).length
      return this.partners.length
    },
    openPartner(partner) {
      this.$router.push({
        path: `/partners/${partner.deviceId}`,
        query: { agentId: partner.agentId || '' }
      })
    },
    openPersona(partner) {
      if (!partner.agentId) {
        this.$message.warning('这个伙伴还没有分配人格。')
        return
      }
      this.$router.push({ path: '/role-config', query: { agentId: partner.agentId } })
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
        'linear-gradient(145deg,#e3e9ff,#aabfff)',
        'linear-gradient(145deg,#f0e6ff,#c9b7ff)'
      ]
      return { background: palettes[index % palettes.length] }
    }
  }
}
</script>

<style lang="scss" scoped>
.partners-view { color: #15223c; }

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
}

.toolbar {
  margin-top: 24px;
  display: flex;
  align-items: center;
  gap: 14px;
}

.filter-tabs {
  display: flex;
  gap: 5px;
  padding: 4px;
  border: 1px solid #e5eaf1;
  border-radius: 12px;
  background: #fff;
}

.filter-tabs button {
  height: 34px;
  padding: 0 13px;
  color: #6d798d;
  border: 0;
  border-radius: 9px;
  background: transparent;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}

.filter-tabs button.active {
  color: #245de9;
  background: #edf3ff;
  font-weight: 700;
}

.filter-tabs span {
  margin-left: 5px;
  color: #9ba4b2;
  font-size: 12px;
}

.partner-search {
  width: 280px;
  margin-left: auto;
}

.partner-search ::v-deep .el-input__inner {
  height: 42px;
  border-color: #e2e8f0;
  border-radius: 11px;
}

.loading-panel {
  margin-top: 20px;
  padding: 28px;
  border-radius: 18px;
  background: #fff;
}

.partner-grid {
  margin-top: 18px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.partner-card {
  min-height: 242px;
  padding: 19px;
  border: 1px solid #e8ecf2;
  border-radius: 18px;
  background: #fff;
  cursor: pointer;
  transition: transform .18s ease, box-shadow .18s ease, border-color .18s ease;
}

.partner-card:hover {
  border-color: rgba(47, 107, 255, .28);
  box-shadow: 0 16px 36px rgba(47, 107, 255, .08);
  transform: translateY(-2px);
}

.card-head {
  display: flex;
  align-items: center;
  gap: 11px;
}

.partner-orb {
  width: 45px;
  height: 45px;
  flex: none;
  display: grid;
  place-items: center;
  color: #52627f;
  border-radius: 14px;
  font-size: 15px;
  font-weight: 750;
}

.title-block {
  min-width: 0;
  flex: 1;
}

.title-block h2 {
  margin: 0;
  overflow: hidden;
  font-size: 15px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.title-block p {
  margin: 4px 0 0;
  color: #8d96a5;
  font-size: 12px;
}

.status {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #3b8c73;
  font-size: 12px;
}

.status i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #38c7a3;
  box-shadow: 0 0 0 4px rgba(56, 199, 163, .12);
}

.status.offline i {
  background: #a3adba;
  box-shadow: none;
}

.persona-copy {
  height: 48px;
  margin: 17px 0 14px;
  overflow: hidden;
  color: #7e899b;
  font-size: 12px;
  line-height: 1.7;
}

.device-facts {
  display: flex;
  justify-content: space-between;
  color: #97a0ae;
  font-size: 12px;
}

.device-facts i {
  margin-right: 4px;
}

.card-footer {
  margin-top: 17px;
  padding-top: 13px;
  display: flex;
  align-items: center;
  gap: 10px;
  border-top: 1px solid #f0f2f6;
}

.secondary-button,
.text-button,
.icon-link {
  border: 0;
  background: transparent;
  font: inherit;
  cursor: pointer;
}

.secondary-button {
  height: 30px;
  padding: 0 10px;
  color: #49617f;
  border-radius: 8px;
  background: #f2f5f9;
  font-size: 12px;
  font-weight: 650;
}

.text-button {
  color: #778397;
  font-size: 12px;
}

.icon-link {
  margin-left: auto;
  color: #2f6bff;
}

.empty-state {
  margin-top: 20px;
  padding: 58px 24px;
  border: 1px dashed #d9e1eb;
  border-radius: 20px;
  background: rgba(255, 255, 255, .72);
  text-align: center;
}

.empty-icon {
  width: 48px;
  height: 48px;
  margin: 0 auto 14px;
  display: grid;
  place-items: center;
  color: #2f6bff;
  border-radius: 14px;
  background: #edf3ff;
  font-size: 20px;
}

.empty-state h2 {
  margin: 0;
  font-size: 18px;
}

.empty-state p {
  margin: 9px 0 18px;
  color: #8791a1;
  font-size: 13px;
}

@media (max-width: 1200px) {
  .partner-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .page-header,
  .toolbar {
    align-items: flex-start;
    flex-direction: column;
  }

  .partner-search {
    width: 100%;
    margin-left: 0;
  }

  .partner-grid {
    grid-template-columns: 1fr;
  }
}
</style>
