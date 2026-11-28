<template>
  <div class="members-view">
    <header class="page-header">
      <div>
        <p class="page-kicker">真人账号与空间权限</p>
        <h1>成员与权限</h1>
        <p>成员可以访问同一个空间中的伙伴与共享资源，具体操作由权限决定。</p>
      </div>
      <el-button v-if="canManageMembers" type="primary" class="primary-action" @click="inviteVisible = true">
        <i class="el-icon-plus"></i>
        邀请成员
      </el-button>
    </header>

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
          </div>
        </article>
      </div>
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
      <p class="dialog-copy">创建一个可直接登录的空间账号，并选择它可以使用哪些能力。</p>

      <label class="field-label">用户名</label>
      <el-input v-model="form.username" maxlength="50" placeholder="请输入成员用户名" />
      <label class="field-label">初始密码</label>
      <el-input
        v-model="form.password"
        type="password"
        show-password
        maxlength="64"
        placeholder="至少 8 个字符"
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

      <footer slot="footer" class="dialog-footer">
        <el-button :disabled="submitting" @click="inviteVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="inviteMember">创建成员</el-button>
      </footer>
    </el-dialog>
  </div>
</template>

<script>
import { mapState } from 'vuex'
import Api from '@/apis/api'
import { requestMembers } from '@/utils/partners'

export default {
  name: 'MembersView',
  data() {
    return {
      loading: true,
      members: [],
      keyword: '',
      inviteVisible: false,
      submitting: false,
      form: {
        username: '',
        password: '',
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
    canManageMembers() {
      return this.tenant.currentUserRole === 'owner'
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
    inviteMember() {
      if (!this.form.username.trim()) {
        this.$message.warning('请输入成员用户名。')
        return
      }
      if (this.form.password.length < 8) {
        this.$message.warning('初始密码至少需要 8 个字符。')
        return
      }
      this.submitting = true
      Api.tenant.createMember(
        {
          username: this.form.username.trim(),
          password: this.form.password,
          role: this.form.role
        },
        ({ data }) => {
          this.submitting = false
          if (data.code === 0) {
            this.$message.success('空间成员已创建。')
            this.inviteVisible = false
            this.form = { username: '', password: '', role: 'member' }
            this.loadData()
          } else {
            this.$message.error(data.msg || '创建成员失败')
          }
        },
        (error) => {
          this.submitting = false
          this.$message.error(error?.data?.msg || '创建成员失败')
        }
      )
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
  width: 115px;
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
