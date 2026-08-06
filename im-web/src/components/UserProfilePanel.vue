<template>
  <div class="user-profile-panel" @click.stop>
    <PanelHeader title="用户资料" :show-back="true" :show-close="true" @close="emit('close')" />

    <div v-if="profile" class="profile-body">
      <!-- 头像 + 名字 + 状态 -->
      <div class="profile-hero">
        <div class="profile-avatar" :style="{ background: avatarColor }">
          {{ initial }}
          <span v-if="profile.online" class="online-dot"></span>
        </div>
        <div class="profile-name">{{ profile.nickname }}</div>
        <div class="profile-status" :class="{ online: profile.online }">
          <template v-if="profile.online">在线</template>
          <template v-else-if="profile.lastSeenAt">最后在线 {{ formatLastSeen(profile.lastSeenAt) }}</template>
          <template v-else>离线</template>
        </div>
      </div>

      <!-- 资料信息列表 — Telegram 风格 key-value 表格 -->
      <div class="profile-section">
        <div v-if="profile.bio" class="info-row">
          <span class="info-label">简介</span>
          <span class="info-value bio-value">{{ profile.bio }}</span>
        </div>
        <div v-if="profile.phone" class="info-row">
          <span class="info-label">手机号</span>
          <span class="info-value">{{ profile.phone }}</span>
        </div>
        <div class="info-row">
          <span class="info-label">用户名</span>
          <span class="info-value">@{{ profile.username }}</span>
        </div>
        <div v-if="profile.commonGroupCount > 0" class="info-row">
          <span class="info-label">共同群聊</span>
          <span class="info-value">{{ profile.commonGroupCount }} 个</span>
        </div>
        <div v-if="profile.email" class="info-row">
          <span class="info-label">邮箱</span>
          <span class="info-value">{{ profile.email }}</span>
        </div>
        <div v-if="profile.gender && profile.gender !== 0" class="info-row">
          <span class="info-label">性别</span>
          <span class="info-value">{{ profile.gender === 1 ? '男' : '女' }}</span>
        </div>
        <div v-if="profile.birthday" class="info-row">
          <span class="info-label">生日</span>
          <span class="info-value">{{ formatBirthday(profile.birthday) }}</span>
        </div>
      </div>

      <!-- 操作按钮：查看自己的资料时不展示（参照 Telegram Desktop） -->
      <div v-if="!isSelf" class="profile-actions">
        <template v-if="profile.isFriend">
          <button class="tg-btn primary" @click="emit('sendMessage', profile.userId)">发消息</button>
          <button class="tg-btn danger" :disabled="deleteFriendLoading" @click="handleDeleteFriend">
            {{ deleteFriendLoading ? '处理中...' : '删除好友' }}
          </button>
        </template>
        <template v-else-if="profile.friendRequestStatus === 1">
          <button class="tg-btn" disabled>好友请求已发送</button>
          <button v-if="profile.canSendMessage" class="tg-btn primary" @click="emit('sendMessage', profile.userId)">发消息</button>
        </template>
        <template v-else-if="profile.friendRequestStatus === 2">
          <button class="tg-btn primary" @click="emit('acceptRequest', profile.userId)">同意</button>
          <button class="tg-btn danger" @click="emit('rejectRequest', profile.userId)">拒绝</button>
          <button class="tg-btn" @click="emit('sendMessage', profile.userId)">发消息</button>
        </template>
        <template v-else>
          <button v-if="profile.canAddFriend" class="tg-btn primary" @click="handleAddFriend">添加好友</button>
          <button v-if="profile.canSendMessage" class="tg-btn" @click="emit('sendMessage', profile.userId)">发消息</button>
        </template>
      </div>
    </div>

    <!-- 加载状态 -->
    <div v-else-if="loading" class="profile-loading">
      <div class="loading-spinner"></div>
      <span>加载中...</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted } from 'vue'
import { useMessage } from 'naive-ui'
import { getUserProfile } from '@/api/user'
import { sendFriendRequest } from '@/api/friend'
import { useFriendStore } from '@/stores/useFriendStore'
import { showConfirm } from '@/composables/useConfirm'
import type { UserProfile } from '@/types'
import PanelHeader from './PanelHeader.vue'

const props = defineProps<{
  userId?: string
  currentUserId?: string
  panelIndex?: number
}>()

const emit = defineEmits<{
  close: []
  push: [type: string, props?: Record<string, unknown>]
  sendMessage: [userId: string]
  acceptRequest: [userId: string]
  rejectRequest: [userId: string]
  friendDeleted: [userId: string]
}>()

const friendStore = useFriendStore()
const message = useMessage()
const profile = ref<UserProfile | null>(null)
const loading = ref(false)
const addFriendLoading = ref(false)
const deleteFriendLoading = ref(false)

const AVATAR_COLORS = ['#E17076', '#7BC862', '#EE7E6D', '#6EC9CB', '#65AADD', '#A695E7', '#EE7EAE', '#6EC9CB', '#FAA774', '#7BC862']

const avatarColor = computed(() => {
  if (!profile.value) return AVATAR_COLORS[0]
  return AVATAR_COLORS[Math.abs(parseInt(profile.value.userId, 10) || 0) % AVATAR_COLORS.length]
})

const initial = computed(() => {
  return profile.value?.nickname ? profile.value.nickname.charAt(0).toUpperCase() : '?'
})

