<template>
  <div ref="root" class="candidate-select" :class="{ disabled }">
    <el-input
      :value="value"
      :disabled="disabled"
      :placeholder="placeholder"
      maxlength="50"
      clearable
      prefix-icon="el-icon-search"
      @input="handleInput"
      @focus="open = Boolean(normalizedValue)"
    >
      <i v-if="loading" slot="suffix" class="el-icon-loading candidate-spinner"></i>
    </el-input>

    <div v-if="open && normalizedValue" class="candidate-popover">
      <button
        v-for="candidate in options"
        :key="candidate.userId"
        type="button"
        class="candidate-option"
        :class="{ selected: isSelected(candidate) }"
        @click="selectCandidate(candidate)"
      >
        <span class="candidate-avatar">{{ initial(candidate.username) }}</span>
        <span class="candidate-copy">
          <b>{{ candidate.username }}</b>
          <small>{{ accountLabel(candidate) }}</small>
        </span>
        <span v-if="candidate.tenantRole" class="candidate-role">{{ roleLabel(candidate.tenantRole) }}</span>
      </button>
      <div v-if="!loading && !options.length && queried" class="candidate-empty">
        当前搜索范围内没有匹配账号
      </div>
    </div>

    <p v-if="helperText" class="candidate-hint" :class="helperTone">
      <i :class="helperIcon"></i>{{ helperText }}
    </p>
  </div>
</template>

<script>
import Api from '@/apis/api'

export default {
  name: 'UserCandidateSelect',
  props: {
    value: { type: String, default: '' },
    placeholder: { type: String, default: '输入用户名搜索或输入新用户名' },
    allowNew: { type: Boolean, default: true },
    blockExistingMember: { type: Boolean, default: false },
    disabled: { type: Boolean, default: false },
    notFoundText: {
      type: String,
      default: '未找到该账号，接受邀请时将创建新账号'
    }
  },
  data() {
    return {
      open: false,
      loading: false,
      queried: false,
      options: [],
      scope: '',
      selected: null,
      requestId: 0,
      timer: null
    }
  },
  computed: {
    normalizedValue() {
      return this.normalize(this.value)
    },
    exactCandidate() {
      if (!this.normalizedValue) return null
      return this.options.find(item => this.normalize(item.username) === this.normalizedValue) || null
    },
    blockedByMember() {
      return this.blockExistingMember && Boolean(this.exactCandidate?.tenantRole)
    },
    blockedByStatus() {
      return Boolean(this.exactCandidate && this.exactCandidate.accountStatus !== 1)
    },
    available() {
      if (!this.normalizedValue || this.blockedByMember || this.blockedByStatus) return false
      return Boolean(this.exactCandidate) || this.allowNew
    },
    helperText() {
      if (!this.normalizedValue) return '输入 1 个字符开始搜索'
      if (this.loading) return '正在搜索当前可访问的用户范围'
      if (this.blockedByStatus) return '该账号已停用，不能用于邀请或 owner 设置'
      if (this.blockedByMember) {
        return `该用户已是空间成员（${this.roleLabel(this.exactCandidate.tenantRole)}），不能重复邀请`
      }
      if (this.exactCandidate) return '已有账号，接受邀请后复用当前登录身份'
      if (!this.queried) return '输入 1 个字符开始搜索'
      return this.allowNew ? this.notFoundText : '请选择搜索结果中的已有账号'
    },
    helperTone() {
      if (this.blockedByStatus || this.blockedByMember) return 'danger'
      if (this.exactCandidate) return 'success'
      if (this.queried && !this.loading) return this.allowNew ? 'neutral' : 'danger'
      return 'muted'
    },
    helperIcon() {
      if (this.blockedByStatus || this.blockedByMember) return 'el-icon-warning-outline'
      if (this.exactCandidate) return 'el-icon-circle-check'
      return 'el-icon-info'
    }
  },
  watch: {
    value() {
      if (this.selected && this.normalize(this.selected.username) === this.normalizedValue) {
        this.emitState()
        return
      }
      this.selected = null
      this.scheduleSearch()
    }
  },
  mounted() {
    document.addEventListener('mousedown', this.handleOutsideClick)
    if (this.normalizedValue) this.scheduleSearch()
  },
  beforeDestroy() {
    document.removeEventListener('mousedown', this.handleOutsideClick)
    clearTimeout(this.timer)
  },
  methods: {
    normalize(value) {
      return String(value || '').trim().toLowerCase()
    },
    initial(value) {
      return [...(value || '用')][0] || '用'
    },
    roleLabel(role) {
      return { owner: '所有者', admin: '管理员', member: '成员' }[role] || role
    },
    accountLabel(candidate) {
      return candidate.accountStatus === 1 ? '有效账号' : '账号已停用'
    },
    isSelected(candidate) {
      return this.selected && this.selected.userId === candidate.userId
    },
    handleInput(value) {
      this.selected = null
      this.$emit('input', value)
      this.open = Boolean(this.normalize(value))
      this.emitState()
      this.scheduleSearch()
    },
    selectCandidate(candidate) {
      this.selected = candidate
      this.open = false
      this.$emit('input', candidate.username)
      this.$emit('select', candidate)
      this.emitState()
    },
    scheduleSearch() {
      clearTimeout(this.timer)
      const requestId = ++this.requestId
      const keyword = String(this.value || '').trim()
      if (!keyword) {
        this.options = []
        this.scope = ''
        this.queried = false
        this.loading = false
        this.emitState()
        return
      }
      this.timer = setTimeout(() => this.search(keyword, requestId), 280)
    },
    search(keyword, requestId) {
      this.loading = true
      this.emitState()
      Api.auth.userCandidates(keyword, ({ data }) => {
        if (requestId !== this.requestId) return
        this.loading = false
        this.queried = true
        this.options = data.data?.items || []
        this.scope = data.data?.scope || ''
        this.selected = this.options.find(
          item => this.normalize(item.username) === this.normalize(keyword)
        ) || null
        this.open = true
        this.emitState()
      }, (error) => {
        if (requestId !== this.requestId) return
        this.loading = false
        this.queried = true
        this.options = []
        this.selected = null
        this.$message.error(error?.data?.msg || '搜索用户失败')
        this.emitState()
      })
    },
    emitState() {
      this.$emit('selection-change', {
        username: String(this.value || '').trim(),
        selected: this.selected,
        exact: this.exactCandidate,
        scope: this.scope,
        available: this.available,
        blockedByMember: this.blockedByMember,
        blockedByStatus: this.blockedByStatus,
        loading: this.loading,
        queried: this.queried
      })
    },
    handleOutsideClick(event) {
      if (this.$refs.root && !this.$refs.root.contains(event.target)) {
        this.open = false
      }
    }
  }
}
</script>

