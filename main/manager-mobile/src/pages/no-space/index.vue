<script lang="ts" setup>
function logout() {
  uni.removeStorageSync('token')
  uni.removeStorageSync('tenantScope')
  uni.removeStorageSync('userInfo')
  uni.reLaunch({ url: '/pages/login/index' })
}
</script>

<template>
  <view class="page">
    <view class="card">
      <text class="eyebrow">账号已登录</text>
      <text class="title">当前账号未被分配到空间</text>
      <text class="copy">请联系空间所有者发送一次性邀请，或由平台超级管理员创建空间并指派 owner。</text>
      <button class="button" @click="logout">退出登录</button>
    </view>
  </view>
</template>

<style scoped>
.page { min-height: 100vh; padding: 48rpx; display: flex; align-items: center; background: #f2f6fb; box-sizing: border-box; }
.card { width: 100%; padding: 58rpx 42rpx; border-radius: 32rpx; background: #fff; text-align: center; }
.eyebrow { color: #2f6bff; font-size: 24rpx; font-weight: 700; }
.title { display: block; margin: 20rpx 0; color: #15223c; font-size: 42rpx; font-weight: 750; }
.copy { display: block; color: #7c8798; font-size: 27rpx; line-height: 1.8; }
.button { margin-top: 42rpx; color: #fff; border: 0; border-radius: 18rpx; background: #2f6bff; }
</style>
