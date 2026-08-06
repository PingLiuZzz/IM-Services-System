<template>
  <div class="privacy-panel">
    <PanelHeader title="隐私与安全" :show-back="true" @close="emit('close')">
      <template #action>
        <button class="panel-header-btn" :disabled="saving" @click="handleSave">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
            <polyline points="20 6 9 17 4 12" />
          </svg>
        </button>
      </template>
    </PanelHeader>

    <div class="privacy-content">
      <div class="form-group">
        <label class="form-label">谁能添加我为好友</label>
        <select v-model="form.whoCanAddMe" class="form-select">
          <option :value="0">所有人</option>
          <option :value="1">仅共同群聊</option>
          <option :value="2">不允许</option>
        </select>
      </div>
      <div class="form-group">
        <label class="form-label">谁能看我的手机号</label>
        <select v-model="form.whoCanSeePhone" class="form-select">
          <option :value="0">所有人</option>
          <option :value="1">仅好友</option>
          <option :value="2">不允许</option>
        </select>
      </div>
      <div class="form-group">
        <label class="form-label">谁能看我的最后在线时间</label>
        <select v-model="form.whoCanSeeLastSeen" class="form-select">
          <option :value="0">所有人</option>
          <option :value="1">仅好友</option>
          <option :value="2">不允许</option>
        </select>
      </div>

      <div class="form-group">
        <label class="form-label">修改密码</label>
        <div class="password-form">
          <div class="password-input-wrap">
            <input
              v-model="passwordForm.oldPassword"
              :type="showOldPwd ? 'text' : 'password'"
              class="form-input"
              :class="{ 'input-error': pwdErrors.oldPassword }"
              placeholder="旧密码"
              @input="onPwdInput('oldPassword')"
            />
            <button type="button" class="pwd-toggle" @click="showOldPwd = !showOldPwd">
              <svg v-if="showOldPwd" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/></svg>
              <svg v-else width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94"/><path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19"/><line x1="1" y1="1" x2="23" y2="23"/></svg>
            </button>
          </div>
          <div v-if="pwdErrors.oldPassword" class="field-error">{{ pwdErrors.oldPassword }}</div>
          <div class="password-input-wrap">
            <input
              v-model="passwordForm.newPassword"
              :type="showNewPwd ? 'text' : 'password'"
              class="form-input"
              :class="{ 'input-error': pwdErrors.newPassword }"
              placeholder="新密码（6-32 位）"
              @input="onPwdInput('newPassword')"
            />
            <button type="button" class="pwd-toggle" @click="showNewPwd = !showNewPwd">
              <svg v-if="showNewPwd" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/></svg>
              <svg v-else width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94"/><path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19"/><line x1="1" y1="1" x2="23" y2="23"/></svg>
            </button>
          </div>
          <div v-if="pwdErrors.newPassword" class="field-error">{{ pwdErrors.newPassword }}</div>
          <button class="password-btn" @click="handleChangePassword" :disabled="changingPassword">
            {{ changingPassword ? '修改中...' : '修改密码' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import { updatePrivacy, changePassword, getPrivacySettings } from '@/api/user'
import { useUserStore } from '@/stores/useUserStore'
import { useConnectionStore } from '@/stores/useConnectionStore'
import { useWebSocket } from '@/composables/useWebSocket'
import PanelHeader from './PanelHeader.vue'

defineProps<{ panelIndex?: number }>()

const emit = defineEmits<{
  close: []
  push: [type: string, props?: Record<string, unknown>]
}>()

const router = useRouter()
const message = useMessage()
const userStore = useUserStore()
const connectionStore = useConnectionStore()
const { disconnect } = useWebSocket()

const saving = ref(false)
const changingPassword = ref(false)

const form = ref({
  whoCanAddMe: 0,
  whoCanSeePhone: 0,
  whoCanSeeLastSeen: 0,
})

const passwordForm = ref({
  oldPassword: '',
  newPassword: '',
})
const showOldPwd = ref(false)
const showNewPwd = ref(false)
const pwdErrors = ref({ oldPassword: '', newPassword: '' })

/** 仅允许 ASCII 可见字符，过滤中文等非 ASCII 输入 */
const ASCII_PRINTABLE = /^[\x20-\x7E]*$/

function onPwdInput(field: 'oldPassword' | 'newPassword'): void {
  const raw = passwordForm.value[field]
  const filtered = raw.replace(/[^\x20-\x7E]/g, '')
  if (filtered !== raw) {
    passwordForm.value[field] = filtered
  }
  pwdErrors.value[field] = ''
}

function validatePassword(): boolean {
  const errors = { oldPassword: '', newPassword: '' }
  const { oldPassword, newPassword } = passwordForm.value

  if (!oldPassword) {
    errors.oldPassword = '请输入旧密码'
  } else if (!ASCII_PRINTABLE.test(oldPassword)) {
    errors.oldPassword = '密码仅支持英文、数字和符号'
  } else if (oldPassword.length < 6 || oldPassword.length > 32) {
    errors.oldPassword = '密码长度 6-32 位'
  }

  if (!newPassword) {
    errors.newPassword = '请输入新密码'
  } else if (!ASCII_PRINTABLE.test(newPassword)) {
    errors.newPassword = '密码仅支持英文、数字和符号'
  } else if (newPassword.length < 6 || newPassword.length > 32) {
    errors.newPassword = '密码长度 6-32 位'
  } else if (newPassword === oldPassword) {
    errors.newPassword = '新密码不能与旧密码相同'
  }

  pwdErrors.value = errors
  return !errors.oldPassword && !errors.newPassword
}

async function handleSave() {
  if (saving.value) return
  saving.value = true
  try {
    await updatePrivacy(form.value)
  } catch (err) {
    console.error('保存失败:', err)
  } finally {
    saving.value = false
  }
}

async function handleChangePassword() {
  if (changingPassword.value) return
  if (!validatePassword()) return
  changingPassword.value = true
  try {
    await changePassword({
      oldPassword: passwordForm.value.oldPassword,
      newPassword: passwordForm.value.newPassword,
    })
    message.success('密码修改成功，请重新登录')
    disconnect()
    connectionStore.setDisconnected()
    userStore.logout()
    await router.push('/login')
  } catch (err) {
    console.error('修改密码失败:', err)
    message.error('修改密码失败，请检查旧密码是否正确')
  } finally {
    changingPassword.value = false
  }
}

async function loadSettings(): Promise<void> {
  try {
    const res = await getPrivacySettings()
    const settings = res.data.data
    form.value = {
      whoCanAddMe: settings.whoCanAddMe ?? 0,
      whoCanSeePhone: settings.whoCanSeePhone ?? 0,
      whoCanSeeLastSeen: settings.whoCanSeeLastSeen ?? 0,
    }
  } catch {
    // 加载失败时使用默认值
  }
}

onMounted(() => {
  loadSettings()
})
</script>

<style scoped>
.privacy-panel {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.privacy-content {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
}
.panel-header-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: var(--panel-header-btn-size, 36px);
  height: var(--panel-header-btn-size, 36px);
  border: none;
  background: transparent;
  border-radius: var(--panel-header-btn-radius, 8px);
  color: var(--text-secondary, #666);
  cursor: pointer;
  flex-shrink: 0;
  transition: background-color 0.15s ease;
}
.panel-header-btn:hover {
  background: var(--bg-hover, #f0f0f0);
  color: var(--text-primary, #222);
}
.panel-header-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.form-group {
  margin-bottom: 20px;
}
.form-label {
  display: block;
  font-size: 13px;
  color: var(--text-secondary, #666);
  margin-bottom: 6px;
}
.form-select {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--border-color, #e0e0e0);
  border-radius: 8px;
  font-size: 14px;
  color: var(--text-primary, #1a1a1a);
  background: var(--bg-primary, #fff);
  outline: none;
  box-sizing: border-box;
  font-family: inherit;
  cursor: pointer;
}
.form-select:focus {
  border-color: var(--accent);
}
.password-form {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.form-input {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--border-color, #e0e0e0);
  border-radius: 8px;
  font-size: 14px;
  color: var(--text-primary, #1a1a1a);
  background: var(--bg-primary, #fff);
  outline: none;
  box-sizing: border-box;
  font-family: inherit;
}
.form-input:focus {
  border-color: var(--accent);
}
.form-input.input-error {
  border-color: var(--text-danger);
}
.form-input.input-error:focus {
  border-color: var(--text-danger);
}
.field-error {
  font-size: 12px;
  color: var(--text-danger);
  padding: 2px 0 0 2px;
}
.password-input-wrap {
  position: relative;
  display: flex;
  align-items: center;
}
.password-input-wrap .form-input {
  padding-right: 40px;
}
.pwd-toggle {
  position: absolute;
  right: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: none;
  background: transparent;
  border-radius: 6px;
  color: var(--text-secondary, #666);
  cursor: pointer;
  transition: color 0.15s, background-color 0.15s;
}
.pwd-toggle:hover {
  color: var(--text-primary, #222);
  background: var(--bg-hover, #f0f0f0);
}
.password-btn {
  padding: 10px 16px;
  border: 1px solid var(--border-color, #e0e0e0);
  border-radius: 8px;
  background: transparent;
  color: var(--text-primary, #1a1a1a);
  font-size: 14px;
  cursor: pointer;
  font-family: inherit;
}
.password-btn:hover {
  background: var(--bg-hover, #f0f0f0);
}
.password-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
