<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Lock, Right, User } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import BrandMark from '@/components/common/BrandMark.vue'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const formRef = ref<FormInstance>()
const loading = ref(false)
const sessionExpired = computed(() => route.query.reason === 'expired')
const form = reactive({ account: 'admin', password: 'StoragePulse@2026', remember: false })
const rules: FormRules = {
  account: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, min: 4, message: '密码至少 4 位', trigger: 'blur' }],
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await auth.login(form.account, form.password, form.remember)
    ElMessage.success('身份验证通过，正在载入仓库')
    await router.replace(String(route.query.redirect ?? '/cockpit'))
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="login-page">
    <RouterLink class="login-page__brand" to="/"><BrandMark /></RouterLink>
    <section class="login-copy">
      <p>DIGITAL TWIN / OPERATIONS</p>
      <h1>欢迎回到<br /><em>仓库的数字现场。</em></h1>
      <p>实时感知设备、任务与库存状态，在同一个空间完成观察、判断与调度。</p>
      <div class="login-copy__scene" aria-hidden="true">
        <img src="/frames/0012.webp" alt="" />
        <i />
      </div>
    </section>
    <section class="login-panel">
      <div class="login-panel__content">
        <span class="login-panel__index">SECURE ACCESS / 01</span>
        <h2>登录运营平台</h2>
        <p>使用你的操作员账号继续</p>
        <div v-if="sessionExpired" class="session-notice">登录状态已过期，请重新验证身份</div>
        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large" @keyup.enter="submit">
          <el-form-item label="账号" prop="account"><el-input v-model="form.account" :prefix-icon="User" placeholder="请输入账号" /></el-form-item>
          <el-form-item label="密码" prop="password"><el-input v-model="form.password" :prefix-icon="Lock" type="password" show-password placeholder="请输入密码" /></el-form-item>
          <div class="form-options"><el-checkbox v-model="form.remember">保持登录</el-checkbox><a href="#" @click.prevent="ElMessage.info('演示环境请联系系统管理员')">忘记密码？</a></div>
          <el-button class="login-submit" type="primary" :loading="loading" @click="submit">进入驾驶舱 <el-icon><Right /></el-icon></el-button>
        </el-form>
        <p class="register-entry">还没有账户？<RouterLink to="/register">使用邮箱创建账户</RouterLink></p>
        <div class="demo-hint"><i /><span><strong>DEMO MODE READY</strong>已预填演示账户，可直接进入</span></div>
      </div>
      <footer><span>StoragePulse Warehouse OS</span><span>v0.1.0 / DEMO</span></footer>
    </section>
  </main>
</template>

<style scoped>
.login-page { position: relative; display: grid; grid-template-columns: 1.2fr .8fr; min-height: 100vh; background: #dce8e7; }
.login-page__brand { position: absolute; z-index: 4; top: 30px; left: 4vw; text-decoration: none; }
.login-copy { position: relative; display: flex; justify-content: center; flex-direction: column; overflow: hidden; padding: 110px 7vw 55px; background: radial-gradient(circle at 60% 55%, #eff4f0 0, #d4e3e2 53%, #b7d0d3 100%); }
.login-copy > p:first-child { position: relative; z-index: 2; margin: 0 0 22px; color: #357183; font: 700 9px/1 var(--font-display); letter-spacing: .17em; }
.login-copy h1 { position: relative; z-index: 2; margin: 0; color: #173740; font: 700 clamp(48px, 5vw, 74px)/1.03 var(--font-display); letter-spacing: -.065em; }
.login-copy h1 em { color: #df743d; font-style: normal; }
.login-copy > p:nth-of-type(2) { position: relative; z-index: 2; max-width: 450px; margin-top: 25px; color: #5e767d; font-size: 13px; line-height: 1.8; }
.login-copy__scene { position: absolute; inset: 33% -9% -10% 1%; overflow: hidden; opacity: .84; mask-image: linear-gradient(180deg, transparent, #000 17%, #000 86%, transparent); }
.login-copy__scene img { width: 100%; height: 100%; object-fit: cover; filter: saturate(.72) contrast(1.04); transform: scale(1.03); }
.login-copy__scene i { position: absolute; inset: 0; background: linear-gradient(90deg, rgba(209,227,226,.44), transparent 32%), linear-gradient(0deg, rgba(204,224,223,.7), transparent 45%); }
.login-panel { position: relative; z-index: 3; display: flex; align-items: center; justify-content: center; flex-direction: column; padding: 60px clamp(35px, 6vw, 100px) 28px; background: #f8faf7; box-shadow: -20px 0 70px rgba(36,73,80,.09); }
.login-panel__content { width: min(100%, 390px); margin: auto; }
.login-panel__index { color: #4b8796; font: 700 8px/1 var(--font-display); letter-spacing: .17em; }
.login-panel h2 { margin: 20px 0 8px; color: #183740; font: 680 32px/1 var(--font-display); letter-spacing: -.045em; }
.login-panel__content > p { margin: 0 0 35px; color: #829297; font-size: 12px; }
.session-notice { margin: -18px 0 22px; padding: 10px 12px; color: #98502e; border: 1px solid #ead1c3; border-radius: 8px; background: #fff5ef; font-size: 11px; }
.login-panel :deep(.el-form-item__label) { color: #496068; font-size: 11px; font-weight: 600; }
.login-panel :deep(.el-input__wrapper) { min-height: 47px; border-radius: 9px; background: #f1f5f2; box-shadow: 0 0 0 1px #d7e0dd inset; }
.login-panel :deep(.el-input__wrapper.is-focus) { box-shadow: 0 0 0 1px #3aa6bd inset; }
.form-options { display: flex; justify-content: space-between; align-items: center; margin: -2px 0 22px; }
.form-options a { color: #39879a; font-size: 10px; text-decoration: none; }
.login-submit { width: 100%; min-height: 48px; border: 0; border-radius: 9px; background: #153943; font-size: 12px; }
.register-entry { margin: 18px 0 0 !important; text-align: center; }.register-entry a { color: #25849a; font-weight: 650; text-decoration: none; }
.demo-hint { display: flex; align-items: center; gap: 10px; margin-top: 22px; padding: 13px; color: #748a90; border: 1px dashed #c8d7d5; border-radius: 9px; font-size: 9px; }
.demo-hint i { width: 7px; height: 7px; border-radius: 50%; background: #35bf88; box-shadow: 0 0 9px #35bf88; }
.demo-hint span { display: grid; gap: 4px; }
.demo-hint strong { color: #3a6a74; font: 700 7px/1 var(--font-display); letter-spacing: .12em; }
.login-panel footer { display: flex; justify-content: space-between; width: 100%; color: #a1afb2; font: 600 8px/1 var(--font-display); letter-spacing: .07em; }
@media (max-width: 820px) { .login-page { grid-template-columns: 1fr; } .login-copy { display: none; } .login-page__brand { left: 25px; } .login-panel { padding-top: 120px; } }
</style>
