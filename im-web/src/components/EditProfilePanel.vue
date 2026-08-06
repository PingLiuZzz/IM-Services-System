<template>
  <div class="edit-profile-panel">
    <PanelHeader title="编辑资料" :show-back="true" @close="emit('close')">
      <template #action>
        <button class="panel-header-btn" :disabled="saving" @click="handleSave">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
            <polyline points="20 6 9 17 4 12" />
          </svg>
        </button>
      </template>
    </PanelHeader>

    <div class="edit-content">
      <!-- 头像 -->
      <div class="avatar-section">
        <label class="avatar-upload">
          <div class="avatar-preview" :style="avatarStyle">
            <template v-if="!form.avatar">{{ initial }}</template>
            <svg v-else class="avatar-edit-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"/><circle cx="12" cy="13" r="4"/></svg>
          </div>
          <span class="avatar-hint">点击更换头像</span>
          <input type="file" accept="image/*" hidden @change="handleAvatarUpload" />
        </label>
      </div>

      <!-- 用户名（只读） -->
      <div class="form-group">
        <label class="form-label">用户名</label>
        <div class="form-readonly">@{{ userStore.userInfo?.username || '' }}</div>
      </div>

      <div class="form-group">
        <label class="form-label">昵称</label>
        <input v-model="form.nickname" class="form-input" placeholder="输入昵称" />
      </div>
      <div class="form-group">
        <label class="form-label">手机号</label>
        <input v-model="form.phone" class="form-input" placeholder="输入手机号" />
      </div>
      <div class="form-group">
        <label class="form-label">邮箱</label>
        <input v-model="form.email" type="email" class="form-input" placeholder="输入邮箱" />
      </div>
      <div class="form-group">
        <label class="form-label">性别</label>
        <select v-model="form.gender" class="form-select">
          <option :value="0">未设置</option>
          <option :value="1">男</option>
          <option :value="2">女</option>
        </select>
      </div>
      <div class="form-group">
        <label class="form-label">生日</label>
        <BirthdayPicker v-model="form.birthday" />
      </div>
      <div class="form-group">
        <label class="form-label">个性签名</label>
        <textarea v-model="form.bio" class="form-textarea" placeholder="输入个性签名" rows="3" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { useUserStore } from '@/stores/useUserStore'
import { updateProfileExtended } from '@/api/user'
import PanelHeader from './PanelHeader.vue'
import BirthdayPicker from './BirthdayPicker.vue'
import { uploadFile } from '@/api/file'

defineProps<{ panelIndex?: number }>()

const emit = defineEmits<{
  close: []
  push: [type: string, props?: Record<string, unknown>]
}>()

const userStore = useUserStore()
const saving = ref(false)

const AVATAR_COLORS = ['#E17076', '#7BC862', '#EE7E6D', '#6EC9CB', 'var(--accent)', '#A695E7']

const form = ref({
  nickname: userStore.userInfo?.nickname || '',
  phone: userStore.userInfo?.phone || '',
  email: userStore.userInfo?.email || '',
  gender: userStore.userInfo?.gender ?? 0,
  birthday: userStore.userInfo?.birthday || '',
  bio: userStore.userInfo?.bio || '',
  avatar: userStore.userInfo?.avatar || '',
})

const initial = computed(() => {
  const name = form.value.nickname || userStore.userInfo?.nickname
  return name ? name.charAt(0).toUpperCase() : '?'
})

const avatarStyle = computed(() => {
  if (form.value.avatar) {
    return { backgroundImage: `url(${form.value.avatar})`, backgroundSize: 'cover', backgroundPosition: 'center' }
  }
  const id = userStore.userInfo?.userId || '0'
  return { background: AVATAR_COLORS[Math.abs(parseInt(id, 10)) % AVATAR_COLORS.length] }
})

async function handleAvatarUpload(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  try {
    const res = await uploadFile(file, 'image')
    form.value.avatar = res.data.data.url
  } catch (err) {
    console.error('头像上传失败:', err)
  }
  input.value = ''
}

async function handleSave(): Promise<void> {
  if (saving.value) return
  saving.value = true
  try {
    await updateProfileExtended({
      nickname: form.value.nickname,
      phone: form.value.phone || undefined,
      email: form.value.email || undefined,
      gender: form.value.gender || undefined,
      birthday: form.value.birthday || undefined,
      bio: form.value.bio,
      avatar: form.value.avatar || undefined,
    })
    if (userStore.userInfo) {
      userStore.userInfo.nickname = form.value.nickname
      userStore.userInfo.phone = form.value.phone
      userStore.userInfo.email = form.value.email
      userStore.userInfo.gender = form.value.gender
      userStore.userInfo.birthday = form.value.birthday
      userStore.userInfo.bio = form.value.bio
      if (form.value.avatar) userStore.userInfo.avatar = form.value.avatar
      localStorage.setItem('im_user', JSON.stringify(userStore.userInfo))
    }
    emit('close')
  } catch (err) {
    console.error('保存失败:', err)
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.edit-profile-panel {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.edit-content {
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

/* 头像区域 */
.avatar-section {
  display: flex;
  justify-content: center;
  margin-bottom: 20px;
}
.avatar-upload {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}
.avatar-preview {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 28px;
  font-weight: 600;
  position: relative;
  transition: opacity 0.2s;
}
.avatar-upload:hover .avatar-preview {
  opacity: 0.8;
}
.avatar-edit-icon {
  opacity: 0.7;
}
.avatar-hint {
  font-size: 12px;
  color: var(--text-secondary, #666);
}

/* 只读字段 */
.form-readonly {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--border-light, #f0f0f0);
  border-radius: 8px;
  font-size: 14px;
  color: var(--text-secondary, #666);
  background: var(--bg-secondary, #f5f5f5);
  box-sizing: border-box;
}

.form-group {
  margin-bottom: 16px;
}
.form-label {
  display: block;
  font-size: 13px;
  color: var(--text-secondary, #666);
  margin-bottom: 6px;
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
.form-textarea {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--border-color, #e0e0e0);
  border-radius: 8px;
  font-size: 14px;
  color: var(--text-primary, #1a1a1a);
  background: var(--bg-primary, #fff);
  outline: none;
  resize: vertical;
  box-sizing: border-box;
  font-family: inherit;
}
.form-textarea:focus {
  border-color: var(--accent);
}
</style>
