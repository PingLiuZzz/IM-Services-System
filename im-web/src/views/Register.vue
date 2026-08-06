<template>
  <div class="register-page">
    <div class="register-content">
      <!-- Logo -->
      <div class="register-logo">
        <svg width="88" height="88" viewBox="0 0 240 240" fill="none" xmlns="http://www.w3.org/2000/svg">
          <circle cx="120" cy="120" r="120" fill="#2AABEE" />
          <path d="M98 175c-3.9 0-3.2-1.5-4.6-5.2L82 132.2 170 80" fill="#C8DAEA" />
          <path d="M98 175c3 0 4.3-1.4 6-3l16-15.6-20-12" fill="#A9C9DD" />
          <path d="M100 144.4l48.4 35.7c5.5 3 9.5 1.5 10.9-5.1l19.7-92.8c2-8.1-3.1-11.7-8.4-9.3L55 117.5c-7.9 3.2-7.8 7.6-1.4 9.5l29.7 9.3L152 93c3.2-2 6.2-.9 3.8 1.3" fill="#FFFFFF" />
        </svg>
      </div>

      <h1 class="register-title">创建新账号</h1>
      <p class="register-subtitle">注册一个 IM 账号开始聊天</p>

      <form class="register-form" @submit.prevent="handleRegister">
        <div class="input-group" :class="{ 'has-error': errors.username }">
          <input id="username" v-model="form.username" type="text" class="input-field" placeholder="用户名" autocomplete="username" @blur="validateField('username')" @input="errors.username = ''" />
          <span v-if="errors.username" class="input-error">{{ errors.username }}</span>
        </div>

        <div class="input-group" :class="{ 'has-error': errors.nickname }">
          <input id="nickname" v-model="form.nickname" type="text" class="input-field" placeholder="昵称" @blur="validateField('nickname')" @input="errors.nickname = ''" />
          <span v-if="errors.nickname" class="input-error">{{ errors.nickname }}</span>
        </div>

        <div class="input-group" :class="{ 'has-error': errors.password }">
          <div class="input-pw-wrap">
            <input id="password" v-model="form.password" :type="showPassword ? 'text' : 'password'" class="input-field" placeholder="密码" autocomplete="new-password" @blur="validateField('password')" @input="errors.password = ''" />
            <button type="button" class="pw-toggle" :aria-label="showPassword ? '隐藏密码' : '显示密码'" @click="showPassword = !showPassword">
              <svg v-if="!showPassword" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/></svg>
              <svg v-else width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"/><line x1="1" y1="1" x2="23" y2="23"/></svg>
            </button>
          </div>
          <span v-if="errors.password" class="input-error">{{ errors.password }}</span>
        </div>

        <div class="input-group" :class="{ 'has-error': errors.confirmPassword }">
          <div class="input-pw-wrap">
            <input id="confirmPassword" v-model="form.confirmPassword" :type="showConfirmPw ? 'text' : 'password'" class="input-field" placeholder="确认密码" autocomplete="new-password" @blur="validateField('confirmPassword')" @input="errors.confirmPassword = ''" />
            <button type="button" class="pw-toggle" :aria-label="showConfirmPw ? '隐藏密码' : '显示密码'" @click="showConfirmPw = !showConfirmPw">
              <svg v-if="!showConfirmPw" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/></svg>
              <svg v-else width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"/><line x1="1" y1="1" x2="23" y2="23"/></svg>
            </button>
          </div>
          <span v-if="errors.confirmPassword" class="input-error">{{ errors.confirmPassword }}</span>
        </div>

        <button type="submit" class="btn-submit" :disabled="loading">
          <template v-if="loading">
            <svg class="btn-spinner" width="22" height="22" viewBox="0 0 24 24" fill="none"><circle cx="12" cy="12" r="10" stroke="currentColor" stroke-width="3" stroke-linecap="round" opacity="0.25"/><path d="M12 2a10 10 0 0 1 10 10" stroke="currentColor" stroke-width="3" stroke-linecap="round"/></svg>
          </template>
          <span v-else>注册</span>
        </button>
      </form>

      <div class="register-footer">
        已有账号？<router-link to="/login" class="footer-link">去登录</router-link>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/useUserStore'
import { useMessage } from 'naive-ui'

const naiveMsg = useMessage()
const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const showPassword = ref(false)
const showConfirmPw = ref(false)

const form = reactive({ username: '', nickname: '', password: '', confirmPassword: '' })

const errors = reactive({ username: '', nickname: '', password: '', confirmPassword: '' })

