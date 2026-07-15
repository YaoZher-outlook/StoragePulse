<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Key, Lock, Message, Right, User } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import BrandMark from '@/components/common/BrandMark.vue'
import { warehouseApi, type VerificationCodeResponse } from '@/services/api'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const formRef = ref<FormInstance>()
const sending = ref(false)
const submitting = ref(false)
const cooldown = ref(0)
const delivery = ref<VerificationCodeResponse['delivery']>()
let countdownTimer = 0

const form = reactive({
  username: '',
  email: '',
  password: '',
  confirmPassword: '',
  verificationCode: '',
  remember: false,
  agreement: true,
})

const codeButtonText = computed(() => cooldown.value > 0 ? `${cooldown.value}s 后重发` : '发送验证码')
const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{3,32}$/, message: '3–32 位字母、数字或下划线', trigger: 'blur' },
  ],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: ['blur', 'change'] },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { pattern: /^(?=.*[A-Za-z])(?=.*\d).{8,72}$/, message: '8–72 位，且同时包含字母和数字', trigger: 'blur' },
  ],
  confirmPassword: [{
    validator: (_rule, value, callback) => value === form.password ? callback() : callback(new Error('两次输入的密码不一致')),
    trigger: ['blur', 'change'],
  }],
  verificationCode: [
    { required: true, message: '请输入邮箱验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码为 6 位数字', trigger: ['blur', 'change'] },
  ],
}

function startCountdown(seconds: number) {
  window.clearInterval(countdownTimer)
  cooldown.value = Math.max(1, seconds)
  countdownTimer = window.setInterval(() => {
    cooldown.value = Math.max(0, cooldown.value - 1)
    if (cooldown.value === 0) window.clearInterval(countdownTimer)
  }, 1_000)
}

async function sendCode() {
  const valid = await formRef.value?.validateField('email').then(() => true).catch(() => false)
  if (!valid || sending.value || cooldown.value > 0) return
  sending.value = true
  try {
    const response = await warehouseApi.registration.requestCode(form.email.trim().toLowerCase())
    delivery.value = response.delivery
    startCountdown(response.retryAfter)
    ElMessage.success(response.delivery === 'SMTP' ? '验证码已发送，请检查邮箱' : '开发验证码已写入后端日志')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '验证码发送失败')
  } finally {
    sending.value = false
  }
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (!form.agreement) {
    ElMessage.warning('请先确认演示环境使用说明')
    return
  }
  submitting.value = true
  try {
    await auth.register({
      username: form.username,
      email: form.email,
      password: form.password,
      verificationCode: form.verificationCode,
    }, form.remember)
    ElMessage.success('邮箱验证通过，账户已创建')
    await router.replace(String(route.query.redirect ?? '/cockpit'))
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '注册失败')
  } finally {
    submitting.value = false
  }
}

onBeforeUnmount(() => window.clearInterval(countdownTimer))
</script>

