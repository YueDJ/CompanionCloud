<template>
  <div class="personas-view">
    <header class="page-header">
      <div>
        <p class="page-kicker">人格，是虚拟伙伴的灵魂</p>
        <h1>人格库</h1>
        <p>人格决定伙伴如何理解、记住和回应。一个人格可以分配给多个虚拟伙伴。</p>
      </div>
      <el-button type="primary" class="primary-action" @click="createVisible = true">
        <i class="el-icon-plus"></i>
        创建人格
      </el-button>
    </header>

    <section class="resource-summary">
      <div><span>全部人格</span><b>{{ personas.length }}</b></div>
      <div><span>正在使用</span><b>{{ assignedCount }}</b></div>
      <div><span>可使用能力</span><b>{{ functionCount }}</b></div>
      <el-input
        v-model="keyword"
        class="persona-search"
        prefix-icon="el-icon-search"
        placeholder="搜索人格名称或介绍"
        clearable
      />
    </section>

    <div v-if="loading" class="loading-panel">
      <el-skeleton :rows="5" animated />
    </div>

    <div v-else-if="filteredPersonas.length" class="persona-grid">
      <article v-for="(persona, index) in filteredPersonas" :key="persona.id" class="persona-card">
        <div class="card-head">
          <span class="persona-mark" :style="markStyle(index)">{{ firstCharacter(persona.agentName) }}</span>
          <div>
            <h2>{{ persona.agentName }}</h2>
            <p>{{ usageLabel(persona) }}</p>
          </div>
          <el-dropdown trigger="click" @command="command => handleCommand(command, persona)">
            <button type="button" class="more-button" aria-label="更多操作">
              <i class="el-icon-more"></i>
            </button>
            <el-dropdown-menu slot="dropdown">
              <el-dropdown-item command="edit">编辑人格</el-dropdown-item>
              <el-dropdown-item command="partners">查看伙伴</el-dropdown-item>
            </el-dropdown-menu>
          </el-dropdown>
        </div>

        <p class="persona-copy">{{ personaExcerpt(persona, 118) }}</p>

        <div class="persona-tags">
          <span>{{ memoryLabel(persona) }}</span>
          <span>{{ (persona.functions || []).length }} 项能力</span>
          <span>{{ persona.ttsVoiceId ? '自定义声音' : '默认声音' }}</span>
        </div>

        <footer class="card-footer">
          <button type="button" class="secondary-button" @click="editPersona(persona)">编辑人格</button>
          <button type="button" class="text-button" @click="$router.push('/partners')">分配给伙伴</button>
        </footer>
      </article>
    </div>

    <div v-else class="empty-state">
      <span class="empty-icon">◇</span>
      <h2>{{ personas.length ? '没有找到匹配的人格' : '还没有创建人格' }}</h2>
      <p>{{ personas.length ? '尝试换一个关键词。' : '从模板开始，或创建一个完全属于自己的伙伴人格。' }}</p>
      <el-button v-if="!personas.length" type="primary" @click="createVisible = true">创建人格</el-button>
    </div>

    <el-dialog
      :visible.sync="createVisible"
      width="480px"
      custom-class="create-persona-dialog"
      :close-on-click-modal="!creating"
    >
      <template slot="title">
        <div class="dialog-title"><span>◇</span>创建人格</div>
      </template>
      <p class="dialog-copy">先为人格命名，再继续配置性格、声音、知识、记忆与能力。</p>
      <label class="field-label">人格名称</label>
      <el-input
        v-model="newPersonaName"
        maxlength="64"
        show-word-limit
        placeholder="例如：儿童故事人格"
        @keyup.enter.native="createPersona"
      />
      <footer slot="footer" class="dialog-footer">
        <el-button :disabled="creating" @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="createPersona">创建并配置</el-button>
      </footer>
    </el-dialog>
  </div>
</template>

<script>
import Api from '@/apis/api'
import { loadPartners, personaExcerpt, requestAgents } from '@/utils/partners'