/** 是否在查看自己的资料面板（Telegram 风格：查看自己时不展示操作按钮） */
const isSelf = computed(() => {
  return props.userId && props.currentUserId && String(props.userId) === String(props.currentUserId)
})

function formatLastSeen(isoStr: string | null): string {
  if (!isoStr) return ''
  try {
    const date = new Date(isoStr)
    if (isNaN(date.getTime())) return ''
    const diffMs = Date.now() - date.getTime()
    if (diffMs < 60_000) return '刚刚'
    if (diffMs < 3_600_000) return `${Math.floor(diffMs / 60_000)} 分钟前`
    if (diffMs < 86_400_000) return `${Math.floor(diffMs / 3_600_000)} 小时前`
    if (diffMs < 604_800_000) return `${Math.floor(diffMs / 86_400_000)} 天前`
    return date.toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' })
  } catch { return '' }
}

function formatBirthday(raw: string): string {
  if (!raw) return ''
  try {
    const d = new Date(raw)
    if (isNaN(d.getTime())) return raw
    return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`
  } catch { return raw }
}

async function loadProfile(): Promise<void> {
  if (!props.userId) return
  loading.value = true
  profile.value = null
  try {
    const res = await getUserProfile(props.userId)
    profile.value = res.data.data
  } catch {
    profile.value = null
  } finally {
    loading.value = false
  }
}

async function handleAddFriend(): Promise<void> {
  if (!profile.value || addFriendLoading.value) return
  addFriendLoading.value = true
  try {
    await sendFriendRequest({ toUserId: profile.value.userId, message: '' })
    await loadProfile()
  } catch { /* 拦截器已处理 */ } finally {
    addFriendLoading.value = false
  }
}

async function handleDeleteFriend(): Promise<void> {
  if (!profile.value || deleteFriendLoading.value) return
  const name = profile.value.nickname
  const ok = await showConfirm({
    content: `删除好友「${name}」？`,
    description: '你们的聊天记录和会话将会保留。',
    confirmText: '删除',
    danger: true,
  })
  if (!ok) return
  deleteFriendLoading.value = true
  try {
    await friendStore.removeFriend(profile.value!.userId)
    message.success('好友已删除')
    emit('friendDeleted', profile.value!.userId)
    emit('close')
  } catch { /* 拦截器已处理 */ } finally {
    deleteFriendLoading.value = false
  }
}

onMounted(() => { loadProfile() })
watch(() => props.userId, () => { loadProfile() })
</script>

<style scoped>
.user-profile-panel {
  display: flex; flex-direction: column; height: 100%;
}

.profile-body {
  flex: 1; overflow-y: auto; padding: 0;
}

/* ===== 头像区 — Telegram 96px 大图 ===== */
.profile-hero {
  display: flex; flex-direction: column; align-items: center;
  padding: 28px 16px 20px;
  border-bottom: 1px solid var(--border-light);
}
.profile-avatar {
  width: 96px; height: 96px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 34px; font-weight: 600;
  position: relative; margin-bottom: 14px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}
.online-dot {
  position: absolute; bottom: 4px; right: 4px;
  width: 18px; height: 18px; border-radius: 50%;
  background: #4DCD5E;
  border: 3px solid var(--bg-primary);
}
.profile-name {
  font-size: 18px; font-weight: 600; color: var(--text-primary);
  margin-bottom: 4px;
}
.profile-status {
  font-size: 13px; color: var(--text-tertiary);
}
.profile-status.online { color: #4DCD5E; }

/* ===== 信息列表 ===== */
.profile-section {
  padding: 4px 0;
}
.info-row {
  display: flex; align-items: baseline;
  padding: 12px 20px;
  border-bottom: 1px solid var(--border-light);
}
.info-row:last-child { border-bottom: none; }
.info-label {
  font-size: 14px; color: var(--text-secondary);
  width: 80px; flex-shrink: 0;
}
.info-value {
  font-size: 14px; color: var(--text-primary);
  flex: 1; text-align: right; word-break: break-all;
}

/* ===== 按钮区 — Telegram 风格 ===== */
.profile-actions {
  display: flex; flex-direction: column; gap: 10px;
  padding: 20px;
  border-top: 1px solid var(--border-light);
}

.tg-btn {
  width: 100%; padding: 12px 0; border: none; border-radius: 10px;
  font-size: 14px; font-weight: 500; cursor: pointer; font-family: inherit;
  background: var(--bg-btn-secondary); color: var(--text-primary);
  transition: all 0.12s;
}
.tg-btn:hover { background: var(--bg-btn-secondary-hover); }
.tg-btn:disabled { opacity: 0.45; cursor: not-allowed; }
.tg-btn.primary { background: var(--accent); color: #fff; }
.tg-btn.primary:hover { opacity: 0.9; }
.tg-btn.danger { background: transparent; color: var(--text-danger); }
.tg-btn.danger:hover { background: rgba(245, 108, 108, 0.08); }

/* ===== 加载 ===== */
.profile-loading {
  flex: 1; display: flex; flex-direction: column;
  align-items: center; justify-content: center; gap: 12px;
  color: var(--text-secondary); font-size: 14px;
}
.loading-spinner {
  width: 28px; height: 28px; border: 3px solid var(--border-color);
  border-top-color: var(--accent); border-radius: 50%;
  animation: spin 0.7s linear infinite;
}
@keyframes spin { to { transform: rotate(360deg); } }
</style>
