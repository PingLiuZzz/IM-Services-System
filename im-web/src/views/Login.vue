<template>
  <div class="login-page">
    <div class="login-content">
      <!-- Logo -->
      <div class="login-logo">
        <svg width="96" height="96" viewBox="0 0 240 240" fill="none" xmlns="http://www.w3.org/2000/svg">
          <circle cx="120" cy="120" r="120" fill="#2AABEE" />
          <path d="M98 175c-3.9 0-3.2-1.5-4.6-5.2L82 132.2 170 80" fill="#C8DAEA" />
          <path d="M98 175c3 0 4.3-1.4 6-3l16-15.6-20-12" fill="#A9C9DD" />
          <path d="M100 144.4l48.4 35.7c5.5 3 9.5 1.5 10.9-5.1l19.7-92.8c2-8.1-3.1-11.7-8.4-9.3L55 117.5c-7.9 3.2-7.8 7.6-1.4 9.5l29.7 9.3L152 93c3.2-2 6.2-.9 3.8 1.3" fill="#FFFFFF" />
        </svg>
      </div>

      <h1 class="login-title">登录到 IM</h1>
      <p class="login-subtitle">请输入您的账号信息以继续</p>

      <form class="login-form" @submit.prevent="handleLogin">
        <!-- 用户名 -->
        <div class="input-group" :class="{ 'has-error': usernameError }">
          <input
            v-model="form.username"
            type="text"
            class="input-field"
            placeholder="用户名"
            autocomplete="username"
            @blur="validateUsername"
            @input="usernameError = ''"
          />
          <span v-if="usernameError" class="input-error">{{ usernameError }}</span>
        </div>

        <!-- 密码 -->
        <div class="input-group" :class="{ 'has-error': passwordError }">
          <div class="input-pw-wrap">
            <input
              v-model="form.password"
              :type="showPassword ? 'text' : 'password'"
              class="input-field"
              placeholder="密码"
              autocomplete="current-password"
              @blur="validatePassword"
              @input="passwordError = ''"
            />
            <button type="button" class="pw-toggle" :aria-label="showPassword ? '隐藏密码' : '显示密码'" @click="showPassword = !showPassword">
              <svg v-if="!showPassword" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/></svg>
              <svg v-else width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"/><line x1="1" y1="1" x2="23" y2="23"/></svg>
            </button>
          </div>
          <span v-if="passwordError" class="input-error">{{ passwordError }}</span>
        </div>

        <button type="submit" class="btn-submit" :disabled="loading">
          <template v-if="loading">
            <svg class="btn-spinner" width="22" height="22" viewBox="0 0 24 24" fill="none"><circle cx="12" cy="12" r="10" stroke="currentColor" stroke-width="3" stroke-linecap="round" opacity="0.25"/><path d="M12 2a10 10 0 0 1 10 10" stroke="currentColor" stroke-width="3" stroke-linecap="round"/></svg>
          </template>
          <span v-else>登录</span>
        </button>
      </form>

      <div class="login-footer">
        还没有账号？<router-link to="/register" class="footer-link">注册新账号</router-link>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useUserStore } from '@/stores/useUserStore'
import { useMessage } from 'naive-ui'

const naiveMsg = useMessage()
const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const loading = ref(false)
const showPassword = ref(false)
const usernameError = ref('')
const passwordError = ref('')

const form = reactive({ username: '', password: '' })

function validateUsername() {
  if (!form.username.trim()) { usernameError.value = '请输入用户名'; return false }
  return true
}

function validatePassword() {
  if (!form.password) { passwordError.value = '请输入密码'; return false }
  return true
}

async function handleLogin() {
  if (!validateUsername() || !validatePassword()) return
  loading.value = true
  try {
    await userStore.login(form)
    naiveMsg.success('登录成功')
    const redirect = route.query.redirect as string
    router.push(redirect || '/chat')
  } catch { /* 拦截器已处理 */ } finally { loading.value = false }
}
</script>

<style scoped>
/* ===== 页面 ===== */
.login-page {
  display: flex; justify-content: center; align-items: center;
  min-height: 100vh; background: var(--bg-secondary);
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif;
}
.login-content {
  width: 360px; display: flex; flex-direction: column; align-items: center;
  padding: 0 20px;
}

/* ===== Logo ===== */
.login-logo { margin-bottom: 16px; }
.login-logo svg { display: block; filter: drop-shadow(0 2px 6px rgba(42,171,238,0.25)); }

/* ===== 标题 ===== */
.login-title { font-size: 24px; font-weight: 700; color: var(--text-primary); margin: 0 0 6px; }
.login-subtitle { font-size: 14px; color: var(--text-secondary); margin: 0 0 36px; }

/* ===== 表单 ===== */
.login-form { width: 100%; display: flex; flex-direction: column; gap: 18px; }

.input-group { width: 100%; }
.input-pw-wrap { position: relative; display: flex; align-items: center; }

/* Telegram Desktop 风格输入框 — 无标签、大圆角、呼吸感 */
.input-field {
  width: 100%; height: 50px; padding: 0 44px 0 16px;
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

/* 密码可见切换 */
.pw-toggle {
  position: absolute; right: 6px; top: 50%; transform: translateY(-50%);
  display: flex; align-items: center; justify-content: center;
  width: 36px; height: 36px; border: none; background: transparent;
  color: var(--text-secondary); cursor: pointer; border-radius: 50%;
  transition: color 0.12s;
}
.pw-toggle:hover { color: var(--text-primary); }

/* 错误提示 */
.input-error { display: block; font-size: 12px; color: var(--text-danger); margin-top: 6px; padding-left: 4px; }

/* 提交按钮 */
.btn-submit {
  display: flex; align-items: center; justify-content: center;
  width: 100%; height: 50px; border: none; border-radius: 12px;
  background: var(--accent); color: #fff; font-size: 15px;
  font-weight: 600; font-family: inherit; cursor: pointer;
  transition: all 0.15s; margin-top: 10px;
}
.btn-submit:hover:not(:disabled) { background: var(--accent-hover); }
.btn-submit:active:not(:disabled) { transform: scale(0.985); }
.btn-submit:disabled { opacity: 0.5; cursor: not-allowed; }
.btn-spinner { animation: spin 0.8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* 底部 */
.login-footer { margin-top: 32px; font-size: 14px; color: var(--text-secondary); }
.footer-link { color: var(--accent); text-decoration: none; font-weight: 500; transition: opacity 0.12s; }
.footer-link:hover { opacity: 0.8; }
</style>