<template>
  <main class="register-page">
    <div class="register-page__grid" aria-hidden="true" />
    <RouterLink class="register-page__brand" to="/"><BrandMark inverted /></RouterLink>

    <section class="register-story">
      <RouterLink class="back-link" to="/login"><ArrowLeft /> 返回登录</RouterLink>
      <p class="eyebrow"><i /> VERIFIED OPERATOR ACCESS</p>
      <h1>先验证邮箱，<br /><em>再进入数字现场。</em></h1>
      <p class="register-story__lead">账户、任务操作和审计记录会绑定到同一身份。注册成功后签发真实 JWT，而不是浏览器里的演示令牌。</p>
      <ol>
        <li><span>01</span><div><strong>邮箱所有权</strong><small>6 位验证码 · 10 分钟有效</small></div></li>
        <li><span>02</span><div><strong>安全存储</strong><small>密码单向加密 · 不保存明文</small></div></li>
        <li><span>03</span><div><strong>无状态访问</strong><small>Bearer JWT · 到期重新登录</small></div></li>
      </ol>
    </section>

    <section class="register-panel">
      <div class="register-panel__heading">
        <span>CREATE ACCOUNT / 02</span>
        <h2>创建操作员账户</h2>
        <p>每个注册邮箱只能绑定一个账户</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large" @keyup.enter="submit">
        <div class="field-row">
          <el-form-item label="用户名" prop="username"><el-input v-model="form.username" :prefix-icon="User" autocomplete="username" placeholder="operator_01" /></el-form-item>
          <el-form-item label="邮箱" prop="email"><el-input v-model="form.email" :prefix-icon="Message" autocomplete="email" placeholder="name@example.com" /></el-form-item>
        </div>
        <div class="field-row">
          <el-form-item label="密码" prop="password"><el-input v-model="form.password" :prefix-icon="Lock" type="password" show-password autocomplete="new-password" placeholder="至少 8 位，含字母和数字" /></el-form-item>
          <el-form-item label="确认密码" prop="confirmPassword"><el-input v-model="form.confirmPassword" :prefix-icon="Lock" type="password" show-password autocomplete="new-password" placeholder="再次输入密码" /></el-form-item>
        </div>
        <el-form-item label="邮箱验证码" prop="verificationCode">
          <div class="code-field">
            <el-input v-model="form.verificationCode" :prefix-icon="Key" maxlength="6" inputmode="numeric" autocomplete="one-time-code" placeholder="6 位数字" />
            <el-button :loading="sending" :disabled="cooldown > 0" @click="sendCode">{{ codeButtonText }}</el-button>
          </div>
        </el-form-item>
        <p v-if="delivery === 'DEVELOPMENT_LOG'" class="delivery-hint">当前为开发投递模式：验证码位于后端运行日志，不会假装邮件已发送。</p>
        <div class="register-options">
          <el-checkbox v-model="form.agreement">我了解这是课程演示环境</el-checkbox>
          <el-checkbox v-model="form.remember">在此设备保持登录</el-checkbox>
        </div>
        <el-button class="register-submit" type="primary" :loading="submitting" @click="submit">验证并创建账户 <el-icon><Right /></el-icon></el-button>
      </el-form>

      <p class="login-entry">已有账户？<RouterLink to="/login">直接登录</RouterLink></p>
      <footer><span>EMAIL VERIFIED REGISTRATION</span><span>TLS / JWT / REDIS TTL</span></footer>
    </section>
  </main>
</template>

