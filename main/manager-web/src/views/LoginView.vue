<template>
  <div class="login-page">
    <section class="brand-stage">
      <div class="brand-row">
        <span class="brand-mark" aria-hidden="true"></span>
        <span class="brand-name">CompanionCloud</span>
      </div>

      <div class="companion-visual" aria-hidden="true">
        <span class="orbit orbit-one"></span>
        <span class="orbit orbit-two"></span>
        <span class="companion-orb">
          <span class="wave">
            <i v-for="index in 7" :key="index"></i>
          </span>
        </span>
        <span class="floating-note note-top">
          <b>虚拟伙伴随时待命</b>
          在线状态与最近互动一页掌握
        </span>
        <span class="floating-note note-bottom">
          <b>人格，是伙伴的灵魂</b>
          性格、声音、知识与记忆共同塑造回应
        </span>
      </div>

      <div class="brand-copy">
        <span class="story-chip"><i></i>你的陪伴空间，正在安静运行</span>
        <h1>每一次连接，<br>都更像陪伴。</h1>
        <p>让每个伙伴拥有独有的人格、声音和记忆，让回应更懂你，也让管理更简单。</p>
        <div class="trust-row">
          <span><b>空间隔离</b> 数据只在你的空间内流转</span>
          <span><b>成员协作</b> 权限清楚可见</span>
        </div>
      </div>
      <div class="stage-footer">CompanionCloud · 温柔而有边界的智能陪伴</div>
    </section>

    <section class="auth-stage">
      <header class="auth-header">
        <el-dropdown trigger="click" @command="changeLanguage">
          <button type="button" class="language-button">
            {{ currentLanguageText }}
            <i class="el-icon-arrow-down"></i>
          </button>
          <el-dropdown-menu slot="dropdown">
            <el-dropdown-item command="zh_CN">{{ $t("language.zhCN") }}</el-dropdown-item>
            <el-dropdown-item command="zh_TW">{{ $t("language.zhTW") }}</el-dropdown-item>
            <el-dropdown-item command="en">{{ $t("language.en") }}</el-dropdown-item>
            <el-dropdown-item command="de">{{ $t("language.de") }}</el-dropdown-item>
            <el-dropdown-item command="vi">{{ $t("language.vi") }}</el-dropdown-item>
            <el-dropdown-item command="pt_BR">{{ $t("language.ptBR") }}</el-dropdown-item>
          </el-dropdown-menu>
        </el-dropdown>
        <span class="auth-help">帮助中心</span>
      </header>

      <div class="auth-card">
        <p class="auth-eyebrow">欢迎回来</p>
        <h2>进入你的空间</h2>
        <p class="auth-subtitle">登录后继续查看虚拟伙伴、当前人格与最近的对话。</p>

        <label class="field-label">{{ isMobileLogin ? "手机号" : "用户名" }}</label>
        <div v-if="isMobileLogin" class="mobile-field">
          <el-select v-model="form.areaCode" filterable class="area-code">
            <el-option
              v-for="item in mobileAreaList"
              :key="item.key"
              :label="`${item.name} (${item.key})`"
              :value="item.key"
            />
          </el-select>
          <el-input
            v-model="form.mobile"
            placeholder="请输入手机号"
            prefix-icon="el-icon-mobile"
          />
        </div>
        <el-input
          v-else
          v-model="form.username"
          class="auth-input"
          placeholder="请输入用户名"
          prefix-icon="el-icon-user"
        />

        <label class="field-label">密码</label>
        <el-input
          v-model="form.password"
          class="auth-input"
          placeholder="请输入密码"
          prefix-icon="el-icon-lock"
          type="password"
          show-password
        />

        <label class="field-label">验证码</label>
        <div class="captcha-row">
          <el-input
            v-model="form.captcha"
            class="auth-input"
            placeholder="请输入验证码"
            prefix-icon="el-icon-key"
            @keyup.enter.native="login"
          />
          <button type="button" class="captcha-button" aria-label="刷新验证码" @click="fetchCaptcha">
            <img v-if="captchaUrl" :src="captchaUrl" alt="验证码" />
            <span v-else>点击刷新</span>
          </button>
        </div>

        <div class="login-options">
          <button v-if="enableMobileLogin" type="button" class="text-button" @click="switchLoginType">
            {{ isMobileLogin ? "使用用户名登录" : "使用手机号登录" }}
          </button>
          <button v-if="enableMobileLogin" type="button" class="text-button" @click="goToForgetPassword">
            忘记密码？
          </button>
        </div>

        <el-button class="login-button" :loading="loading" @click="login">安全登录</el-button>

        <p class="auth-legal">
          登录即表示同意
          <button type="button" @click="openPage('/user-agreement.html')">用户协议</button>
          与
          <button type="button" @click="openPage('/privacy-policy.html')">隐私政策</button>
        </p>
      </div>

      <footer class="auth-footer">
        © {{ currentYear }} CompanionCloud · 基于 xiaozhi-esp32-server 构建 · MIT
      </footer>
    </section>
  </div>
