<template>
  <div class="partner-detail">
    <div v-if="loading" class="detail-loading">
      <el-skeleton :rows="8" animated />
    </div>

    <div v-else-if="!partner" class="not-found">
      <span class="empty-icon">◇</span>
      <h1>没有找到这个虚拟伙伴</h1>
      <p>它可能已经被解绑，或者当前账号没有访问权限。</p>
      <el-button type="primary" @click="$router.push('/partners')">返回我的伙伴</el-button>
    </div>

    <template v-else>
      <header class="partner-header">
        <div class="partner-identity">
          <span class="partner-orb">{{ partnerInitial(partner.name) }}</span>
          <div>
            <div class="name-row">
              <h1>{{ partner.name }}</h1>
              <span class="status-chip" :class="{ offline: !partner.online }">
                <i></i>{{ partner.online ? '在线' : '离线' }}
              </span>
            </div>
            <p>{{ partner.personaName }} · {{ partner.board || '虚拟伙伴终端' }} · 最近连接 {{ formatRelativeTime(partner.lastConnectedAt) }}</p>
          </div>
        </div>
        <div class="header-actions">
          <el-button @click="$router.push('/partners')">返回列表</el-button>
          <el-button @click="openChat">查看对话</el-button>
          <el-button type="primary" @click="openPersona">配置人格</el-button>
        </div>
      </header>

      <nav class="detail-tabs">
        <button
          v-for="tab in tabs"
          :key="tab.value"
          type="button"
          :class="{ active: activeTab === tab.value }"
          @click="activeTab = tab.value"
        >
          {{ tab.label }}
        </button>
      </nav>

      <section v-if="activeTab === 'overview'" class="overview-layout">
        <div class="main-column">
          <article class="detail-card persona-card">
            <div class="card-heading">
              <b>当前人格</b>
              <span>人格决定伙伴如何理解、记住和回应</span>
            </div>
            <div class="persona-title-row">
              <h2>{{ partner.personaName }}</h2>
              <span class="enabled-badge">已启用</span>
            </div>
            <p class="persona-description">{{ personaExcerpt(partner.persona, 210) }}</p>
            <div class="persona-fields">
              <div>
                <span>性格与语气</span>
                <b>{{ personalityLabel }}</b>
              </div>
              <div>
                <span>声音</span>
                <b>{{ partner.persona && partner.persona.ttsVoiceId ? partner.persona.ttsVoiceId : '使用默认声音' }}</b>
              </div>
              <div>
                <span>知识与能力</span>
                <b>{{ capabilityCount }} 项已配置</b>
              </div>
              <div>
                <span>记忆</span>
                <b>{{ memoryLabel }}</b>
              </div>
            </div>
            <div class="card-actions">
              <el-button @click="openPersona">编辑人格</el-button>
              <el-button @click="$router.push('/personas')">前往人格库</el-button>
            </div>
          </article>

          <article class="detail-card conversation-card">
            <div class="card-heading">
              <b>最近对话</b>
              <span>{{ partner.recentChatTime || formatRelativeTime(partner.lastConnectedAt) }}</span>
            </div>
            <div class="conversation-placeholder">
              <span class="conversation-icon"><i class="el-icon-chat-dot-round"></i></span>
              <div>
                <h3>对话记录由当前人格沉淀</h3>
                <p>查看设备最近的语音与文字互动，了解伙伴如何回应用户。</p>
              </div>
              <el-button type="text" @click="openChat">打开完整记录</el-button>
            </div>
          </article>
        </div>

        <aside class="side-column">
          <article class="detail-card compact-card">
            <div class="card-heading"><b>连接状态</b><span>{{ partner.online ? '正常' : '离线' }}</span></div>
            <div class="connection-banner" :class="{ offline: !partner.online }">
              <span><i class="el-icon-connection"></i></span>
              <div>
                <b>{{ partner.online ? '设备在线 · 连接稳定' : '设备当前离线' }}</b>
                <small>{{ partner.online ? '可以正常接收和回应语音' : '请检查终端电源和网络连接' }}</small>
              </div>
            </div>
            <dl class="meta-list">
              <div><dt>终端型号</dt><dd>{{ partner.board || '未登记' }}</dd></div>
              <div><dt>固件版本</dt><dd>{{ partner.appVersion || '未上报' }}</dd></div>
              <div><dt>最近连接</dt><dd>{{ formatRelativeTime(partner.lastConnectedAt) }}</dd></div>
              <div><dt>自动更新</dt><dd>{{ partner.autoUpdate === 1 ? '已开启' : '已关闭' }}</dd></div>
            </dl>
            <el-button class="full-button" @click="activeTab = 'connection'">查看连接与终端</el-button>
          </article>

          <article class="detail-card compact-card">
            <div class="card-heading"><b>常用操作</b></div>
            <button type="button" class="action-row" @click="openChat">
              <span><i class="el-icon-chat-dot-round"></i>查看对话记录</span>
              <i class="el-icon-arrow-right"></i>
            </button>
            <button type="button" class="action-row" @click="openPersona">
              <span><i class="el-icon-user"></i>调整人格与声音</span>
              <i class="el-icon-arrow-right"></i>
            </button>
            <button type="button" class="action-row" @click="activeTab = 'connection'">
              <span><i class="el-icon-setting"></i>检查终端连接</span>
              <i class="el-icon-arrow-right"></i>
            </button>
          </article>

          <article class="detail-card compact-card tips-card">
            <div class="tips-icon">?</div>
            <div>
              <b>伙伴与人格的关系</b>
              <p>虚拟伙伴是硬件终端；人格是伙伴的灵魂。更换人格不会删除原有对话记录。</p>
            </div>
          </article>
        </aside>
      </section>

      <section v-else-if="activeTab === 'persona'" class="tab-content">
        <div class="tab-heading">
          <div><h2>当前人格</h2><p>人格决定伙伴如何理解、记住和回应。</p></div>
          <el-button type="primary" @click="openPersona">编辑人格</el-button>
        </div>
        <div class="persona-detail-grid">
          <article class="detail-card">
            <div class="card-heading"><b>身份</b></div>
            <dl class="meta-list roomy">
              <div><dt>人格名称</dt><dd>{{ partner.personaName }}</dd></div>
              <div><dt>人格编号</dt><dd class="mono">{{ partner.agentId || '未分配' }}</dd></div>
              <div><dt>声音</dt><dd>{{ partner.persona && partner.persona.ttsVoiceId ? partner.persona.ttsVoiceId : '默认声音' }}</dd></div>
              <div><dt>记忆</dt><dd>{{ memoryLabel }}</dd></div>
            </dl>
          </article>
          <article class="detail-card prompt-card">
            <div class="card-heading"><b>人格介绍与回应方式</b></div>
            <p>{{ partner.persona && partner.persona.systemPrompt ? partner.persona.systemPrompt : '这个人格还没有填写介绍。' }}</p>
          </article>
        </div>
      </section>

      <section v-else-if="activeTab === 'conversations'" class="tab-content">
        <div class="tab-heading">
          <div><h2>对话记录</h2><p>按时间查看伙伴与空间成员之间的互动。</p></div>
          <el-button type="primary" @click="openChat">打开对话记录</el-button>
        </div>
        <div class="detail-card conversation-empty">
          <span class="conversation-icon"><i class="el-icon-chat-dot-round"></i></span>
          <h3>在完整记录中查看语音与文字对话</h3>
          <p>会话记录、音频回放和下载功能会沿用现有数据，不创建新的存储结构。</p>
        </div>
      </section>

      <section v-else class="tab-content">
        <div class="tab-heading">
          <div><h2>连接与终端</h2><p>终端信息只属于这个虚拟伙伴，不再作为独立主导航。</p></div>
          <el-button @click="refresh">刷新状态</el-button>
        </div>
        <div class="connection-grid">
          <article class="detail-card">
            <div class="card-heading"><b>终端信息</b><span>{{ partner.online ? '在线' : '离线' }}</span></div>
            <dl class="meta-list roomy">
              <div><dt>终端型号</dt><dd>{{ partner.board || '未登记' }}</dd></div>
              <div><dt>MAC 地址</dt><dd class="mono">{{ maskMac(partner.macAddress) }}</dd></div>
              <div><dt>固件版本</dt><dd>{{ partner.appVersion || '未上报' }}</dd></div>
              <div><dt>最近连接</dt><dd>{{ formatRelativeTime(partner.lastConnectedAt) }}</dd></div>
            </dl>
          </article>
          <article class="detail-card">
            <div class="card-heading"><b>终端设置</b></div>
            <label class="setting-row">
              <span><b>伙伴名称</b><small>显示在空间中，不改变人格名称</small></span>
              <div class="inline-edit">
                <el-input v-model="alias" maxlength="64" />
                <el-button :loading="savingAlias" @click="saveAlias">保存</el-button>
              </div>
            </label>
            <label class="setting-row">
              <span><b>自动更新</b><small>终端联网时自动检查可用固件</small></span>
              <el-switch
                v-model="autoUpdate"
                active-color="#38c7a3"
                @change="saveAutoUpdate"
              />
            </label>
            <div class="danger-zone">
              <div><b>解除终端绑定</b><small>人格和对话记录不会因此删除。</small></div>
              <el-button type="danger" plain @click="unbind">解除绑定</el-button>
            </div>
          </article>
        </div>
      </section>
    </template>

    <ChatHistoryDialog
      :visible.sync="chatVisible"
      :agent-id="partner && partner.agentId ? partner.agentId : ''"
      :agent-name="partner && partner.name ? partner.name : ''"
    />
  </div>