<style scoped>
.register-page { position: relative; display: grid; grid-template-columns: minmax(440px, 1fr) minmax(560px, .92fr); min-height: 100svh; overflow: hidden; color: #dff8fb; background: #031016; }
.register-page__grid { position: absolute; inset: 0 42% 0 0; opacity: .28; background-image: linear-gradient(rgba(99,218,235,.08) 1px, transparent 1px), linear-gradient(90deg, rgba(99,218,235,.08) 1px, transparent 1px), radial-gradient(circle at 35% 50%, rgba(38,149,170,.23), transparent 48%); background-size: 72px 72px, 72px 72px, 100% 100%; mask-image: linear-gradient(90deg, #000, transparent 96%); }
.register-page__brand { position: absolute; z-index: 4; top: 30px; left: 4vw; text-decoration: none; }
.register-story { position: relative; z-index: 2; display: flex; justify-content: center; flex-direction: column; padding: 125px 6vw 70px; }
.back-link { position: absolute; top: 96px; display: inline-flex; align-items: center; gap: 7px; color: #6f929a; font-size: 11px; text-decoration: none; }.back-link svg { width: 14px; }
.eyebrow { display: flex; align-items: center; gap: 10px; margin: 0 0 26px; color: #68dfef; font: 750 10px/1 var(--font-display); letter-spacing: .16em; }.eyebrow i { width: 7px; height: 7px; border-radius: 50%; background: #5be0aa; box-shadow: 0 0 12px #5be0aa; }
.register-story h1 { max-width: 720px; margin: 0; font: 700 clamp(52px, 5.5vw, 84px)/1.02 var(--font-display); letter-spacing: -.055em; }.register-story h1 em { color: #71e3f2; font-style: normal; }
.register-story__lead { max-width: 560px; margin: 28px 0 44px; color: #78959d; font-size: 14px; line-height: 1.85; }
.register-story ol { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 1px; max-width: 680px; margin: 0; padding: 0; border: 1px solid rgba(105,213,229,.12); list-style: none; background: rgba(105,213,229,.12); }.register-story li { display: grid; gap: 22px; min-height: 132px; padding: 20px; background: rgba(3,17,23,.88); }.register-story li > span { color: #52747c; font: 700 10px/1 var(--font-display); }.register-story li div { display: grid; gap: 7px; }.register-story strong { color: #d9f4f7; font-size: 12px; }.register-story small { color: #628087; font-size: 9px; }
.register-panel { position: relative; z-index: 3; display: flex; justify-content: center; flex-direction: column; padding: 86px clamp(42px, 5vw, 86px) 28px; color: #18363f; background: #f7faf8; box-shadow: -28px 0 90px rgba(0,0,0,.25); }
.register-panel__heading { margin-bottom: 28px; }.register-panel__heading span { color: #438596; font: 750 9px/1 var(--font-display); letter-spacing: .16em; }.register-panel__heading h2 { margin: 18px 0 8px; font: 700 34px/1 var(--font-display); letter-spacing: -.045em; }.register-panel__heading p { margin: 0; color: #829397; font-size: 11px; }
.field-row { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }.register-panel :deep(.el-form-item__label) { color: #4d636a; font-size: 10px; font-weight: 650; }.register-panel :deep(.el-input__wrapper) { min-height: 46px; border-radius: 8px; background: #eef4f1; box-shadow: 0 0 0 1px #d7e2de inset; }.register-panel :deep(.el-input__wrapper.is-focus) { box-shadow: 0 0 0 1px #3397ab inset; }
.code-field { display: grid; grid-template-columns: 1fr 126px; gap: 10px; width: 100%; }.code-field .el-button { min-height: 46px; border-color: #b9d4d7; color: #267d90; background: #eef6f5; font-size: 11px; }
.delivery-hint { margin: -9px 0 16px; padding: 9px 11px; color: #855c28; border: 1px solid #eadcc2; border-radius: 7px; background: #fff9eb; font-size: 10px; line-height: 1.55; }.register-options { display: flex; justify-content: space-between; margin: -2px 0 18px; }.register-options :deep(.el-checkbox__label) { color: #657b80; font-size: 10px; }
.register-submit { width: 100%; min-height: 48px; border: 0; border-radius: 8px; background: #123943; font-size: 12px; }.login-entry { margin: 17px 0 0; color: #829397; font-size: 11px; text-align: center; }.login-entry a { color: #27859a; font-weight: 650; text-decoration: none; }
.register-panel footer { display: flex; justify-content: space-between; margin-top: auto; padding-top: 24px; color: #9cacaf; font: 650 8px/1 var(--font-display); letter-spacing: .1em; }
@media (max-width: 1050px) { .register-page { grid-template-columns: 1fr minmax(520px, .95fr); }.register-story ol { grid-template-columns: 1fr; max-width: 360px; }.register-story li { grid-template-columns: 34px 1fr; gap: 8px; min-height: auto; } }
@media (max-width: 820px) { .register-page { display: block; overflow: auto; background: #f7faf8; }.register-page__grid, .register-story { display: none; }.register-page__brand { left: 24px; filter: invert(1); }.register-panel { min-height: 100svh; padding: 110px 24px 28px; box-shadow: none; }.field-row { grid-template-columns: 1fr; gap: 0; }.register-options { align-items: flex-start; flex-direction: column; gap: 3px; }.register-panel footer { margin-top: 50px; } }
</style>