</template>

<script>
import Api from '@/apis/api'
import i18n, { changeLanguage } from '@/i18n'
import {
  getUUID,
  goToPage,
  showDanger,
  showSuccess,
  sm2Encrypt,
  validateMobile
} from '@/utils'
import { mapState } from 'vuex'

export default {
  name: 'LoginView',
  data() {
    return {
      form: {
        username: '',
        password: '',
        captcha: '',
        captchaId: '',
        areaCode: '+86',
        mobile: ''
      },
      captchaUuid: '',
      captchaUrl: '',
      isMobileLogin: false,
      loading: false,
      currentYear: new Date().getFullYear()
    }
  },
  computed: {
    ...mapState({
      enableMobileLogin: state => state.pubConfig.enableMobileLogin,
      mobileAreaList: state => state.pubConfig.mobileAreaList || [],
      sm2PublicKey: state => state.pubConfig.sm2PublicKey
    }),
    currentLanguageText() {
      const map = {
        zh_CN: this.$t('language.zhCN'),
        zh_TW: this.$t('language.zhTW'),
        en: this.$t('language.en'),
        de: this.$t('language.de'),
        vi: this.$t('language.vi'),
        pt_BR: this.$t('language.ptBR')
      }
      return map[i18n.locale] || map.zh_CN
    }
  },
  mounted() {
    this.fetchCaptcha()
    this.$store.dispatch('fetchPubConfig').then(() => {
      this.isMobileLogin = Boolean(this.enableMobileLogin)
    })
  },
  methods: {
    fetchCaptcha() {
      const token = localStorage.getItem('token')
      if (token) {
        this.getUserInfo()
        return
      }
      this.captchaUuid = getUUID()
      Api.user.getCaptcha(this.captchaUuid, (res) => {
        if (res.status === 200) {
          const blob = new Blob([res.data], { type: res.data.type })
          if (this.captchaUrl) URL.revokeObjectURL(this.captchaUrl)
          this.captchaUrl = URL.createObjectURL(blob)
        } else {
          showDanger('验证码加载失败，点击刷新')
        }
      })
    },
    switchLoginType() {
      this.isMobileLogin = !this.isMobileLogin
      this.form.username = ''
      this.form.mobile = ''
      this.form.password = ''
      this.form.captcha = ''
      this.fetchCaptcha()
    },
    changeLanguage(lang) {
      changeLanguage(lang)
    },
    validateInput(input, messageKey) {
      if (!String(input || '').trim()) {
        showDanger(this.$t(messageKey))
        return false
      }
      return true
    },
    getUserInfo() {
      Api.user.getUserInfo(({ data }) => {
        if (data.code === 0) {
          this.$store.commit('setUserInfo', data.data)
          this.bootstrapSession()
        } else {
          showDanger('用户信息获取失败')
        }
      })
    },
    bootstrapSession() {
      Api.auth.getContext(({ data }) => {
        if (data.code !== 0 || !data.data) {
          showDanger(data.msg || '无法加载账号空间')
          return
        }
        const context = data.data
        this.$store.commit('setAuthContext', context)
        const pendingInvitationPath = localStorage.getItem('pendingInvitationPath')
        if (pendingInvitationPath) {
          localStorage.removeItem('pendingInvitationPath')
          this.$store.commit('clearTenantContext')
          this.$router.replace(pendingInvitationPath)
          return
        }
        if (context.currentScope) {
          this.$store.commit('setTenantScope', context.currentScope)
          this.$router.replace('/home')
          return
        }
        if (context.platformAdmin) {
          this.$router.replace('/platform')
          return
        }
        if ((context.memberships || []).length > 1) {
          this.$router.replace('/space-select')
          return
        }
        this.$router.replace('/no-space')
      }, (error) => {
        showDanger(error?.data?.msg || '无法加载账号空间')
      })
    },
    login() {
      if (this.loading) return
      if (this.isMobileLogin) {
        if (!validateMobile(this.form.mobile, this.form.areaCode)) {
          showDanger(this.$t('login.requiredMobile'))
          return
        }
        this.form.username = this.form.areaCode + this.form.mobile
      } else if (!this.validateInput(this.form.username, 'login.requiredUsername')) {
        return
      }
      if (!this.validateInput(this.form.password, 'login.requiredPassword')) return
      if (!this.validateInput(this.form.captcha, 'login.requiredCaptcha')) return

      let encryptedPassword
      try {
        encryptedPassword = sm2Encrypt(this.sm2PublicKey, this.form.captcha + this.form.password)
      } catch (error) {
        console.error('密码加密失败:', error)
        showDanger(this.$t('sm2.encryptionFailed'))
        return
      }

      this.form.captchaId = this.captchaUuid
      this.loading = true
      Api.user.login(
        {
          username: this.form.username,
          password: encryptedPassword,
          captchaId: this.form.captchaId
        },
        ({ data }) => {
          this.loading = false
          showSuccess(this.$t('login.loginSuccess'))
          this.$store.commit('setToken', JSON.stringify(data.data))
          this.getUserInfo()
        },
        (err) => {
          this.loading = false
          showDanger((err && err.data && err.data.msg) || '登录失败')
          this.fetchCaptcha()
        }
      )
    },
    goToForgetPassword() {
      goToPage('/retrieve-password')
    },
    openPage(url) {
      const lang = this.$i18n ? this.$i18n.locale : 'zh_CN'
      const target = lang.startsWith('zh') ? url : url.replace('.html', '-en.html')
      window.open(target, '_blank')
    }
  }
}
</script>

