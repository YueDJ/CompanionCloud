<template>
  <div class="members-view">
    <header class="page-header">
      <div>
        <p class="page-kicker">真人账号与空间权限</p>
        <h1>成员与权限</h1>
        <p>成员可以访问同一个空间中的伙伴与共享资源，具体操作由权限决定。</p>
      </div>
      <el-button v-if="canManageMembers" type="primary" class="primary-action" @click="openInvite">
        <i class="el-icon-plus"></i>
        邀请成员
      </el-button>
    </header>

    <div v-if="platformMode" class="platform-note">
      <i class="el-icon-s-platform"></i>
      <div>
        <b>平台管理模式</b>
        <span>当前操作记录到平台审计。owner 只能通过平台 owner 转移流程变更。</span>
      </div>
    </div>

    <section class="permission-grid">
      <article>
        <span class="permission-icon owner"><i class="el-icon-star-on"></i></span>
        <div><b>所有者</b><p>管理空间、成员和全部资源</p></div>
        <em>{{ roleCount('owner') }}</em>
      </article>
      <article>
        <span class="permission-icon admin"><i class="el-icon-s-tools"></i></span>
        <div><b>管理员</b><p>管理伙伴、人格和共享资源</p></div>
        <em>{{ roleCount('admin') }}</em>
      </article>
      <article>
        <span class="permission-icon member"><i class="el-icon-user"></i></span>
        <div><b>成员</b><p>查看并使用空间资源</p></div>
        <em>{{ roleCount('member') }}</em>
      </article>
    </section>

    <section class="members-panel">
      <div class="panel-head">
        <div>
          <h2>空间成员</h2>
          <p>{{ members.length }} 位成员正在使用「{{ tenantName }}」</p>
        </div>
        <el-input
          v-model="keyword"
          class="member-search"
          prefix-icon="el-icon-search"
          placeholder="搜索成员"
          clearable
        />
      </div>

      <div v-if="loading" class="loading-panel">
        <el-skeleton :rows="4" animated />
      </div>
      <div v-else class="member-list">
        <article v-for="member in filteredMembers" :key="member.id" class="member-row">
          <span class="member-avatar">{{ initial(member.username) }}</span>
          <div class="member-main">
            <div class="member-name">
              <h3>{{ member.username }}</h3>
              <span v-if="member.id === userInfo.id" class="self-badge">你</span>
            </div>
            <p>加入于 {{ formatDate(member.createDate) }}</p>
          </div>
          <span class="status-pill"><i></i>{{ member.status === 1 ? '正常' : '已停用' }}</span>
          <div class="member-role">
            <el-dropdown
              v-if="canManageMembers && member.tenantRole !== 'owner'"
              trigger="click"
              @command="role => updateRole(member, role)"
            >
              <button type="button" class="role-button">
                {{ roleLabel(member.tenantRole) }}<i class="el-icon-arrow-down"></i>
              </button>
              <el-dropdown-menu slot="dropdown">
                <el-dropdown-item command="admin">管理员</el-dropdown-item>
                <el-dropdown-item command="member">成员</el-dropdown-item>
              </el-dropdown-menu>
            </el-dropdown>
            <span v-else class="role-static">{{ roleLabel(member.tenantRole) }}</span>
            <el-button
              v-if="canManageMembers && member.tenantRole !== 'owner' && member.id !== userInfo.id"
              type="text"
              class="remove-button"
              @click="removeMember(member)"
            >移出</el-button>
          </div>
        </article>
      </div>
    </section>

    <section v-if="canManageMembers" class="members-panel invitations-panel">
      <div class="panel-head">
        <div>
          <h2>邀请记录</h2>
          <p>一次性链接绑定当前空间和角色，接受后立即失效。</p>
        </div>
      </div>
      <el-table :data="invitations" size="small">
        <el-table-column prop="target" label="邀请目标" min-width="180" />
        <el-table-column label="角色" width="100">
          <template slot-scope="{ row }">{{ roleLabel(row.role) }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column label="过期时间" min-width="170">
          <template slot-scope="{ row }">{{ formatDate(row.expiresAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180">
          <template slot-scope="{ row }">
            <el-button v-if="row.status === 'pending'" type="text" class="remove-button" @click="revokeInvite(row)">撤销</el-button>
            <el-button
              v-if="row.status !== 'accepted' && row.role !== 'owner'"
              type="text"
              @click="resendInvite(row)"
            >重新生成</el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog
      :visible.sync="inviteVisible"
      width="500px"
      custom-class="invite-member-dialog"
      :close-on-click-modal="!submitting"
    >
      <template slot="title">
        <div class="dialog-title"><span><i class="el-icon-user"></i></span>邀请空间成员</div>
      </template>
      <p class="dialog-copy">生成绑定当前空间和角色的一次性激活链接，通过安全渠道发送给被邀请人。</p>

      <label class="field-label">用户名</label>
      <UserCandidateSelect
        v-model="form.username"
        :block-existing-member="true"
        not-found-text="当前空间未找到该成员，将为该用户名生成邀请"
        @selection-change="inviteCandidate = $event"
      />
      <label class="field-label">权限</label>
      <el-radio-group v-model="form.role">
        <el-radio label="admin">管理员</el-radio>
        <el-radio label="member">成员</el-radio>
      </el-radio-group>
      <p class="permission-help">
        {{ form.role === 'admin'
          ? '管理员可以管理伙伴、人格和共享资源，但不能管理空间成员。'
          : '成员可以查看并使用空间中的虚拟伙伴、人格和对话，但不能修改共享资源。' }}
      </p>
      <div v-if="invitePath" class="invite-result">
        <span>一次性激活链接</span>
        <el-input :value="invitePath" readonly>
          <el-button slot="append" @click="copyInvite">复制</el-button>
        </el-input>
      </div>

      <footer slot="footer">
        <el-button :disabled="submitting" @click="inviteVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="inviteMember">生成邀请链接</el-button>
      </footer>
    </el-dialog>

    <el-dialog
      :visible.sync="resendLinkVisible"
      width="560px"
      title="邀请链接已重新生成"
    >
      <p class="dialog-copy">旧链接已失效。请通过安全渠道将新链接发送给 {{ resendInviteTarget }}。</p>
      <el-input :value="resendInvitePath" readonly>
        <el-button slot="append" @click="copyResendInvite">复制</el-button>
      </el-input>
      <footer slot="footer">
        <el-button type="primary" @click="resendLinkVisible = false">完成</el-button>
      </footer>
    </el-dialog>
  </div>
</template>

<script>
import { mapState } from 'vuex'
import Api from '@/apis/api'
import UserCandidateSelect from '@/components/UserCandidateSelect.vue'
import { requestMembers } from '@/utils/partners'
import { buildInviteUrl, copyText } from '@/utils/inviteLink'

export default {
  name: 'MembersView',
  components: { UserCandidateSelect },
  data() {
    return {
      loading: true,
      members: [],
      invitations: [],
      keyword: '',
      inviteVisible: false,
      submitting: false,
      invitePath: '',
      inviteCandidate: null,
      resendLinkVisible: false,
      resendInvitePath: '',
      resendInviteTarget: '',
      form: {
        username: '',
        role: 'member'
      }
    }
  },
  computed: {
    ...mapState({
      userInfo: state => state.userInfo,
      tenant: state => state.tenant
    }),
    tenantName() {
      return this.tenant.name || '我的陪伴空间'
    },
    platformMode() {
      return this.$store.state.tenantScope?.scopeType === 'platform_scope'
    },
    canManageMembers() {
      return this.platformMode ||
        (this.$store.state.tenantScope?.scopeType === 'member_scope' &&
          this.tenant.currentUserRole === 'owner')
    },
    filteredMembers() {
      const keyword = this.keyword.trim().toLowerCase()
      if (!keyword) return this.members
      return this.members.filter(member => String(member.username || '').toLowerCase().includes(keyword))
    }
  },
  mounted() {
    this.loadData()
  },
  methods: {
    async loadData() {
      this.loading = true
      this.members = await requestMembers()
      this.loading = false
      if (this.canManageMembers) this.loadInvitations()
    },
    loadInvitations() {
      Api.tenant.getInvitations(({ data }) => {
        if (data.code === 0) this.invitations = data.data || []
      })
    },
    roleCount(role) {
      return this.members.filter(member => member.tenantRole === role).length
    },
    roleLabel(role) {
      return { owner: '所有者', admin: '管理员', member: '成员' }[role] || '成员'
    },
    initial(name) {
      return [...(name || '员')][0] || '员'
    },
    formatDate(value) {
      if (!value) return '未知时间'
      return new Date(value).toLocaleDateString('zh-CN')
    },
    openInvite() {
      this.form = { username: '', role: 'member' }
      this.inviteCandidate = null
      this.invitePath = ''
      this.inviteVisible = true
    },
    inviteMember() {
      if (!this.form.username.trim()) {
        this.$message.warning('请输入成员用户名。')
        return
      }
      if (this.inviteCandidate?.blockedByStatus) {
        this.$message.error('该账号已停用，不能邀请加入空间。')
        return
      }
      if (this.inviteCandidate?.blockedByMember) {
        this.$message.warning('该用户已是当前空间成员，不能重复邀请。')
        return
      }
      this.submitting = true
      Api.tenant.createInvitation(
        {
          username: this.form.username.trim(),
          target: this.form.username.trim(),
          targetType: 'username',
          role: this.form.role
        },
        ({ data }) => {
          this.submitting = false
          if (data.code === 0) {
            this.$message.success('邀请已生成。')
            this.invitePath = buildInviteUrl(
              data.data.invitePath,
              window.location.origin,
              process.env.VUE_APP_PUBLIC_PATH || '/'
            )
            this.form = { username: '', role: 'member' }
            this.inviteCandidate = null
            this.loadInvitations()
          } else {
            this.$message.error(data.msg || '创建邀请失败')
          }
        },
        (error) => {
          this.submitting = false
          this.$message.error(error?.data?.msg || '创建邀请失败')
        }
      )
    },
    copyInvite() {
      copyText(this.invitePath).then(ok => {
        if (ok) this.$message.success('邀请链接已复制')
        else this.$message.error('复制失败，请手动选中链接复制')
      })
    },
    resendInvite(invite) {
      this.$confirm(
        `重新生成 ${invite.target} 的邀请链接？原链接会立即失效。`,
        '重新生成邀请',
        { type: 'warning', confirmButtonText: '重新生成' }
      ).then(() => {
        this.submitting = true
        Api.tenant.resendInvitation(invite.id, ({ data }) => {
          this.submitting = false
          if (data.code !== 0) {
            this.$message.error(data.msg || '重新生成邀请失败')
            return
          }
          this.resendInviteTarget = invite.target
          this.resendInvitePath = buildInviteUrl(
            data.data.invitePath,
            window.location.origin,
            process.env.VUE_APP_PUBLIC_PATH || '/'
          )
          this.resendLinkVisible = true
          this.loadInvitations()
        }, (error) => {
          this.submitting = false
          this.$message.error(error?.data?.msg || '重新生成邀请失败')
        })
      })
    },
    copyResendInvite() {
      copyText(this.resendInvitePath).then(ok => {
        if (ok) this.$message.success('邀请链接已复制')
        else this.$message.error('复制失败，请手动选中链接复制')
      })
    },
    revokeInvite(invite) {
      Api.tenant.revokeInvitation(invite.id, ({ data }) => {
        if (data.code === 0) {
          this.$message.success('邀请已撤销')
          this.loadInvitations()
        }
      })
    },
    removeMember(member) {
      this.$confirm(`将 ${member.username} 移出「${this.tenantName}」？其其他空间访问不会受影响。`, '移出成员', {
        type: 'warning',
        confirmButtonText: '确认移出'
      }).then(() => {
        Api.tenant.removeMember(member.id, ({ data }) => {
          if (data.code === 0) {
            this.members = this.members.filter(item => item.id !== member.id)
            this.$message.success('成员已移出')
          }
        })
      })
    },
    updateRole(member, role) {
      if (member.tenantRole === role) return
      Api.tenant.updateMemberRole(member.id, role, ({ data }) => {
        if (data.code === 0) {
          member.tenantRole = role
          this.$message.success('成员权限已更新。')
        } else {
          this.$message.error(data.msg || '更新权限失败')
        }
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.members-view { color: #15223c; }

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

.platform-note {
  margin-top: 18px;
  padding: 13px 15px;
  display: flex;
  align-items: center;
  gap: 11px;
  border: 1px solid #dbe5ff;
  border-radius: 13px;
  color: #36547e;
  background: #f2f6ff;
}

.platform-note > i {
  color: #2f6bff;
  font-size: 18px;
}

.platform-note b,
.platform-note span {
  display: block;
}

.platform-note b {
  font-size: 13px;
}

.platform-note span {
  margin-top: 3px;
  color: #71829b;
  font-size: 11px;
}

.primary-action {
  height: 42px;
  padding: 0 18px;
  border-radius: 11px;
  font-size: 14px;
  font-weight: 700;
}

.permission-grid {
  margin-top: 24px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.permission-grid article {
  padding: 18px;
  display: flex;
  align-items: center;
  gap: 13px;
  border: 1px solid #e8ecf2;
  border-radius: 17px;
  background: #fff;
}

.permission-icon {
  width: 40px;
  height: 40px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 12px;
  font-size: 16px;
}

.permission-icon.owner { color: #bd7d42; background: #fff4e9; }
.permission-icon.admin { color: #2f6bff; background: #edf3ff; }
.permission-icon.member { color: #299878; background: #eaf9f4; }

.permission-grid article > div {
  min-width: 0;
  flex: 1;
}

.permission-grid b {
  font-size: 14px;
}

.permission-grid p {
  margin: 4px 0 0;
  color: #8a94a4;
  font-size: 12px;
}

.permission-grid em {
  color: #2a3a55;
  font-size: 22px;
  font-style: normal;
  font-weight: 700;
}

.members-panel {
  margin-top: 16px;
  padding: 20px;
  border: 1px solid #e8ecf2;
  border-radius: 19px;
  background: #fff;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
}

.panel-head h2 {
  margin: 0;
  font-size: 16px;
}

.panel-head p {
  margin: 5px 0 0;
  color: #8a94a4;
  font-size: 12px;
}

.member-search {
  width: 240px;
}

.member-search ::v-deep .el-input__inner {
  height: 38px;
  border-color: #e2e8f0;
  border-radius: 10px;
}

.loading-panel {
  padding: 28px 0;
}

.member-list {
  margin-top: 14px;
}

.member-row {
  min-height: 68px;
  padding: 12px 4px;
  display: flex;
  align-items: center;
  gap: 12px;
  border-bottom: 1px solid #f0f2f6;
}

.member-row:last-child {
  border-bottom: 0;
}

.member-avatar {
  width: 39px;
  height: 39px;
  flex: none;
  display: grid;
  place-items: center;
  color: #fff;
  border-radius: 50%;
  background: linear-gradient(145deg, #365984, #66a6c1);
  font-size: 13px;
  font-weight: 750;
}

.member-main {
  min-width: 0;
  flex: 1;
}

.member-name {
  display: flex;
  align-items: center;
  gap: 7px;
}

.member-name h3 {
  margin: 0;
  font-size: 13px;
}

.self-badge {
  padding: 2px 5px;
  color: #2f6bff;
  border-radius: 5px;
  background: #edf3ff;
  font-size: 12px;
}

.member-main p {
  margin: 5px 0 0;
  color: #959eac;
  font-size: 12px;
}

.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #5f6c80;
  font-size: 12px;
}

.status-pill i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #38c7a3;
}

.member-role {
  width: 170px;
  text-align: right;
}

.role-button {
  padding: 6px 9px;
  color: #526278;
  border: 1px solid #e2e7ef;
  border-radius: 8px;
  background: #fff;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.role-button i {
  margin-left: 4px;
}

.role-static {
  color: #7b8799;
  font-size: 12px;
}

.remove-button {
  margin-left: 6px;
  color: #c45151;
}

.invitations-panel {
  margin-top: 14px;
}

.invite-result {
  margin-top: 16px;
  padding: 12px;
  border-radius: 12px;
  background: #f5f8fd;
}

.invite-result > span {
  display: block;
  margin-bottom: 8px;
  color: #5c6980;
  font-size: 12px;
  font-weight: 650;
}

.dialog-title {
  display: flex;
  align-items: center;
  gap: 9px;
  color: #15223c;
  font-size: 18px;
  font-weight: 700;
}

.dialog-title > span {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  color: #2f6bff;
  border-radius: 9px;
  background: #edf3ff;
}

.dialog-copy {
  margin: 0 0 18px;
  color: #7d899c;
  font-size: 13px;
  line-height: 1.7;
}

.field-label {
  display: block;
  margin: 16px 0 8px;
  color: #4b5970;
  font-size: 13px;
  font-weight: 700;
  text-align: left;
}

.permission-help {
  margin: 11px 0 0;
  color: #8791a1;
  font-size: 12px;
  line-height: 1.7;
  text-align: left;
}

@media (max-width: 760px) {
  .page-header {
    align-items: flex-start;
    gap: 14px;
    flex-direction: column;
  }

  .permission-grid {
    grid-template-columns: 1fr;
  }

  .panel-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .member-search {
    width: 100%;
  }

  .status-pill {
    display: none;
  }
}
</style>

<style lang="scss">
.invite-member-dialog {
  border-radius: 18px;
}

.invite-member-dialog .el-dialog__header {
  padding: 22px 24px 14px;
  border-bottom: 1px solid #edf0f5;
}

.invite-member-dialog .el-dialog__body {
  padding: 20px 24px 10px;
}

.invite-member-dialog .el-dialog__footer {
  padding: 14px 24px 22px;
}

.invite-member-dialog .el-input__inner {
  height: 44px;
  border-color: #dfe5ee;
  border-radius: 11px;
}
</style>
