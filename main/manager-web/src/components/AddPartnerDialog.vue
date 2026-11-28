<template>
  <el-dialog
    :visible="visible"
    width="520px"
    custom-class="add-partner-dialog"
    :close-on-click-modal="!submitting"
    :show-close="!submitting"
    @close="close"
  >
    <template slot="title">
      <div class="dialog-title">
        <span class="title-mark">＋</span>
        <span>添加虚拟伙伴</span>
      </div>
    </template>

    <div class="dialog-body">
      <p class="dialog-intro">接入一个硬件终端，为它选择人格，然后就可以开始对话。</p>

      <label class="field-label">伙伴名称</label>
      <el-input
        v-model="form.name"
        maxlength="64"
        show-word-limit
        placeholder="例如：小满"
      />

      <label class="field-label">当前人格</label>
      <el-select
        v-model="form.agentId"
        class="full-width"
        filterable
        placeholder="请选择人格"
        no-data-text="还没有可用人格"
      >
        <el-option
          v-for="agent in agents"
          :key="agent.id"
          :label="agent.agentName"
          :value="agent.id"
        >
          <span>{{ agent.agentName }}</span>
          <small class="persona-option">{{ personaExcerpt(agent, 34) }}</small>
        </el-option>
      </el-select>
      <button v-if="!agents.length" type="button" class="text-action" @click="goCreatePersona">
        先创建一个新人格
      </button>

      <label class="field-label">终端验证码</label>
      <el-input
        v-model="form.code"
        maxlength="6"
        placeholder="请输入终端屏幕显示的 6 位验证码"
        @keyup.enter.native="submit"
      />
      <p class="field-help">终端需要保持开机，并与当前网络环境正常连接。</p>

      <div class="flow-summary">
        <span>1 选择人格</span>
        <i class="el-icon-right"></i>
        <span>2 绑定终端</span>
        <i class="el-icon-right"></i>
        <span>3 开始对话</span>
      </div>
    </div>

    <footer slot="footer" class="dialog-footer">
      <el-button :disabled="submitting" @click="close">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">连接伙伴</el-button>
    </footer>
  </el-dialog>
</template>

<script>
import Api from '@/apis/api'
import { personaExcerpt, requestAgents } from '@/utils/partners'

export default {
  name: 'AddPartnerDialog',
  props: {
    visible: { type: Boolean, default: false }
  },
  data() {
    return {
      agents: [],
      submitting: false,
      form: {
        name: '',
        agentId: '',
        code: ''
      }
    }
  },
  watch: {
    visible(value) {
      if (value) this.initialize()
    }
  },
  methods: {
    personaExcerpt,
    withTimeout(promise, message) {
      return Promise.race([
        promise,
        new Promise((resolve, reject) => {
          window.setTimeout(() => reject(new Error(message)), 15000)
        })
      ])
    },
    async initialize() {
      this.agents = await requestAgents()
      if (!this.form.agentId && this.agents.length) {
        this.form.agentId = this.agents[0].id
      }
    },
    goCreatePersona() {
      this.close()
      this.$router.push('/personas')
    },
    close() {
      if (this.submitting) return
      this.$emit('update:visible', false)
    },
    requestDevices(agentId) {
      return new Promise(resolve => {
        Api.device.getAgentBindDevices(agentId, ({ data }) => {
          resolve(data && data.code === 0 && Array.isArray(data.data) ? data.data : [])
        }, () => resolve([]))
      })
    },
    bindDevice(agentId, code) {
      return new Promise((resolve, reject) => {
        Api.device.bindDevice(agentId, code, ({ data }) => {
          if (data.code === 0) resolve()
          else reject(new Error(data.msg || '连接失败'))
        }, (error) => reject(new Error(error?.data?.msg || '连接失败')))
      })
    },
    updateAlias(deviceId, alias) {
      return new Promise((resolve) => {
        Api.device.updateDeviceInfo(deviceId, { alias }, ({ data }) => {
          resolve(data && data.code === 0)
        }, () => resolve(false))
      })
    },
    async submit() {
      if (!this.form.name.trim()) {
        this.$message.warning('请先给伙伴起一个名字。')
        return
      }
      if (!this.form.agentId) {
        this.$message.warning('请选择一个人格。')
        return
      }
      if (!/^\d{6}$/.test(this.form.code)) {
        this.$message.warning('请输入终端屏幕显示的 6 位验证码。')
        return
      }

      this.submitting = true
      try {
        const before = await this.withTimeout(
          this.requestDevices(this.form.agentId),
          '读取终端信息超时，请重试。'
        )
        const knownIds = new Set(before.map(device => device.id))
        await this.withTimeout(
          this.bindDevice(this.form.agentId, this.form.code),
          '连接终端超时，请检查终端和网络后重试。'
        )
        const after = await this.withTimeout(
          this.requestDevices(this.form.agentId),
          '刷新伙伴列表超时，请稍后在伙伴页确认。'
        )
        const created = after.find(device => !knownIds.has(device.id))
        if (created && this.form.name.trim()) {
          await this.withTimeout(
            this.updateAlias(created.id, this.form.name.trim()),
            '伙伴已连接，但名称保存超时。'
          )
        }
        this.$message.success('虚拟伙伴已添加。')
        this.$emit('refresh')
        this.form = { name: '', agentId: this.form.agentId, code: '' }
        this.$emit('update:visible', false)
      } catch (error) {
        this.$message.error(error.message || '暂时无法连接这个终端，请稍后重试。')
      } finally {
        this.submitting = false
      }
    }
  }
}
</script>

<style lang="scss">
.add-partner-dialog {
  border-radius: 20px;
  overflow: hidden;
}

.add-partner-dialog .el-dialog__header {
  padding: 22px 24px 14px;
  border-bottom: 1px solid #edf0f5;
}

.add-partner-dialog .el-dialog__body {
  padding: 22px 24px 10px;
}

.dialog-title {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #15223c;
  font-size: 18px;
  font-weight: 700;
}

.title-mark {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  color: #2f6bff;
  border-radius: 9px;
  background: #edf3ff;
}

.dialog-intro {
  margin: 0 0 20px;
  color: #7c8798;
  font-size: 13px;
  line-height: 1.7;
}

.field-label {
  display: block;
  margin: 17px 0 8px;
  color: #4b5970;
  font-size: 13px;
  font-weight: 700;
  text-align: left;
}

.full-width {
  width: 100%;
}

.add-partner-dialog .el-input__inner {
  height: 44px;
  border-color: #dfe5ee;
  border-radius: 11px;
}

.persona-option {
  float: right;
  max-width: 190px;
  overflow: hidden;
  color: #99a2b0;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.field-help {
  margin: 7px 0 0;
  color: #98a1ae;
  font-size: 12px;
  text-align: left;
}

.text-action {
  margin-top: 8px;
  padding: 0;
  color: #2f6bff;
  border: 0;
  background: transparent;
  font-size: 13px;
  cursor: pointer;
}

.flow-summary {
  margin-top: 20px;
  padding: 12px 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: #657389;
  border-radius: 11px;
  background: #f7f9fc;
  font-size: 12px;
}

.flow-summary i {
  color: #a5adba;
}

.add-partner-dialog .el-dialog__footer {
  padding: 14px 24px 22px;
}
</style>
