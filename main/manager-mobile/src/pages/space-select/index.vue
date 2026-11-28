<script lang="ts" setup>
import { onMounted, ref } from 'vue'
import { getAuthContext, selectTenant } from '@/api/auth'
import { toast } from '@/utils/toast'

const memberships = ref<Array<{ tenantId: string, tenantName: string, role: string }>>([])
const loading = ref(true)

onMounted(async () => {
  try {
    const context = await getAuthContext()
    memberships.value = context.memberships || []
  }
  catch (error: any) {
    toast.error(error.message || '无法加载空间')
  }
  finally {
    loading.value = false
  }
})

async function choose(tenantId: string) {
  try {
    const scope = await selectTenant(tenantId)
    uni.setStorageSync('tenantScope', JSON.stringify(scope))
    uni.reLaunch({ url: '/pages/index/index' })
  }
  catch (error: any) {
    toast.error(error.message || '进入空间失败')
  }
}
</script>

<template>
  <view class="page">
    <view class="header">
      <text class="title">选择一个空间</text>
      <text class="subtitle">普通内容请求只访问所选空间，并重新校验成员权限。</text>
    </view>
    <view v-if="loading" class="empty">正在加载空间…</view>
    <view v-else class="list">
      <view v-for="space in memberships" :key="space.tenantId" class="space" @click="choose(space.tenantId)">
        <view class="avatar">{{ (space.tenantName || '').charAt(0) || '空' }}</view>
        <view class="copy"><text class="name">{{ space.tenantName }}</text><text class="meta">{{ space.role }} · {{ space.tenantId }}</text></view>
        <text class="arrow">›</text>
      </view>
    </view>
  </view>
</template>

<style scoped>
.page { min-height: 100vh; padding: 36rpx; box-sizing: border-box; background: #f2f6fb; }
.header { margin: 24rpx 8rpx 42rpx; }
.title { display: block; color: #15223c; font-size: 54rpx; font-weight: 750; }
.subtitle { display: block; margin-top: 18rpx; color: #7c8798; font-size: 26rpx; line-height: 1.7; }
.list { display: flex; flex-direction: column; gap: 18rpx; }
.space { padding: 26rpx; display: flex; align-items: center; gap: 22rpx; border-radius: 24rpx; background: #fff; box-shadow: 0 14rpx 36rpx rgba(35,62,112,.07); }
.avatar { width: 84rpx; height: 84rpx; display: grid; place-items: center; color: #fff; border-radius: 22rpx; background: linear-gradient(145deg,#4167d8,#3bc3a0); font-size: 30rpx; }
.copy { flex: 1; }
.name { display: block; color: #25354f; font-size: 30rpx; font-weight: 650; }
.meta { display: block; margin-top: 8rpx; color: #919baa; font-size: 22rpx; }
.arrow { color: #a2aab7; font-size: 40rpx; }
.empty { padding: 80rpx 0; color: #8b95a5; text-align: center; }
</style>
