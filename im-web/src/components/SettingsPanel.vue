<template>
  <div class="settings-panel">
    <PanelHeader title="设置" :show-close="true" @close="emit('close')" />

    <div class="settings-content">
      <!-- 用户卡片 — Telegram Desktop 风格 -->
      <div class="settings-user">
        <div class="user-avatar" :style="{ background: avatarColor }">{{ initial }}</div>
        <div class="user-info">
          <div class="user-name">{{ userStore.userInfo?.nickname || '' }}</div>
          <div class="user-username">@{{ userStore.userInfo?.username || '' }}</div>
          <div class="user-status">
            <span class="status-dot"></span>
            在线
          </div>
        </div>
      </div>

      <div class="settings-menu">
        <button class="menu-item" @click="emit('push', 'EditProfile')">
          <div class="menu-item-left">
            <svg class="menu-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <path d="M20 14.66V20a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h5.34"/><polygon points="18 2 22 6 12 16 8 16 8 12 18 2"/>
            </svg>
            <span>编辑资料</span>
          </div>
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6" /></svg>
        </button>
        <button class="menu-item" @click="emit('push', 'NotificationSettings')">
          <div class="menu-item-left">
            <svg class="menu-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/>
            </svg>
            <span>通知设置</span>
          </div>
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6" /></svg>
        </button>
        <button class="menu-item" @click="emit('push', 'PrivacySettings')">
          <div class="menu-item-left">
            <svg class="menu-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>
            </svg>
            <span>隐私与安全</span>
          </div>
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6" /></svg>
        </button>
        <button class="menu-item" @click="emit('push', 'Sessions')">
          <div class="menu-item-left">
            <svg class="menu-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <rect x="2" y="3" width="20" height="14" rx="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="17" x2="12" y2="21"/>
            </svg>
            <span>活跃会话</span>
          </div>
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6" /></svg>
        </button>
      </div>

      <div class="settings-footer">
        <button class="logout-btn" @click="handleLogout">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/>
          </svg>
          <span>退出登录</span>
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useUserStore } from '@/stores/useUserStore'
import { useWebSocket } from '@/composables/useWebSocket'
import PanelHeader from './PanelHeader.vue'

defineProps<{ panelIndex?: number }>()

const emit = defineEmits<{
  close: []
  push: [type: string, props?: Record<string, unknown>]
}>()

const userStore = useUserStore()
const { disconnect } = useWebSocket()

const AVATAR_COLORS = ['#E17076', '#7BC862', '#EE7E6D', '#6EC9CB', '#65AADD', '#A695E7']

const avatarColor = computed(() => {
  const id = userStore.userInfo?.userId
  return AVATAR_COLORS[Math.abs(parseInt(id || '0', 10)) % AVATAR_COLORS.length]
})

const initial = computed(() => {
  const name = userStore.userInfo?.nickname
  return name ? name.charAt(0).toUpperCase() : '?'
})

function handleLogout() {
  disconnect()
  userStore.logout()
  window.location.reload()
}
</script>

<style scoped>
.settings-panel {
  display: flex; flex-direction: column; height: 100%;
}

.settings-content {
  flex: 1; overflow-y: auto; padding: 16px;
}

/* ===== 用户卡片 — Telegram 风格 ===== */
.settings-user {
  display: flex; align-items: center; gap: 14px;
  padding: 16px; margin-bottom: 20px;
  border-radius: 14px;
  background: var(--bg-secondary);
}
.user-avatar {
  width: 54px; height: 54px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 20px; font-weight: 600; flex-shrink: 0;
}
.user-info { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.user-name {
  font-size: 16px; font-weight: 600; color: var(--text-primary);
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.user-username {
  font-size: 13px; color: var(--text-secondary);
}
.user-status {
  display: flex; align-items: center; gap: 6px;
  font-size: 12px; color: var(--accent-green); margin-top: 2px;
}
.status-dot {
  width: 7px; height: 7px; border-radius: 50%; background: #4DCD5E;
}

/* ===== 菜单列表 ===== */
.settings-menu { display: flex; flex-direction: column; gap: 2px; }

.menu-item {
  display: flex; align-items: center; justify-content: space-between;
  padding: 14px 12px; border: none; background: transparent;
  border-radius: 10px; color: var(--text-primary); font-size: 14px;
  cursor: pointer; font-family: inherit; text-align: left; width: 100%;
  transition: background 0.12s;
}
.menu-item:hover { background: var(--bg-hover); }
.menu-item-left { display: flex; align-items: center; gap: 14px; }
.menu-icon { flex-shrink: 0; color: var(--text-secondary); width: 20px; text-align: center; }

/* ===== 退出登录 — Telegram 红色文字链接风格 ===== */
.settings-footer {
  margin-top: 28px; padding: 0 4px;
}

.logout-btn {
  display: flex; align-items: center; gap: 10px;
  border: none; background: transparent; border-radius: 10px;
  color: var(--text-danger); font-size: 14px; font-weight: 500;
  cursor: pointer; font-family: inherit; padding: 12px 12px;
  transition: background 0.12s;
}
.logout-btn:hover { background: rgba(245, 108, 108, 0.08); }
</style>