function validateField(field: keyof typeof errors): boolean {
  switch (field) {
    case 'username':
      if (!form.username.trim()) { errors.username = '请输入用户名'; return false }
      if (form.username.length < 3 || form.username.length > 32) { errors.username = '用户名长度 3-32 位'; return false }
      errors.username = ''; return true
    case 'nickname':
      if (!form.nickname.trim()) { errors.nickname = '请输入昵称'; return false }
      errors.nickname = ''; return true
    case 'password':
      if (!form.password) { errors.password = '请输入密码'; return false }
      if (form.password.length < 6 || form.password.length > 32) { errors.password = '密码长度 6-32 位'; return false }
      errors.password = ''; return true
    case 'confirmPassword':
      if (!form.confirmPassword) { errors.confirmPassword = '请确认密码'; return false }
      if (form.confirmPassword !== form.password) { errors.confirmPassword = '两次密码不一致'; return false }
      errors.confirmPassword = ''; return true
  }
  return true
}

function validateAll(): boolean {
  return (['username','nickname','password','confirmPassword'] as (keyof typeof errors)[]).every(f => validateField(f))
}

async function handleRegister() {
  if (!validateAll()) return
  loading.value = true
  try {
    await userStore.register({ username: form.username, password: form.password, nickname: form.nickname })
    naiveMsg.success('注册成功')
    router.push('/chat')
  } catch { /* 拦截器已处理 */ } finally { loading.value = false }
}
</script>

<style scoped>
/* ===== 页面 ===== */
.register-page {
  display: flex; justify-content: center; align-items: center;
  min-height: 100vh; background: var(--bg-secondary);
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif;
}
.register-content {
  width: 360px; display: flex; flex-direction: column; align-items: center;
  padding: 0 20px;
}

/* ===== Logo ===== */
.register-logo { margin-bottom: 14px; }
.register-logo svg { display: block; filter: drop-shadow(0 2px 6px rgba(42,171,238,0.25)); }

/* ===== 标题 ===== */
.register-title { font-size: 24px; font-weight: 700; color: var(--text-primary); margin: 0 0 6px; }
.register-subtitle { font-size: 14px; color: var(--text-secondary); margin: 0 0 30px; }

/* ===== 表单 ===== */
.register-form { width: 100%; display: flex; flex-direction: column; gap: 16px; }

.input-group { width: 100%; }
.input-pw-wrap { position: relative; display: flex; align-items: center; }

/* Telegram Desktop 输入框 */
.input-field {
  width: 100%; height: 48px; padding: 0 44px 0 16px;
  border: 1px solid var(--border-color); border-radius: 12px;
  font-size: 15px; font-family: inherit; color: var(--text-primary);
  background: var(--bg-primary); outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
  box-sizing: border-box;
}
.input-field::placeholder { color: var(--text-tertiary); }
.input-field:focus { border-color: var(--accent); box-shadow: 0 0 0 3px rgba(77,148,255,0.12); }
.input-group.has-error .input-field { border-color: var(--text-danger); }
.input-group.has-error .input-field:focus { box-shadow: 0 0 0 3px rgba(229,57,53,0.10); }

.pw-toggle {
  position: absolute; right: 6px; top: 50%; transform: translateY(-50%);
  display: flex; align-items: center; justify-content: center;
  width: 36px; height: 36px; border: none; background: transparent;
  color: var(--text-secondary); cursor: pointer; border-radius: 50%;
  transition: color 0.12s;
}
.pw-toggle:hover { color: var(--text-primary); }

.input-error { display: block; font-size: 12px; color: var(--text-danger); margin-top: 5px; padding-left: 4px; }

/* 提交按钮 */
.btn-submit {
  display: flex; align-items: center; justify-content: center;
  width: 100%; height: 50px; border: none; border-radius: 12px;
  background: var(--accent); color: #fff; font-size: 15px;
  font-weight: 600; font-family: inherit; cursor: pointer;
  transition: all 0.15s; margin-top: 8px;
}
.btn-submit:hover:not(:disabled) { background: var(--accent-hover); }
.btn-submit:active:not(:disabled) { transform: scale(0.985); }
.btn-submit:disabled { opacity: 0.5; cursor: not-allowed; }
.btn-spinner { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* 底部 */
.register-footer { margin-top: 28px; font-size: 14px; color: var(--text-secondary); }
.footer-link { color: var(--accent); text-decoration: none; font-weight: 500; transition: opacity 0.12s; }
.footer-link:hover { opacity: 0.8; }
</style>