</template>

<script>
import ChatHistoryDialog from '@/components/ChatHistoryDialog.vue'
import Api from '@/apis/api'
import {
  formatRelativeTime,
  loadPartners,
  maskMac,
  partnerInitial,
  personaExcerpt
} from '@/utils/partners'

export default {
  name: 'PartnerDetailView',
  components: { ChatHistoryDialog },
  data() {
    return {
      loading: true,
      partner: null,
      activeTab: 'overview',
      alias: '',
      autoUpdate: false,
      savingAlias: false,
      chatVisible: false,
      tabs: [
        { value: 'overview', label: '概览' },
        { value: 'persona', label: '人格' },
        { value: 'conversations', label: '对话记录' },
        { value: 'connection', label: '连接与终端' }
      ]
    }
  },
  computed: {
    personalityLabel() {
      const tags = this.partner?.persona?.tags
      if (Array.isArray(tags) && tags.length) return tags.map(tag => tag.tagName || tag).join(' · ')
      return '查看人格设置'
    },
    capabilityCount() {
      const functions = this.partner?.persona?.functions
      return Array.isArray(functions) ? functions.length : 0
    },
    memoryLabel() {
      const model = this.partner?.persona?.memModelId
      if (!model || model === 'Memory_nomem') return '未开启'
      return '已开启'
    }
  },
  watch: {
    '$route.params.deviceId'() {
      this.loadData()
    }
  },
  mounted() {
    this.loadData()
  },
  methods: {
    formatRelativeTime,
    maskMac,
    partnerInitial,
    personaExcerpt,
    async loadData() {
      this.loading = true
      const partners = await loadPartners()
      this.partner = partners.find(item => item.deviceId === this.$route.params.deviceId) || null
      if (this.partner) {
        this.alias = this.partner.name
        this.autoUpdate = this.partner.autoUpdate === 1
      }
      this.loading = false
    },
    refresh() {
      this.loadData()
    },
    openPersona() {
      if (!this.partner?.agentId) {
        this.$message.warning('这个伙伴还没有分配人格。')
        return
      }
      this.$router.push({ path: '/role-config', query: { agentId: this.partner.agentId } })
    },
    openChat() {
      if (!this.partner?.agentId) {
        this.$message.warning('这个伙伴还没有分配人格，暂时没有对话记录。')
        return
      }
      this.chatVisible = true
    },
    saveAlias() {
      const alias = this.alias.trim()
      if (!alias) {
        this.$message.warning('伙伴名称不能为空。')
        return
      }
      this.savingAlias = true
      const timeout = window.setTimeout(() => {
        this.savingAlias = false
        this.$message.error('保存超时，请检查网络后重试。')
      }, 15000)
      Api.device.updateDeviceInfo(this.partner.deviceId, { alias }, ({ data }) => {
        window.clearTimeout(timeout)
        this.savingAlias = false
        if (data.code === 0) {
          this.partner.name = alias
          this.$message.success('伙伴名称已保存。')
        } else {
          this.$message.error(data.msg || '保存失败')
        }
      }, () => {
        window.clearTimeout(timeout)
        this.savingAlias = false
        this.$message.error('保存失败，请检查网络后重试。')
      })
    },
    saveAutoUpdate(value) {
      const timeout = window.setTimeout(() => {
        this.autoUpdate = !value
        this.$message.error('更新超时，请检查网络后重试。')
      }, 15000)
      Api.device.updateDeviceInfo(this.partner.deviceId, { autoUpdate: value ? 1 : 0 }, ({ data }) => {
        window.clearTimeout(timeout)
        if (data.code === 0) {
          this.partner.autoUpdate = value ? 1 : 0
          this.$message.success(value ? '已开启自动更新。' : '已关闭自动更新。')
        } else {
          this.autoUpdate = !value
          this.$message.error(data.msg || '更新失败')
        }
      }, () => {
        window.clearTimeout(timeout)
        this.autoUpdate = !value
        this.$message.error('更新失败，请检查网络后重试。')
      })
    },
    async unbind() {
      try {
        await this.$confirm(
          '解绑后，这个虚拟伙伴将停止响应。人格和对话记录不会因此删除。',
          '解除终端绑定？',
          {
            confirmButtonText: '解除绑定',
            cancelButtonText: '取消',
            type: 'warning'
          }
        )
      } catch (error) {
        return
      }
      Api.device.unbindDevice(this.partner.deviceId, ({ data }) => {
        if (data.code === 0) {
          this.$message.success('终端已解除绑定。')
          this.$router.replace('/partners')
        } else {
          this.$message.error(data.msg || '解除绑定失败')
        }
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.partner-detail { color: #15223c; }

.detail-loading,
.not-found {
  padding: 34px;
  border-radius: 20px;
  background: #fff;
}

.not-found {
  padding: 70px 24px;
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

.not-found h1 {
  margin: 0;
  font-size: 22px;
}

.not-found p {
  margin: 9px 0 18px;
  color: #8490a2;
  font-size: 13px;
}

.partner-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
}

.partner-identity {
  display: flex;
  align-items: center;
  gap: 15px;
}

.partner-orb {
  width: 62px;
  height: 62px;
  flex: none;
  display: grid;
  place-items: center;
  color: #405579;
  border-radius: 19px;
  background:
    radial-gradient(circle at 30% 24%, rgba(255, 255, 255, .88), transparent 22%),
    linear-gradient(145deg, #8fe8d5, #6a8fff 60%, #796fe7);
  box-shadow: 0 14px 30px rgba(67, 108, 218, .2);
  font-size: 17px;
  font-weight: 750;
}

.name-row {
  display: flex;
  align-items: center;
  gap: 9px;
}

.name-row h1 {
  margin: 0;
  font-size: 29px;
  letter-spacing: -.055em;
}

.partner-identity p {
  margin: 6px 0 0;
  color: #7c8798;
  font-size: 13px;
}

.status-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 8px;
  color: #2c8d73;
  border-radius: 999px;
  background: #ecfaf6;
  font-size: 12px;
  font-weight: 700;
}

.status-chip i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #38c7a3;
}

.status-chip.offline {
  color: #7d8797;
  background: #f1f3f6;
}

.status-chip.offline i {
  background: #a3adba;
}

.header-actions {
  display: flex;
  gap: 9px;
}

.header-actions .el-button {
  height: 39px;
  border-radius: 11px;
  font-size: 13px;
}

.detail-tabs {
  margin-top: 24px;
  display: flex;
  gap: 27px;
  border-bottom: 1px solid #e3e9f0;
}

.detail-tabs button {
  position: relative;
  height: 43px;
  padding: 0;
  color: #7e8899;
  border: 0;
  background: transparent;
  font: inherit;
  font-size: 13px;
  font-weight: 650;
  cursor: pointer;
}

.detail-tabs button.active {
  color: #245de9;
  font-weight: 750;
}

.detail-tabs button.active::after {
  content: "";
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  border-radius: 2px;
  background: #2f6bff;
}

.overview-layout {
  margin-top: 19px;
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(280px, .75fr);
  gap: 15px;
}

.main-column,
.side-column {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.detail-card {
  padding: 20px;
  border: 1px solid #e8ecf2;
  border-radius: 19px;
  background: #fff;
}

.card-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
}

.card-heading b {
  font-size: 15px;
}

.card-heading span {
  color: #8b95a4;
  font-size: 12px;
}

.persona-title-row {
  margin-top: 16px;
  display: flex;
  align-items: center;
  gap: 9px;
}

.persona-title-row h2 {
  margin: 0;
  font-size: 21px;
  letter-spacing: -.04em;
}

.enabled-badge {
  padding: 4px 7px;
  color: #3470ed;
  border-radius: 6px;
  background: #eef3ff;
  font-size: 12px;
  font-weight: 700;
}

.persona-description {
  max-width: 650px;
  margin: 10px 0 18px;
  color: #758094;
  font-size: 12px;
  line-height: 1.75;
}

.persona-fields {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 9px;
}

.persona-fields > div {
  min-width: 0;
  padding: 12px;
  border: 1px solid #eef1f5;
  border-radius: 12px;
  background: #f7f9fc;
}

.persona-fields span {
  display: block;
  color: #9aa2af;
  font-size: 12px;
}

.persona-fields b {
  display: block;
  margin-top: 6px;
  overflow: hidden;
  color: #40506a;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-actions {
  margin-top: 17px;
}

.card-actions .el-button {
  height: 33px;
  border-radius: 9px;
  font-size: 12px;
}

.conversation-placeholder {
  margin-top: 16px;
  padding: 18px;
  display: flex;
  align-items: center;
  gap: 13px;
  border: 1px solid #edf0f5;
  border-radius: 14px;
  background: #f8fafc;
}

.conversation-icon {
  width: 40px;
  height: 40px;
  flex: none;
  display: grid;
  place-items: center;
  color: #2f6bff;
  border-radius: 12px;
  background: #edf3ff;
  font-size: 17px;
}

.conversation-placeholder > div {
  flex: 1;
}

.conversation-placeholder h3 {
  margin: 0;
  font-size: 14px;
}

.conversation-placeholder p {
  margin: 5px 0 0;
  color: #8a94a3;
  font-size: 12px;
}

.connection-banner {
  margin-top: 15px;
  padding: 13px;
  display: flex;
  align-items: center;
  gap: 10px;
  border: 1px solid #ddf4ed;
  border-radius: 12px;
  background: #eefaf6;
}

.connection-banner.offline {
  border-color: #e5e9ef;
  background: #f5f7fa;
}

.connection-banner > span {
  width: 35px;
  height: 35px;
  display: grid;
  place-items: center;
  color: #2e9d7e;
  border-radius: 11px;
  background: #dff6ee;
}

.connection-banner.offline > span {
  color: #828e9f;
  background: #e9edf2;
}

.connection-banner b {
  display: block;
  color: #276b59;
  font-size: 12px;
}

.connection-banner.offline b {
  color: #58667a;
}

.connection-banner small {
  display: block;
  margin-top: 4px;
  color: #72998f;
  font-size: 12px;
}

.meta-list {
  margin: 13px 0 0;
}

.meta-list > div {
  padding: 10px 0;
  display: flex;
  justify-content: space-between;
  gap: 16px;
  border-bottom: 1px solid #f0f2f6;
}

.meta-list > div:last-child {
  border-bottom: 0;
}

.meta-list dt {
  color: #8791a0;
  font-size: 12px;
}

.meta-list dd {
  margin: 0;
  color: #526077;
  font-size: 12px;
  font-weight: 650;
  text-align: right;
}

.meta-list.roomy > div {
  padding: 13px 0;
}

.mono {
  font-family: Consolas, monospace;
  font-size: 12px !important;
}

.full-button {
  width: 100%;
  margin-top: 13px;
  border-radius: 9px;
  font-size: 12px;
}

.action-row {
  width: 100%;
  min-height: 40px;
  margin-top: 8px;
  padding: 0 11px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: #607085;
  border: 0;
  border-radius: 10px;
  background: #f7f9fc;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.action-row span i {
  width: 18px;
  margin-right: 6px;
  color: #2f6bff;
}

.tips-card {
  display: flex;
  gap: 11px;
}

.tips-icon {
  width: 28px;
  height: 28px;
  flex: none;
  display: grid;
  place-items: center;
  color: #2f6bff;
  border-radius: 9px;
  background: #edf3ff;
  font-size: 13px;
  font-weight: 750;
}

.tips-card b {
  font-size: 12px;
}

.tips-card p {
  margin: 5px 0 0;
  color: #8b95a4;
  font-size: 12px;
  line-height: 1.6;
}

.tab-content {
  margin-top: 20px;
}

.tab-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 14px;
}

.tab-heading h2 {
  margin: 0;
  font-size: 22px;
  letter-spacing: -.04em;
}

.tab-heading p {
  margin: 7px 0 0;
  color: #8490a2;
  font-size: 13px;
}

.persona-detail-grid,
.connection-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.prompt-card p {
  margin: 16px 0 0;
  color: #657389;
  font-size: 13px;
  line-height: 1.8;
  white-space: pre-wrap;
}

.conversation-empty {
  padding: 54px 24px;
  text-align: center;
}

.conversation-empty .conversation-icon {
  margin: 0 auto 13px;
}

.conversation-empty h3 {
  margin: 0;
  font-size: 16px;
}

.conversation-empty p {
  margin: 8px auto 0;
  max-width: 520px;
  color: #8791a1;
  font-size: 13px;
  line-height: 1.7;
}

.setting-row {
  padding: 16px 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  border-bottom: 1px solid #f0f2f6;
}

.setting-row > span {
  display: flex;
  flex-direction: column;
}

.setting-row b,
.danger-zone b {
  color: #40506a;
  font-size: 12px;
}

.setting-row small,
.danger-zone small {
  margin-top: 4px;
  color: #929baa;
  font-size: 12px;
}

.inline-edit {
  width: 270px;
  display: flex;
  gap: 7px;
}

.inline-edit .el-button {
  border-radius: 8px;
}

.danger-zone {
  margin-top: 17px;
  padding: 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border: 1px solid #f1d9dc;
  border-radius: 12px;
  background: #fff9fa;
}

.danger-zone > div {
  display: flex;
  flex-direction: column;
}

@media (max-width: 1100px) {
  .overview-layout,
  .persona-detail-grid,
  .connection-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 760px) {
  .partner-header,
  .tab-heading {
    align-items: flex-start;
    flex-direction: column;
  }

  .header-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .persona-fields {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .setting-row,
  .danger-zone {
    align-items: flex-start;
    flex-direction: column;
  }

  .inline-edit {
    width: 100%;
  }
}
</style>
