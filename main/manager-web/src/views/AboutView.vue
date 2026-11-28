<template>
  <div class="about-view">
    <header class="page-header">
      <p class="page-kicker">关于 CompanionCloud</p>
      <h1>基于开放技术，继续向前</h1>
      <p>CompanionCloud 在 xiaozhi-esp32-server 的基础上扩展了多租户空间、虚拟伙伴与人格模型。</p>
    </header>

    <section class="about-card">
      <span class="about-mark"><i class="el-icon-document"></i></span>
      <div>
        <h2>上游项目与许可证</h2>
        <p>本项目基于 <b>xinnan-tech/xiaozhi-esp32-server</b> 构建。根项目采用 MIT License，原始版权声明为 <code>Copyright (c) 2025 xinnan-tech</code>。</p>
        <a href="https://github.com/xinnan-tech/xiaozhi-esp32-server" target="_blank" rel="noopener">
          查看上游项目
          <i class="el-icon-top-right"></i>
        </a>
      </div>
    </section>

    <section class="license-card">
      <h2>MIT License 摘要</h2>
      <p>在保留原版权声明和许可声明的前提下，MIT 许可允许使用、复制、修改、合并、发布、分发、再许可和销售软件副本。软件按现状提供，不附带明示或暗示担保。</p>
      <p>CompanionCloud 新增功能的授权方式不改变上游 MIT 覆盖部分的许可义务。第三方模型、字体、插件和服务可能采用独立许可证。</p>
    </section>

    <footer>
      <span>CompanionCloud</span>
      <span>·</span>
      <span>基于 xiaozhi-esp32-server 构建</span>
      <span>·</span>
      <span>MIT</span>
    </footer>
  </div>
</template>

<script>
export default { name: 'AboutView' }
</script>

<style lang="scss" scoped>
.about-view {
  max-width: 920px;
  margin: 0 auto;
  color: #15223c;
}

.page-kicker {
  margin: 0 0 8px;
  color: #2f6bff;
  font-size: 13px;
  font-weight: 650;
}

.page-header h1 {
  margin: 0;
  font-size: 32px;
  letter-spacing: -.055em;
}

.page-header p:last-child {
  margin: 10px 0 0;
  color: #7b8697;
  font-size: 14px;
  line-height: 1.7;
}

.about-card,
.license-card {
  margin-top: 20px;
  padding: 24px;
  border: 1px solid #e8ecf2;
  border-radius: 19px;
  background: #fff;
}

.about-card {
  display: flex;
  gap: 15px;
}

.about-mark {
  width: 46px;
  height: 46px;
  flex: none;
  display: grid;
  place-items: center;
  color: #2f6bff;
  border-radius: 13px;
  background: #edf3ff;
  font-size: 19px;
}

.about-card h2,
.license-card h2 {
  margin: 0;
  font-size: 16px;
}

.about-card p,
.license-card p {
  margin: 10px 0 0;
  color: #677489;
  font-size: 13px;
  line-height: 1.8;
}

.about-card b {
  color: #34455f;
}

.about-card code {
  padding: 2px 5px;
  color: #50617a;
  border-radius: 5px;
  background: #f2f5f9;
  font-family: Consolas, monospace;
  font-size: 12px;
}

.about-card a {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-top: 15px;
  color: #2f6bff;
  font-size: 13px;
  font-weight: 650;
  text-decoration: none;
}

footer {
  margin-top: 22px;
  display: flex;
  justify-content: center;
  gap: 7px;
  color: #9aa2b0;
  font-size: 12px;
}
</style>