<style lang="scss" scoped>
.candidate-select {
  position: relative;
}

.candidate-spinner {
  line-height: 40px;
  color: #7b8798;
}

.candidate-popover {
  position: absolute;
  z-index: 40;
  top: calc(100% + 7px);
  left: 0;
  right: 0;
  overflow: hidden;
  border: 1px solid #e3e8f0;
  border-radius: 13px;
  background: #fff;
  box-shadow: 0 18px 42px rgba(33, 54, 88, .14);
}

.candidate-option {
  width: 100%;
  padding: 10px 12px;
  display: flex;
  align-items: center;
  gap: 10px;
  border: 0;
  border-bottom: 1px solid #f0f2f6;
  color: #26354e;
  text-align: left;
  background: #fff;
  cursor: pointer;
}

.candidate-option:last-of-type {
  border-bottom: 0;
}

.candidate-option:hover,
.candidate-option.selected {
  background: #f2f6ff;
}

.candidate-avatar {
  width: 30px;
  height: 30px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 9px;
  color: #fff;
  background: linear-gradient(145deg, #4167d8, #3bc3a0);
}

.candidate-copy {
  min-width: 0;
  flex: 1;
}

.candidate-copy b,
.candidate-copy small {
  display: block;
}

.candidate-copy b {
  overflow: hidden;
  font-size: 13px;
  text-overflow: ellipsis;
}

.candidate-copy small {
  margin-top: 3px;
  color: #8a95a5;
  font-size: 11px;
}

.candidate-role {
  padding: 3px 7px;
  border-radius: 6px;
  color: #49617d;
  font-size: 11px;
  background: #eef2f7;
}

.candidate-empty {
  padding: 15px 12px;
  color: #8a95a5;
  font-size: 12px;
}

.candidate-hint {
  min-height: 18px;
  margin: 6px 0 0;
  color: #828d9e;
  font-size: 11px;
  line-height: 1.55;
}

.candidate-hint i {
  margin-right: 4px;
}

.candidate-hint.success { color: #248064; }
.candidate-hint.danger { color: #bd5555; }
.candidate-hint.neutral { color: #7e6a4b; }

.candidate-select.disabled {
  opacity: .7;
}
</style>
