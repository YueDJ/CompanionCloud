<template>
  <div class="platform-view">
    <header class="page-header">
      <p class="page-kicker">仅平台超级管理员可见</p>
      <h1>平台管理</h1>
      <p>模型、供应商、系统参数和技术设备目录在这里统一维护，不进入普通空间成员的主导航。</p>
    </header>

    <section class="platform-hero">
      <span class="platform-mark"><i class="el-icon-s-tools"></i></span>
      <div>
        <b>技术设置与业务空间已分离</b>
        <p>普通用户使用“虚拟伙伴、人格、空间成员”的产品语言；平台管理员在此处理底层实现。</p>
      </div>
    </section>

    <section class="platform-groups">
      <article v-for="group in groups" :key="group.title">
        <div class="group-head"><b>{{ group.title }}</b><span>{{ group.description }}</span></div>
        <button
          v-for="item in group.items"
          :key="item.path"
          type="button"
          class="platform-item"
          @click="$router.push(item.path)"
        >
          <span class="item-icon"><i :class="item.icon"></i></span>
          <span><b>{{ item.label }}</b><small>{{ item.description }}</small></span>
          <i class="el-icon-arrow-right"></i>
        </button>
      </article>
    </section>
  </div>
</template>

<script>
import { mapState } from 'vuex'

export default {
  name: 'PlatformView',
  computed: {
    ...mapState({ userInfo: state => state.userInfo }),
    groups() {
      return [
        {
          title: '模型与能力',
          description: '配置模型供应商、参数和功能开关',
          items: [
            { path: '/model-config', label: '模型配置', description: 'ASR、LLM、TTS 与视觉模型', icon: 'el-icon-cpu' },
            { path: '/provider-management', label: '供应商配置', description: '供应商字段与连接参数', icon: 'el-icon-connection' },
            { path: '/feature-management', label: '功能配置', description: '控制空间可见功能', icon: 'el-icon-set-up' }
          ]
        },
        {
          title: '平台资源',
          description: '共享模板、固件与固定数据',
          items: [
            { path: '/agent-template-management', label: '人格模板', description: '从模板快速创建人格', icon: 'el-icon-document-copy' },
            { path: '/ota-management', label: 'OTA 与固件', description: '固件版本与升级配置', icon: 'el-icon-upload' },
            { path: '/params-management', label: '平台参数', description: '运行时系统参数', icon: 'el-icon-s-operation' },
            { path: '/dict-management', label: '字典管理', description: '平台枚举与字典数据', icon: 'el-icon-notebook-1' },
            { path: '/replacement-word-management', label: '替换词', description: '全局语音替换规则', icon: 'el-icon-sort' }
          ]
        },
        {
          title: '系统',
          description: '服务端与平台账号',
          items: [
            { path: '/server-side-management', label: '服务端管理', description: '运行服务与连接状态', icon: 'el-icon-monitor' },
            { path: '/user-management', label: '平台用户', description: '平台账号与状态管理', icon: 'el-icon-user-solid' }
          ]
        }
      ]
    }
  },
  mounted() {
    if (!this.userInfo.superAdmin) {
      this.$router.replace('/home')
    }
  }
}
</script>

<style lang="scss" scoped>
.platform-view { color: #15223c; }

.page-header {
  max-width: 780px;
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
  line-height: 1.7;
}

.platform-hero {
  margin-top: 24px;
  padding: 24px;
  display: flex;
  align-items: center;
  gap: 16px;
  color: #fff;
  border-radius: 20px;
  background: linear-gradient(110deg, #172541, #264d8d);
  box-shadow: 0 18px 42px rgba(25, 50, 92, .14);
}

.platform-mark {
  width: 48px;
  height: 48px;
  flex: none;
  display: grid;
  place-items: center;
  color: #7de0c9;
  border: 1px solid rgba(255, 255, 255, .12);
  border-radius: 14px;
  background: rgba(255, 255, 255, .08);
  font-size: 21px;
}

.platform-hero b {
  font-size: 15px;
}

.platform-hero p {
  margin: 6px 0 0;
  color: rgba(255, 255, 255, .62);
  font-size: 12px;
  line-height: 1.6;
}

.platform-groups {
  margin-top: 16px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  align-items: start;
}

.platform-groups > article {
  padding: 19px;
  border: 1px solid #e8ecf2;
  border-radius: 18px;
  background: #fff;
}

.group-head {
  padding-bottom: 14px;
  border-bottom: 1px solid #f0f2f6;
}

.group-head b {
  display: block;
  font-size: 15px;
}

.group-head span {
  display: block;
  margin-top: 5px;
  color: #8b95a4;
  font-size: 12px;
}

.platform-item {
  width: 100%;
  min-height: 58px;
  display: flex;
  align-items: center;
  gap: 10px;
  color: #4d5c73;
  border: 0;
  border-bottom: 1px solid #f3f5f8;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.platform-item:last-child {
  border-bottom: 0;
}

.item-icon {
  width: 32px;
  height: 32px;
  flex: none;
  display: grid;
  place-items: center;
  color: #2f6bff;
  border-radius: 9px;
  background: #edf3ff;
  font-size: 15px;
}

.platform-item > span:nth-child(2) {
  min-width: 0;
  flex: 1;
}

.platform-item b {
  display: block;
  color: #3f5068;
  font-size: 12px;
}

.platform-item small {
  display: block;
  margin-top: 4px;
  color: #98a1ae;
  font-size: 12px;
}

.platform-item > i {
  color: #a1a9b6;
  font-size: 12px;
}

@media (max-width: 1000px) {
  .platform-groups {
    grid-template-columns: 1fr;
  }
}
</style>
