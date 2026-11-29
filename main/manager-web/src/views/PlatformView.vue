<template>
  <div class="platform-view">
    <header class="platform-header">
      <div>
        <p class="kicker">PLATFORM CONTROL</p>
        <h1>全部空间</h1>
        <p>平台身份、空间生命周期与跨空间访问在此集中管理。进入空间后，所有内容请求仍受目标空间 SQL 过滤。</p>
      </div>
      <div class="header-actions">
        <el-button v-if="hasMemberships" class="space-return-button" @click="returnToMySpace">
          <i class="el-icon-back"></i> 返回我的空间
        </el-button>
        <el-button type="primary" class="create-button" @click="openCreate">
          <i class="el-icon-plus"></i> 创建空间
        </el-button>
      </div>
    </header>

    <section class="metric-grid">
      <article v-for="metric in metrics" :key="metric.label" :class="metric.tone">
        <span>{{ metric.label }}</span>
        <b>{{ metric.value }}</b>
        <small>{{ metric.hint }}</small>
      </article>
    </section>

    <el-tabs v-model="activeTab" class="platform-tabs">
      <el-tab-pane label="空间概览" name="spaces">
        <section class="panel">
          <div class="panel-head">
            <div>
              <h2>空间列表</h2>
              <p>创建、停用、恢复、转移 owner 或进入目标空间。</p>
            </div>
            <div class="filters">
              <el-input v-model="keyword" clearable placeholder="搜索名称、ID 或编码" @keyup.enter.native="loadTenants" />
              <el-select v-model="statusFilter" clearable placeholder="全部状态" @change="loadTenants">
                <el-option label="正常" :value="1" />
                <el-option label="已停用" :value="0" />
                <el-option label="待删除" :value="2" />
                <el-option label="删除中" :value="3" />
              </el-select>
            </div>
          </div>
          <el-table v-loading="loading.tenants" :data="tenants" class="tenant-table">
            <el-table-column label="空间" min-width="220">
              <template slot-scope="{ row }">
                <div class="tenant-name">
                  <span>{{ initial(row.name) }}</span>
                  <div><b>{{ row.name }}</b><small>{{ row.id }}</small></div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="owner" min-width="150">
              <template slot-scope="{ row }">{{ row.ownerUsername || '等待 owner 激活' }}</template>
            </el-table-column>
            <el-table-column label="成员 / 人格" width="110">
              <template slot-scope="{ row }">{{ row.memberCount }} / {{ row.agentCount }}</template>
            </el-table-column>
            <el-table-column label="伙伴" width="80">
              <template slot-scope="{ row }">{{ row.deviceCount }}</template>
            </el-table-column>
            <el-table-column label="状态" width="110">
              <template slot-scope="{ row }"><span :class="['status', statusTone(row.status)]">{{ statusLabel(row.status) }}</span></template>
            </el-table-column>
            <el-table-column label="操作" width="300" fixed="right">
              <template slot-scope="{ row }">
                <el-button type="text" @click="showDetail(row)">详情</el-button>
                <el-button v-if="row.status === 1" type="text" @click="enterTenant(row)">进入空间</el-button>
                <el-button v-if="!row.ownerUsername" type="text" @click="inviteOwner(row)">重发 owner 邀请</el-button>
                <el-button type="text" @click="openTransfer(row)">转移 owner</el-button>
                <el-dropdown trigger="click" @command="command => handleAction(command, row)">
                  <el-button type="text">更多<i class="el-icon-arrow-down el-icon--right"></i></el-button>
                  <el-dropdown-menu slot="dropdown">
                    <el-dropdown-item v-if="row.status === 1" command="suspend">停用空间</el-dropdown-item>
                    <el-dropdown-item v-if="row.status === 0" command="restore">恢复空间</el-dropdown-item>
                    <el-dropdown-item v-if="row.status === 2" command="approve">立即审批删除</el-dropdown-item>
                    <el-dropdown-item v-if="row.status === 2" command="reject">驳回删除申请</el-dropdown-item>
                    <el-dropdown-item command="delete" divided>删除空间</el-dropdown-item>
                  </el-dropdown-menu>
                </el-dropdown>
              </template>
            </el-table-column>
          </el-table>
        </section>
      </el-tab-pane>

      <el-tab-pane label="平台管理员" name="admins">
        <section class="panel">
          <div class="panel-head">
            <div><h2>平台超级管理员</h2><p>多人可授权、撤销和恢复；最后一个有效管理员不能撤销或停用。</p></div>
            <el-button type="primary" @click="adminDialogVisible = true">授权管理员</el-button>
          </div>
          <el-table :data="admins">
            <el-table-column prop="userId" label="用户 ID" width="180" />
            <el-table-column prop="username" label="用户名" min-width="180" />
            <el-table-column label="状态" width="120">
              <template slot-scope="{ row }"><span :class="['status', row.status === 'active' ? 'ok' : 'muted']">{{ row.status === 'active' ? '有效' : '已撤销' }}</span></template>
            </el-table-column>
            <el-table-column label="授予时间" min-width="180">
              <template slot-scope="{ row }">{{ formatDate(row.grantedAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="150">
              <template slot-scope="{ row }">
                <el-button v-if="row.status === 'active'" type="text" class="danger-text" @click="revokeAdmin(row)">撤销</el-button>
                <el-button v-else type="text" @click="restoreAdmin(row)">恢复</el-button>
              </template>
            </el-table-column>
          </el-table>
        </section>
      </el-tab-pane>

      <el-tab-pane label="删除任务" name="jobs">
        <section class="panel">
          <div class="panel-head"><div><h2>异步清理任务</h2><p>外部资源失败会保留定位快照并进入重试，不提前删除本地映射。</p></div><el-button @click="loadJobs">刷新</el-button></div>
          <el-table :data="jobs">
            <el-table-column prop="tenantId" label="空间 ID" min-width="180" />
            <el-table-column prop="status" label="状态" width="110" />
            <el-table-column prop="currentStep" label="当前步骤" width="140" />
            <el-table-column prop="retryCount" label="重试" width="80" />
            <el-table-column prop="lastError" label="最近错误" min-width="260" show-overflow-tooltip />
            <el-table-column label="下次重试" width="180"><template slot-scope="{ row }">{{ formatDate(row.nextRetryAt) }}</template></el-table-column>
            <el-table-column label="操作" width="100"><template slot-scope="{ row }"><el-button v-if="row.status === 'failed' || row.status === 'retry'" type="text" @click="retryJob(row)">重试</el-button></template></el-table-column>
          </el-table>
        </section>
      </el-tab-pane>

      <el-tab-pane label="审计日志" name="audit">
        <section class="panel">
          <div class="panel-head"><div><h2>跨空间审计</h2><p>平台查看、进入、写入、删除和生命周期操作均有记录。</p></div><el-button @click="loadAudit">刷新</el-button></div>
          <el-table :data="audits">
            <el-table-column label="时间" width="180"><template slot-scope="{ row }">{{ formatDate(row.createdAt) }}</template></el-table-column>
            <el-table-column prop="actorUsername" label="操作人" width="130" />
            <el-table-column prop="action" label="操作" min-width="190" />
            <el-table-column prop="tenantName" label="目标空间" min-width="150" />
            <el-table-column prop="result" label="结果" width="100" />
            <el-table-column prop="requestPath" label="请求" min-width="240" show-overflow-tooltip />
          </el-table>
        </section>
      </el-tab-pane>
    </el-tabs>

    <el-dialog :visible.sync="createVisible" width="520px" title="创建空间并邀请 owner">
      <el-form label-position="top">
        <el-form-item label="空间名称"><el-input v-model="createForm.name" maxlength="100" /></el-form-item>
        <el-form-item label="owner 用户名">
          <UserCandidateSelect
            v-model="createForm.ownerUsername"
            not-found-text="未找到该账号，将创建空间并在接受邀请时创建 owner 账号"
            @selection-change="createCandidate = $event"
          />
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="伙伴配额"><el-input-number v-model="createForm.maxDevices" :min="1" :max="100000" /></el-form-item>
          <el-form-item label="人格配额"><el-input-number v-model="createForm.maxAgents" :min="1" :max="100000" /></el-form-item>
        </div>
      </el-form>
      <p class="dialog-note">owner 通过一次性链接接受邀请；已有账号复用登录身份，新账号在接受时创建。平台不会模拟 owner 身份。</p>
      <span slot="footer"><el-button @click="createVisible = false">取消</el-button><el-button type="primary" :loading="submitting" @click="createTenant">创建并生成邀请</el-button></span>
    </el-dialog>

    <el-dialog :visible.sync="inviteVisible" width="560px" title="owner 激活链接">
      <p class="dialog-note">链接只显示一次，请通过安全渠道提供给 owner。默认 72 小时有效。</p>
      <el-input :value="invitePath" readonly><el-button slot="append" @click="copyInvite">复制</el-button></el-input>
      <span slot="footer"><el-button type="primary" @click="inviteVisible = false">完成</el-button></span>
    </el-dialog>

    <el-dialog :visible.sync="transferVisible" width="460px" title="转移空间 owner">
      <p class="dialog-note">目标空间：{{ actionTenant && actionTenant.name }}</p>
      <UserCandidateSelect
        v-model="transferUsername"
        :allow-new="false"
        placeholder="搜索并选择已有 owner 账号"
        @selection-change="transferCandidate = $event"
      />
      <span slot="footer"><el-button @click="transferVisible = false">取消</el-button><el-button type="primary" :loading="submitting" @click="transferOwner">确认转移</el-button></span>
    </el-dialog>

    <el-dialog :visible.sync="ownerInviteVisible" width="500px" title="发送 owner 邀请">
      <p class="dialog-note">目标空间：{{ actionTenant && actionTenant.name }}。邀请链接默认 72 小时有效。</p>
      <UserCandidateSelect
        v-model="ownerInviteUsername"
        not-found-text="未找到该账号，接受邀请时将创建 owner 账号"
        @selection-change="ownerInviteCandidate = $event"
      />
      <span slot="footer"><el-button @click="ownerInviteVisible = false">取消</el-button><el-button type="primary" :loading="submitting" @click="sendOwnerInvite">生成邀请链接</el-button></span>
    </el-dialog>

    <el-dialog :visible.sync="adminDialogVisible" width="460px" title="授权平台超级管理员">
      <p class="dialog-note">目标必须已是有密码的有效真人账号。平台权限与空间角色相互独立。</p>
      <el-input v-model="adminUsername" placeholder="用户名" />
      <span slot="footer"><el-button @click="adminDialogVisible = false">取消</el-button><el-button type="primary" :loading="submitting" @click="grantAdmin">授权</el-button></span>
    </el-dialog>

    <el-dialog :visible.sync="detailVisible" width="540px" title="空间详情">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="名称">{{ detail.name }}</el-descriptions-item>
        <el-descriptions-item label="空间 ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="owner">{{ detail.ownerUsername || '待激活' }}</el-descriptions-item>
        <el-descriptions-item label="成员 / 人格 / 伙伴">{{ detail.memberCount }} / {{ detail.agentCount }} / {{ detail.deviceCount }}</el-descriptions-item>
        <el-descriptions-item label="伙伴配额">{{ detail.deviceCount }} / {{ detail.maxDevices }}</el-descriptions-item>
        <el-descriptions-item label="人格配额">{{ detail.agentCount }} / {{ detail.maxAgents }}</el-descriptions-item>
        <el-descriptions-item label="删除任务">{{ detail.deleteJobStatus || '无' }}</el-descriptions-item>
      </el-descriptions>
      <span slot="footer">
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button type="primary" @click="openQuotaEdit">调整配额</el-button>
      </span>
    </el-dialog>

    <el-dialog :visible.sync="quotaVisible" width="500px" title="调整空间配额">
      <p class="dialog-note">
        目标空间：{{ quotaForm.name }}。当前已使用 {{ quotaForm.deviceCount }} 个伙伴、
        {{ quotaForm.agentCount }} 个人格。配额不能低于当前使用量。
      </p>
      <el-form label-position="top">
        <div class="form-grid">
          <el-form-item label="伙伴配额">
            <el-input-number v-model="quotaForm.maxDevices" :min="1" :max="100000" />
          </el-form-item>
          <el-form-item label="人格配额">
            <el-input-number v-model="quotaForm.maxAgents" :min="1" :max="100000" />
          </el-form-item>
        </div>
      </el-form>
      <span slot="footer">
        <el-button :disabled="submitting" @click="quotaVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="saveQuotas">保存配额</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
import Api from '@/apis/api'
import UserCandidateSelect from '@/components/UserCandidateSelect.vue'
import { buildInviteUrl, copyText } from '@/utils/inviteLink'

export default {
  name: 'PlatformView',
  components: { UserCandidateSelect },
  data() {
    return {
      activeTab: 'spaces',
      overview: {},
      tenants: [],
      admins: [],
      jobs: [],
      audits: [],
      keyword: '',
      statusFilter: '',
      loading: { tenants: false },
      submitting: false,
      createVisible: false,
      inviteVisible: false,
      transferVisible: false,
      ownerInviteVisible: false,
      quotaVisible: false,
      adminDialogVisible: false,
      detailVisible: false,
      createForm: { name: '', ownerUsername: '', maxDevices: 100, maxAgents: 100 },
      invitePath: '',
      transferUsername: '',
      transferCandidate: null,
      ownerInviteUsername: '',
      ownerInviteCandidate: null,
      createCandidate: null,
      quotaForm: { id: '', name: '', maxDevices: 100, maxAgents: 100, deviceCount: 0, agentCount: 0 },
      adminUsername: '',
      actionTenant: null,
      detail: null
    }
  },
  computed: {
    hasMemberships() {
      return (this.$store.state.authContext.memberships || []).length > 0
    },
    metrics() {
      return [
        { label: '有效空间', value: this.overview.activeTenants || 0, hint: '正常提供服务', tone: 'blue' },
        { label: '空间成员', value: this.overview.totalMembers || 0, hint: '有效成员关系', tone: 'green' },
        { label: '人格资源', value: this.overview.totalAgents || 0, hint: `${this.overview.totalDevices || 0} 个伙伴`, tone: 'violet' },
        { label: '删除任务', value: this.overview.runningDeleteJobs || 0, hint: `${this.overview.failedDeleteJobs || 0} 个失败`, tone: 'amber' }
      ]
    }
  },
  mounted() {
    this.refreshContextAndLoad()
  },
  methods: {
    refreshContextAndLoad() {
      const finish = () => this.loadAll()
      Api.auth.getContext(({ data }) => {
        if (data.code !== 0 || !data.data) {
          finish()
          return
        }
        this.$store.commit('setAuthContext', data.data)
        if (!data.data.currentScope?.scopeId) {
          this.$store.commit('clearTenantContext')
          finish()
          return
        }
        const logout = () => {
          this.$store.commit('clearTenantContext')
          finish()
        }
        Api.auth.logoutScope(logout, logout)
      }, finish)
    },
    returnToMySpace() {
      const memberships = this.$store.state.authContext.memberships || []
      const finish = () => {
        this.$store.commit('clearTenantContext')
        if (memberships.length === 0) return
        if (memberships.length > 1) {
          this.$router.push('/space-select')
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
          this.$router.push('/home')
        })
      }
      if (this.$store.state.tenantScope?.scopeId) {
        Api.auth.logoutScope(finish, finish)
        return
      }
      finish()
    },
    loadAll() {
      this.loadOverview()
      this.loadTenants()
      this.loadAdmins()
      this.loadJobs()
      this.loadAudit()
    },
    loadOverview() {
      Api.platform.overview(({ data }) => { if (data.code === 0) this.overview = data.data })
    },
    loadTenants() {
      this.loading.tenants = true
      Api.platform.tenants({ keyword: this.keyword, status: this.statusFilter }, ({ data }) => {
        this.loading.tenants = false
        if (data.code === 0) this.tenants = data.data || []
      }, () => { this.loading.tenants = false })
    },
    loadAdmins() {
      Api.platform.admins(({ data }) => { if (data.code === 0) this.admins = data.data || [] })
    },
    loadJobs() {
      Api.platform.deleteJobs(({ data }) => { if (data.code === 0) this.jobs = data.data || [] })
    },
    loadAudit() {
      Api.platform.auditLogs({ limit: 200 }, ({ data }) => { if (data.code === 0) this.audits = data.data || [] })
    },
    initial(name) { return [...(name || '空')][0] || '空' },
    statusLabel(status) { return { 0: '已停用', 1: '正常', 2: '待删除', 3: '删除中', 4: '已删除' }[status] || '未知' },
    statusTone(status) { return { 0: 'muted', 1: 'ok', 2: 'warn', 3: 'danger', 4: 'muted' }[status] || 'muted' },
    formatDate(value) { return value ? new Date(value).toLocaleString('zh-CN') : '—' },
    openCreate() {
      this.createForm = { name: '', ownerUsername: '', maxDevices: 100, maxAgents: 100 }
      this.createCandidate = null
      this.createVisible = true
    },
    createTenant() {
      if (!this.createForm.name.trim() || !this.createForm.ownerUsername.trim()) {
        this.$message.warning('请填写空间名称和 owner 用户名')
        return
      }
      if (this.createCandidate?.blockedByStatus) {
        this.$message.error('owner 目标账号已停用')
        return
      }
      this.submitting = true
      Api.platform.createTenant(this.createForm, ({ data }) => {
        this.submitting = false
        if (data.code !== 0) return
        this.createVisible = false
        this.invitePath = buildInviteUrl(
          data.data.ownerInvitation.invitePath,
          window.location.origin,
          process.env.VUE_APP_PUBLIC_PATH || '/'
        )
        this.inviteVisible = true
        this.loadAll()
      }, (err) => { this.submitting = false; this.$message.error(err?.data?.msg || '创建失败') })
    },
    enterTenant(row) {
      Api.platform.enterTenant(row.id, ({ data }) => {
        if (data.code !== 0) return
        this.$store.commit('setTenantScope', data.data)
        this.$store.commit('setTenant', {
          id: row.id,
          name: row.name,
          currentUserRole: 'owner',
          scopeType: data.data.scopeType,
          platformMode: true
        })
        this.$router.push('/home')
      })
    },
    showDetail(row) {
      Api.platform.tenant(row.id, ({ data }) => {
        if (data.code === 0) {
          this.detail = data.data
          this.detailVisible = true
        }
      })
    },
    openQuotaEdit() {
      if (!this.detail) return
      this.quotaForm = {
        id: this.detail.id,
        name: this.detail.name,
        maxDevices: this.detail.maxDevices,
        maxAgents: this.detail.maxAgents,
        deviceCount: this.detail.deviceCount,
        agentCount: this.detail.agentCount
      }
      this.quotaVisible = true
    },
    saveQuotas() {
      if (this.quotaForm.maxAgents < this.quotaForm.agentCount) {
        this.$message.warning('人格配额不能低于当前已使用数量')
        return
      }
      if (this.quotaForm.maxDevices < this.quotaForm.deviceCount) {
        this.$message.warning('伙伴配额不能低于当前已使用数量')
        return
      }
      this.submitting = true
      Api.platform.updateTenantQuotas(
        this.quotaForm.id,
        {
          maxDevices: this.quotaForm.maxDevices,
          maxAgents: this.quotaForm.maxAgents
        },
        ({ data }) => {
          this.submitting = false
          if (data.code !== 0) {
            this.$message.error(data.msg || '保存配额失败')
            return
          }
          this.detail = data.data
          this.quotaVisible = false
          this.$message.success('空间配额已更新')
          this.loadAll()
        },
        (error) => {
          this.submitting = false
          this.$message.error(error?.data?.msg || '保存配额失败')
        }
      )
    },
    openTransfer(row) {
      this.actionTenant = row
      this.transferUsername = row.ownerUsername || ''
      this.transferCandidate = null
      this.transferVisible = true
    },
    inviteOwner(row) {
      this.actionTenant = row
      this.ownerInviteUsername = ''
      this.ownerInviteCandidate = null
      this.ownerInviteVisible = true
    },
    sendOwnerInvite() {
      if (!this.ownerInviteUsername.trim()) {
        this.$message.warning('请选择或输入 owner 用户名')
        return
      }
      if (this.ownerInviteCandidate?.blockedByStatus) {
        this.$message.error('owner 目标账号已停用')
        return
      }
      this.submitting = true
      Api.platform.inviteOwner(this.actionTenant.id, this.ownerInviteUsername.trim(), ({ data }) => {
        this.submitting = false
        if (data.code === 0) {
          this.ownerInviteVisible = false
          this.invitePath = buildInviteUrl(
            data.data.invitePath,
            window.location.origin,
            process.env.VUE_APP_PUBLIC_PATH || '/'
          )
          this.inviteVisible = true
        }
      }, (err) => {
        this.submitting = false
        this.$message.error(err?.data?.msg || '生成邀请失败')
      })
    },
    transferOwner() {
      if (!this.transferUsername.trim()) {
        this.$message.warning('请选择新的 owner 账号')
        return
      }
      if (this.transferCandidate && !this.transferCandidate.available) {
        this.$message.error('只能转移给搜索结果中的有效已有账号')
        return
      }
      this.submitting = true
      Api.platform.transferOwner(this.actionTenant.id, this.transferUsername.trim(), ({ data }) => {
        this.submitting = false
        if (data.code === 0) {
          this.transferVisible = false
          this.$message.success('owner 已转移')
          this.loadAll()
        }
      }, (err) => { this.submitting = false; this.$message.error(err?.data?.msg || '转移失败') })
    },
    handleAction(command, row) {
      if (command === 'suspend') {
        this.$confirm(`停用「${row.name}」后，其全部空间作用域立即失效。`, '确认停用', { type: 'warning' })
          .then(() => Api.platform.suspendTenant(row.id, this.afterMutation))
      } else if (command === 'restore') {
        Api.platform.restoreTenant(row.id, this.afterMutation)
      } else if (command === 'approve') {
        this.$confirm(`立即结束「${row.name}」的冷静期并开始删除？`, '审批删除', { type: 'warning' })
          .then(() => Api.platform.approveDelete(row.id, this.afterMutation))
      } else if (command === 'reject') {
        this.$confirm(`驳回「${row.name}」的删除申请并恢复空间？`, '驳回删除申请', { type: 'warning' })
          .then(() => Api.platform.rejectDelete(row.id, '平台驳回删除申请', this.afterMutation))
      } else if (command === 'delete') {
        this.$confirm(`这将对「${row.name}」创建可重试的异步删除任务。`, '删除空间', { type: 'error', confirmButtonText: '创建删除任务' })
          .then(() => Api.platform.deleteTenant(row.id, this.afterMutation))
      }
    },
    afterMutation({ data }) {
      if (data.code === 0) {
        this.$message.success('操作已提交')
        this.loadAll()
      }
    },
    retryJob(row) {
      Api.platform.retryDelete(row.id, this.afterMutation)
    },
    grantAdmin() {
      this.submitting = true
      Api.platform.grantAdmin(this.adminUsername.trim(), ({ data }) => {
        this.submitting = false
        if (data.code === 0) {
          this.adminDialogVisible = false
          this.adminUsername = ''
          this.loadAdmins()
        }
      }, (err) => { this.submitting = false; this.$message.error(err?.data?.msg || '授权失败') })
    },
    revokeAdmin(row) {
      this.$confirm(`撤销 ${row.username} 的平台超级管理员权限？`, '确认撤销', { type: 'warning' })
        .then(() => Api.platform.revokeAdmin(row.userId, this.afterMutation))
    },
    restoreAdmin(row) {
      Api.platform.restoreAdmin(row.userId, this.afterMutation)
    },
    copyInvite() {
      copyText(this.invitePath).then(ok => {
        if (ok) this.$message.success('激活链接已复制')
        else this.$message.error('复制失败，请手动选中链接复制')
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.platform-view { color: #15223c; }
.platform-header { display: flex; align-items: flex-end; justify-content: space-between; gap: 24px; }
.header-actions { display: flex; gap: 10px; flex: none; }
.space-return-button { height: 44px; border-radius: 12px; }
.kicker { margin: 0 0 8px; color: #2f6bff; font-size: 12px; font-weight: 750; letter-spacing: .12em; }
h1 { margin: 0; font-size: 34px; letter-spacing: -.06em; }
.platform-header p:last-child { max-width: 760px; margin: 10px 0 0; color: #7a8699; font-size: 14px; line-height: 1.7; }
.create-button { height: 44px; border-radius: 12px; }
.metric-grid { margin-top: 24px; display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: 13px; }
.metric-grid article { min-height: 132px; padding: 20px; border: 1px solid #e7ebf2; border-radius: 18px; background: #fff; }
.metric-grid article.blue { background: linear-gradient(145deg,#edf3ff,#fff); }
.metric-grid article.green { background: linear-gradient(145deg,#eaf9f4,#fff); }
.metric-grid article.violet { background: linear-gradient(145deg,#f1efff,#fff); }
.metric-grid article.amber { background: linear-gradient(145deg,#fff4e9,#fff); }
.metric-grid span { color: #748196; font-size: 12px; }
.metric-grid b { display: block; margin-top: 13px; font-size: 32px; letter-spacing: -.055em; }
.metric-grid small { display: block; margin-top: 8px; color: #909aa9; font-size: 12px; }
.platform-tabs { margin-top: 18px; }
.panel { padding: 20px; border: 1px solid #e7ebf2; border-radius: 18px; background: #fff; }
.panel-head { margin-bottom: 17px; display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.panel-head h2 { margin: 0; font-size: 17px; }
.panel-head p { margin: 5px 0 0; color: #8792a3; font-size: 12px; }
.filters { display: flex; gap: 9px; }
.filters .el-input { width: 250px; }
.filters .el-select { width: 130px; }
.tenant-name { display: flex; align-items: center; gap: 10px; }
.tenant-name > span { width: 34px; height: 34px; display: grid; place-items: center; color: #fff; border-radius: 10px; background: linear-gradient(145deg,#4167d8,#3bc3a0); }
.tenant-name b, .tenant-name small { display: block; }
.tenant-name small { margin-top: 4px; color: #9aa3b0; font-size: 11px; }
.status { padding: 4px 8px; border-radius: 7px; font-size: 12px; }
.status.ok { color: #248064; background: #eaf9f4; }
.status.muted { color: #7e8998; background: #f1f3f6; }
.status.warn { color: #9a6b32; background: #fff4e6; }
.status.danger { color: #b34e4e; background: #fff0f0; }
.danger-text { color: #c45151; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.dialog-note { color: #7d899b; font-size: 12px; line-height: 1.7; }
@media (max-width: 900px) { .metric-grid { grid-template-columns: repeat(2,1fr); } .platform-header,.panel-head { align-items: flex-start; flex-direction: column; } .header-actions { width: 100%; } .filters { width: 100%; } .filters .el-input { flex: 1; } }
</style>
