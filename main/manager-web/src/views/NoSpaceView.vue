<template>
  <div class="empty-page">
    <section>
      <span class="mark"><i class="el-icon-office-building"></i></span>
      <p class="eyebrow">账号已登录</p>
      <h1>当前账号未被分配到空间</h1>
      <p>请联系空间所有者发送一次性邀请，或由平台超级管理员创建空间并指派 owner。</p>
      <el-button type="primary" @click="logout">退出登录</el-button>
    </section>
  </div>
</template>

<script>
export default {
  name: 'NoSpaceView',
  methods: {
    logout() {
      this.$store.dispatch('logout')
    }
  }
}
</script>

<style scoped>
.empty-page { min-height: 100vh; display: grid; place-items: center; background: #f2f6fb; color: #15223c; padding: 24px; }
section { width: min(560px, 100%); padding: 42px; border-radius: 24px; background: #fff; box-shadow: 0 24px 70px rgba(35,62,112,.1); text-align: center; }
.mark { width: 58px; height: 58px; margin: 0 auto 18px; display: grid; place-items: center; border-radius: 17px; color: #2f6bff; background: #edf3ff; font-size: 23px; }
.eyebrow { color: #2f6bff; font-size: 12px; font-weight: 700; }
h1 { margin: 10px 0; font-size: 30px; letter-spacing: -.05em; }
p { color: #7c8798; line-height: 1.8; margin-bottom: 24px; }
</style>