export default {
  name: 'PersonasView',
  data() {
    return {
      loading: true,
      personas: [],
      partnerUsage: {},
      keyword: '',
      createVisible: false,
      creating: false,
      newPersonaName: ''
    }
  },
  computed: {
    filteredPersonas() {
      const keyword = this.keyword.trim().toLowerCase()
      if (!keyword) return this.personas
      return this.personas.filter(persona =>
        [persona.agentName, persona.systemPrompt]
          .filter(Boolean)
          .join(' ')
          .toLowerCase()
          .includes(keyword)
      )
    },
    assignedCount() {
      return this.personas.filter(persona => Number(this.partnerUsage[persona.id] || 0) > 0).length
    },
    functionCount() {
      return this.personas.reduce((sum, persona) => sum + (persona.functions || []).length, 0)
    }
  },
  mounted() {
    this.loadData()
  },
  methods: {
    personaExcerpt,
    async loadData() {
      this.loading = true
      const [personas, partners] = await Promise.all([requestAgents(), loadPartners()])
      this.personas = personas
      this.partnerUsage = partners.reduce((usage, partner) => {
        if (partner.agentId) usage[partner.agentId] = (usage[partner.agentId] || 0) + 1
        return usage
      }, {})
      this.loading = false
    },
    firstCharacter(name) {
      return [...(name || '人')][0] || '人'
    },
    usageLabel(persona) {
      const count = Number(this.partnerUsage[persona.id] || 0)
      return count ? `${count} 个虚拟伙伴正在使用` : '尚未分配给伙伴'
    },
    memoryLabel(persona) {
      if (!persona.memModelId || persona.memModelId === 'Memory_nomem') return '记忆未开启'
      return '长期记忆已开启'
    },
    markStyle(index) {
      const backgrounds = [
        'linear-gradient(145deg,#dffaf2,#b8cbff)',
        'linear-gradient(145deg,#ffe4d8,#ffb08a)',
        'linear-gradient(145deg,#e3e9ff,#aabfff)',
        'linear-gradient(145deg,#f1e5ff,#c8b8ff)'
      ]
      return { background: backgrounds[index % backgrounds.length] }
    },
    editPersona(persona) {
      this.$router.push({ path: '/role-config', query: { agentId: persona.id } })
    },
    handleCommand(command, persona) {
      if (command === 'edit') this.editPersona(persona)
      if (command === 'partners') this.$router.push('/partners')
    },
    createPersona() {
      const name = this.newPersonaName.trim()
      if (!name) {
        this.$message.warning('请先填写人格名称。')
        return
      }
      this.creating = true
      const timeout = window.setTimeout(() => {
        this.creating = false
        this.$message.error('创建超时，请检查网络后重试。')
      }, 15000)
      Api.agent.addAgent(name, ({ data }) => {
        window.clearTimeout(timeout)
        this.creating = false
        if (data.code === 0) {
          this.createVisible = false
          this.newPersonaName = ''
          this.$message.success('人格已创建，继续完善它的设定。')
          this.$router.push({ path: '/role-config', query: { agentId: data.data } })
        } else {
          this.$message.error(data.msg || '创建人格失败')
        }
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.personas-view { color: #15223c; }

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
}

.page-kicker {
  margin: 0 0 8px;
  color: #2f6bff;
  font-size: 13px;
  font-weight: 650;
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

.resource-summary {
  margin-top: 24px;
  padding: 15px 17px;
  display: flex;
  align-items: center;
  gap: 30px;
  border: 1px solid #e8ecf2;
  border-radius: 16px;
  background: #fff;
}

.resource-summary > div {
  min-width: 92px;
}

.resource-summary span {
  display: block;
  color: #8b95a4;
  font-size: 12px;
}

.resource-summary b {
  display: block;
  margin-top: 5px;
  font-size: 20px;
}

.persona-search {
  width: 280px;
  margin-left: auto;
}

.persona-search ::v-deep .el-input__inner {
  height: 40px;
  border-color: #e2e8f0;
  border-radius: 10px;
}

.loading-panel {
  margin-top: 18px;
  padding: 28px;
  border-radius: 18px;
  background: #fff;
}

.persona-grid {
  margin-top: 17px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.persona-card {
  min-height: 228px;
  padding: 19px;
  display: flex;
  flex-direction: column;
  border: 1px solid #e8ecf2;
  border-radius: 18px;
  background: #fff;
}

.card-head {
  display: flex;
  align-items: center;
  gap: 11px;
}

.persona-mark {
  width: 44px;
  height: 44px;
  flex: none;
  display: grid;
  place-items: center;
  color: #4a5d7d;
  border-radius: 14px;
  font-size: 15px;
  font-weight: 750;
}

.card-head > div {
  min-width: 0;
  flex: 1;
}

.card-head h2 {
  margin: 0;
  overflow: hidden;
  font-size: 15px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-head p {
  margin: 4px 0 0;
  color: #8d96a5;
  font-size: 12px;
}

.more-button {
  width: 30px;
  height: 30px;
  color: #8e98a7;
  border: 0;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
}

.persona-copy {
  height: 52px;
  margin: 16px 0 13px;
  overflow: hidden;
  color: #748095;
  font-size: 12px;
  line-height: 1.7;
  text-align: left;
}

.persona-tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.persona-tags span {
  padding: 5px 7px;
  color: #6f7c8f;
  border-radius: 7px;
  background: #f3f6fa;
  font-size: 12px;
}

.card-footer {
  margin-top: auto;
  padding-top: 15px;
  display: flex;
  gap: 10px;
  border-top: 1px solid #f0f2f6;
}

.secondary-button,
.text-button {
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
  color: #2f6bff;
  font-size: 12px;
}

.empty-state {
  margin-top: 18px;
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

.dialog-title {
  display: flex;
  align-items: center;
  gap: 9px;
  color: #15223c;
  font-size: 18px;
  font-weight: 700;
}

.dialog-copy {
  margin: 0 0 18px;
  color: #7d899c;
  font-size: 13px;
  line-height: 1.7;
}

.field-label {
  display: block;
  margin: 0 0 8px;
  color: #4b5970;
  font-size: 13px;
  font-weight: 700;
  text-align: left;
}

@media (max-width: 1200px) {
  .persona-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .page-header,
  .resource-summary {
    align-items: flex-start;
    flex-direction: column;
  }

  .persona-search {
    width: 100%;
    margin-left: 0;
  }

  .persona-grid {
    grid-template-columns: 1fr;
  }
}
</style>

<style lang="scss">
.create-persona-dialog {
  border-radius: 18px;
}

.create-persona-dialog .el-dialog__header {
  padding: 22px 24px 14px;
  border-bottom: 1px solid #edf0f5;
}

.create-persona-dialog .el-dialog__body {
  padding: 20px 24px 10px;
}

.create-persona-dialog .el-dialog__footer {
  padding: 14px 24px 22px;
}

.create-persona-dialog .el-input__inner {
  height: 44px;
  border-color: #dfe5ee;
  border-radius: 11px;
}
</style>