<style lang="scss" scoped>
.login-page {
  min-height: 100vh;
  padding: 24px;
  display: grid;
  grid-template-columns: minmax(0, 1.3fr) minmax(420px, .7fr);
  background: #edf1f5;
  color: #15223c;
}

.brand-stage {
  position: relative;
  min-height: calc(100vh - 48px);
  padding: 42px 52px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-radius: 30px 0 0 30px;
  background:
    radial-gradient(circle at 76% 25%, rgba(92, 139, 255, .24), transparent 26%),
    radial-gradient(circle at 17% 77%, rgba(255, 174, 137, .18), transparent 24%),
    linear-gradient(145deg, #eef8f4, #edf4ff 55%, #f9f4ef);
}

.brand-stage::after {
  content: "";
  position: absolute;
  right: -210px;
  top: 150px;
  width: 650px;
  height: 650px;
  border: 1px solid rgba(47, 107, 255, .09);
  border-radius: 50%;
  box-shadow: 0 0 0 82px rgba(47, 107, 255, .025), 0 0 0 165px rgba(47, 107, 255, .018);
}

.brand-row {
  position: relative;
  z-index: 3;
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-mark {
  position: relative;
  width: 39px;
  height: 39px;
  border-radius: 13px;
  background: #14213d;
}

.brand-mark::before,
.brand-mark::after {
  content: "";
  position: absolute;
  border-radius: 50%;
}

.brand-mark::before {
  left: 13px;
  top: 13px;
  width: 12px;
  height: 12px;
  background: #38c7a3;
  box-shadow: 0 0 0 5px rgba(56, 199, 163, .17);
}

.brand-mark::after {
  left: 24px;
  top: 19px;
  width: 4px;
  height: 4px;
  background: #ff9b72;
}

.brand-name {
  font-size: 21px;
  font-weight: 750;
  letter-spacing: -.035em;
}

.preview-badge {
  padding: 4px 8px;
  color: #68768e;
  border-radius: 7px;
  background: rgba(255, 255, 255, .56);
  font-size: 12px;
  font-weight: 750;
  letter-spacing: .08em;
}

.brand-copy {
  position: relative;
  z-index: 3;
  max-width: 620px;
  margin-top: auto;
  margin-bottom: 72px;
}

.story-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  color: #53627a;
  border-radius: 999px;
  background: rgba(255, 255, 255, .68);
  font-size: 13px;
  font-weight: 650;
}

.story-chip i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #38c7a3;
  box-shadow: 0 0 0 5px rgba(56, 199, 163, .12);
}

