<template>
  <div class="invite-page">
    <section class="invite-card">
      <div class="brand"><span></span>CompanionCloud</div>
      <div v-if="loading"><el-skeleton :rows="4" animated /></div>
      <div v-else-if="error">
        <h1>邀请不可用</h1>
        <p>{{ error }}</p>
        <el-button type="primary" @click="$router.replace('/login')">返回登录</el-button>
      </div>
      <div v-else>
        <p class="eyebrow">一次性空间邀请</p>
        <h1>加入「{{ info.tenantName }}」</h1>
        <p class="intro">邀请角色：<b>{{ roleLabel(info.role) }}</b>。令牌只能使用一次，截止 {{ formatDate(info.expiresAt) }}。</p>
        <label>邀请目标</label>
        <el-input :value="info.target" disabled />
        <label>用户名</label>
        <el-input v-model="form.username" :placeholder="info.target" />
        <label>设置密码</label>
        <el-input v-model="form.password" type="password" show-password placeholder="至少8位，包含大写、小写字母和数字" />
        <p class="hint">已有账号必须先登录，再打开此链接接受邀请；不会因点击链接绑定他人账号。</p>
        <el-button class="submit" type="primary" :loading="submitting" @click="accept">接受邀请并激活</el-button>
      </div>
    </section>
  </div>
</template>

<script>
import Api from '@/apis/api'

export default {
  name: 'InvitationAcceptView',
  data() {
    return {
      loading: true,
      submitting: false,
      error: '',
      info: {},
      form: { username: '', password: '' }
    }
  },
  mounted() {
    const token = this.$route.params.token
    Api.auth.getInvitation(token, ({ data }) => {
      this.loading = false
      if (data.code === 0) {
        this.info = data.data
        this.form.username = data.data.target
      } else {
        this.error = data.msg || '邀请不存在或已失效'
      }
    }, (err) => {
      this.loading = false
      this.error = err?.data?.msg || '邀请不存在或已失效'
    })
  },
  methods: {
    roleLabel(role) {
      return { owner: '所有者', admin: '管理员', member: '成员' }[role] || role
    },
    formatDate(value) {
      return value ? new Date(value).toLocaleString('zh-CN') : '未知'
    },
    accept() {
      if (!this.form.username.trim()) {
        this.$message.warning('请输入邀请目标用户名')
        return
      }
      this.submitting = true
      Api.auth.acceptInvitation(this.$route.params.token, this.form, ({ data }) => {
        this.submitting = false
        if (data.code !== 0) return
        this.$message.success('邀请已接受，请使用你的账号登录')
        localStorage.removeItem('token')
        this.$router.replace('/login')
      }, (err) => {
        this.submitting = false
        this.$message.error(err?.data?.msg || '邀请激活失败')
      })
    }
  }
}
</script>

<style lang="scss" scoped>
.invite-page {
  min-height: 100vh;
  padding: 24px;
  display: grid;
  place-items: center;
  color: #15223c;
  background: radial-gradient(circle at 75% 18%, #dde9ff, transparent 28%), #f0f5f9;
}
.invite-card { width: min(500px, 100%); padding: 36px; border-radius: 25px; background: #fff; box-shadow: 0 28px 75px rgba(33,58,112,.12); }
.brand { margin-bottom: 34px; display: flex; align-items: center; gap: 10px; font-weight: 750; }
.brand span { width: 28px; height: 28px; border-radius: 9px; background: linear-gradient(145deg,#14213d,#3bc3a0); }
.eyebrow { color: #2f6bff; font-size: 12px; font-weight: 700; }
h1 { margin: 10px 0; font-size: 30px; letter-spacing: -.05em; }
.intro { color: #6f7c8f; font-size: 13px; line-height: 1.75; }
label { display: block; margin: 16px 0 8px; color: #4f5d72; font-size: 12px; font-weight: 700; }
.hint { color: #8a95a5; font-size: 12px; line-height: 1.7; }
.submit { width: 100%; height: 46px; margin-top: 18px; border-radius: 11px; }
</style>