.brand-copy h1 {
  margin: 24px 0 19px;
  font-size: clamp(48px, 4.6vw, 68px);
  line-height: 1.12;
  letter-spacing: -.07em;
}

.brand-copy p {
  max-width: 500px;
  margin: 0;
  color: #5c6981;
  font-size: 16px;
  line-height: 1.75;
}

.trust-row {
  margin-top: 28px;
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.trust-row span {
  padding: 9px 12px;
  color: #66748a;
  border-radius: 10px;
  background: rgba(255, 255, 255, .6);
  font-size: 12px;
}

.trust-row b {
  color: #263550;
}

.stage-footer {
  position: absolute;
  left: 52px;
  bottom: 25px;
  z-index: 3;
  color: rgba(21, 34, 60, .44);
  font-size: 12px;
}

.companion-visual {
  position: absolute;
  right: 56px;
  top: 190px;
  z-index: 1;
  width: 470px;
  height: 470px;
}

.orbit {
  position: absolute;
  left: 50%;
  top: 50%;
  border: 1px solid rgba(47, 107, 255, .17);
  border-radius: 50%;
  transform: translate(-50%, -50%) rotate(-18deg);
}

.orbit-one {
  width: 400px;
  height: 155px;
}

.orbit-two {
  width: 450px;
  height: 220px;
  transform: translate(-50%, -50%) rotate(28deg);
}

.companion-orb {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 198px;
  height: 198px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  transform: translate(-50%, -50%);
  background:
    radial-gradient(circle at 31% 24%, rgba(255, 255, 255, .94), transparent 20%),
    radial-gradient(circle at 60% 70%, rgba(111, 87, 225, .45), transparent 34%),
    linear-gradient(145deg, #8ae7d4, #5c86f1 57%, #746ce7);
  box-shadow: 0 42px 95px rgba(67, 108, 218, .32), inset -20px -18px 35px rgba(42, 56, 145, .16);
}

.companion-orb::before,
.companion-orb::after {
  content: "";
  position: absolute;
  border: 1px solid rgba(255, 255, 255, .34);
  border-radius: 50%;
}

.companion-orb::before {
  inset: 19px;
}

.companion-orb::after {
  inset: 43px;
}

.wave {
  position: relative;
  z-index: 2;
  display: flex;
  align-items: center;
  gap: 5px;
}

.wave i {
  width: 5px;
  height: 22px;
  border-radius: 8px;
  background: rgba(255, 255, 255, .72);
}

.wave i:nth-child(2),
.wave i:nth-child(6) {
  height: 36px;
}

.wave i:nth-child(3),
.wave i:nth-child(5) {
  height: 50px;
}

.wave i:nth-child(4) {
  height: 64px;
}

.floating-note {
  position: absolute;
  z-index: 3;
  padding: 12px 14px;
  color: #68768d;
  border: 1px solid rgba(255, 255, 255, .85);
  border-radius: 14px;
  background: rgba(255, 255, 255, .84);
  box-shadow: 0 18px 50px rgba(41, 70, 118, .14);
  backdrop-filter: blur(16px);
  font-size: 12px;
}

.floating-note b {
  display: block;
  margin-bottom: 4px;
  color: #17243e;
  font-size: 12px;
}

.note-top {
  right: -8px;
  top: 78px;
}

.note-bottom {
  left: -8px;
  bottom: 82px;
}

.auth-stage {
  min-height: calc(100vh - 48px);
  padding: 38px 42px;
  display: flex;
  flex-direction: column;
  border-radius: 0 30px 30px 0;
  background: #fff;
  box-shadow: 0 24px 80px rgba(33, 58, 112, .08);
}

.auth-header {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 18px;
  color: #788397;
  font-size: 12px;
}

.language-button {
  border: 0;
  background: transparent;
  color: #4e5d74;
  font: inherit;
  font-weight: 650;
  cursor: pointer;
}

.language-button i {
  margin-left: 4px;
}

.auth-card {
  width: 100%;
  max-width: 390px;
  margin: auto;
}

.auth-eyebrow {
  margin: 0 0 9px;
  color: #2f6bff;
  font-size: 13px;
  font-weight: 700;
}

.auth-card h2 {
  margin: 0;
  font-size: 34px;
  letter-spacing: -.055em;
}

.auth-subtitle {
  margin: 11px 0 29px;
  color: #7b8598;
  font-size: 14px;
  line-height: 1.65;
}

.field-label {
  display: block;
  margin: 0 0 8px;
  color: #4c5a70;
  font-size: 13px;
  font-weight: 700;
  text-align: left;
}

.auth-input,
.mobile-field {
  margin-bottom: 17px;
}

.auth-input ::v-deep .el-input__inner {
  height: 50px;
  padding-left: 38px;
  border-color: #dfe4ed;
  border-radius: 13px;
  background: #fbfcfe;
  font-size: 14px;
}

.auth-input ::v-deep .el-input__prefix {
  left: 13px;
  color: #9aa3b1;
}

.mobile-field {
  display: grid;
  grid-template-columns: 142px minmax(0, 1fr);
  gap: 10px;
}

.area-code ::v-deep .el-input__inner,
.mobile-field ::v-deep .el-input__inner {
  height: 50px;
  border-color: #dfe4ed;
  border-radius: 13px;
  font-size: 13px;
}

.captcha-row {
  margin-bottom: 13px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 150px;
  gap: 10px;
}

.captcha-row .auth-input {
  margin: 0;
}

.captcha-button {
  height: 50px;
  padding: 0;
  overflow: hidden;
  border: 1px solid #dfe4ed;
  border-radius: 13px;
  background: #f3f6fb;
  cursor: pointer;
}

.captcha-button img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.captcha-button span {
  color: #6f7d91;
  font-size: 12px;
}

.login-options {
  min-height: 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.text-button,
.create-space,
.auth-legal button {
  padding: 0;
  border: 0;
  background: transparent;
  color: #6d798c;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.login-button {
  width: 100%;
  height: 52px;
  margin-top: 5px;
  color: #fff;
  border: 0;
  border-radius: 13px;
  background: #2f6bff;
  box-shadow: 0 15px 34px rgba(47, 107, 255, .27);
  font-size: 15px;
  font-weight: 700;
}

.login-button:hover,
.login-button:focus {
  color: #fff;
  background: #245de9;
}

.create-space {
  width: 100%;
  margin-top: 19px;
  text-align: center;
}

.create-space b,
.auth-legal button {
  color: #2f6bff;
}

.auth-legal {
  margin: 24px 0 0;
  color: #9aa2b0;
  font-size: 12px;
  line-height: 1.7;
  text-align: center;
}

.auth-footer {
  margin-top: auto;
  color: #9aa2b0;
  font-size: 12px;
  text-align: center;
}

@media (max-width: 1080px) {
  .login-page {
    grid-template-columns: 1fr;
  }

  .brand-stage {
    display: none;
  }

  .auth-stage {
    min-height: calc(100vh - 48px);
    border-radius: 30px;
  }
}

@media (max-width: 560px) {
  .login-page {
    padding: 0;
  }

  .auth-stage {
    min-height: 100vh;
    padding: 28px 22px;
    border-radius: 0;
  }
}
</style>
