<template>
  <div
    :class="['session-card', { current: session.isCurrent, expanded }]"
    @click="emit('toggle')"
  >
    <!-- 设备图标 -->
    <div class="session-icon">
      <!-- Windows -->
      <svg v-if="iconClass === 'windows'" width="22" height="22" viewBox="0 0 24 24" fill="currentColor" opacity="0.7">
        <path d="M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z"/>
      </svg>
      <!-- macOS -->
      <svg v-else-if="iconClass === 'mac'" width="22" height="22" viewBox="0 0 24 24" fill="currentColor" opacity="0.7">
        <path d="M17 4c-2.5 0-4.5 1.3-5.5 3-.8-1.5-2.2-2.6-4-3-3-.5-6 2-6 6 0 7 5.5 12 10 12 2 0 4-1.5 5.5-3 1.5 1.5 3.5 3 5.5 3 4.5 0 10-5 10-12 0-4-3-6.5-6-6z"/>
      </svg>
      <!-- iPhone -->
      <svg v-else-if="iconClass === 'iphone'" width="22" height="22" viewBox="0 0 24 24" fill="currentColor" opacity="0.7">
        <rect x="6" y="1" width="12" height="22" rx="3"/>
        <line x1="12" y1="18" x2="12.01" y2="18" stroke="white" stroke-width="2.5" stroke-linecap="round"/>
      </svg>
      <!-- Android -->
      <svg v-else-if="iconClass === 'android'" width="22" height="22" viewBox="0 0 24 24" fill="currentColor" opacity="0.7">
        <rect x="5" y="2" width="14" height="20" rx="3"/>
        <circle cx="9.5" cy="8" r="1.2" fill="white" opacity="0.6"/><circle cx="14.5" cy="8" r="1.2" fill="white" opacity="0.6"/>
        <path d="M8 14h8" stroke="white" stroke-width="1.5" stroke-linecap="round" opacity="0.6"/>
      </svg>
      <!-- Linux -->
      <svg v-else-if="iconClass === 'linux'" width="22" height="22" viewBox="0 0 24 24" fill="currentColor" opacity="0.7">
        <path d="M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zM8.5 8c1-1.5 2.5-2 3.5-2s2.5.5 3.5 2M7.5 12c.5.8 1.5 1.5 2.5 1.5s1.5-.5 2-1.5m-2-1.5l-.5-1.5m3 1.5l.5-1.5"/>
      </svg>
      <!-- Web/浏览器 -->
      <svg v-else width="22" height="22" viewBox="0 0 24 24" fill="currentColor" opacity="0.7">
        <circle cx="12" cy="12" r="10"/><line x1="2" y1="12" x2="22" y2="12"/>
        <path d="M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"/>
      </svg>
    </div>

    <!-- 信息区 -->
    <div class="session-info">
      <div class="session-top-row">
        <span class="session-app-name">{{ appDisplayName }}</span>
        <span v-if="deviceName" class="session-platform">· {{ deviceName }}</span>
        <!-- 当前设备标签 Telegram 蓝色文字风格 -->
        <span v-if="session.isCurrent" class="this-device-label">此设备</span>
        <!-- 活跃指示灯 -->
        <span v-if="session.isOnline" class="active-dot" title="活跃中"></span>
      </div>
      <div class="session-subtitle">
        {{ session.ipAddress || '未知 IP' }}
        <span class="subtitle-sep">—</span>
        最后活跃: {{ session.isOnline ? '现在' : formatRelativeTime(session.lastActive) }}
      </div>

      <!-- 展开详情 + 终止按钮（Telegram Desktop 风格） -->
      <transition name="expand-detail">
        <div v-if="expanded" class="session-detail" @click.stop>
          <div class="detail-grid">
            <div class="detail-item">
              <span class="detail-label">IP 地址</span>
              <span class="detail-value">{{ session.ipAddress || '未知' }}</span>
            </div>
            <div class="detail-item">
              <span class="detail-label">登录时间</span>
              <span class="detail-value">{{ formatFullTime(session.loginAt) }}</span>
            </div>
            <div class="detail-item">
              <span class="detail-label">最后活跃</span>
              <span class="detail-value">{{ formatFullTime(session.lastActive) }}</span>
            </div>
          </div>
          <button
            v-if="!session.isCurrent"
            class="terminate-link"
            @click.stop="emit('terminate')"
          >
            终止会话
          </button>
        </div>
      </transition>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { UserSession } from '@/types'

const props = defineProps<{
  session: UserSession
  expanded: boolean
}>()

const emit = defineEmits<{
  toggle: []
  terminate: []
}>()

/** 设备名称（操作系统部分，如 "Windows 10"） */
const deviceName = computed(() => {
  const info = (props.session.deviceInfo || '').trim()
  if (!info) return ''
  const idx = info.indexOf(' · ')
  return idx > 0 ? info.substring(0, idx).trim() : ''
})

/** 应用名称（浏览器部分，如 "Chrome 120"），作为主标题 */
const appDisplayName = computed(() => {
  const info = (props.session.deviceInfo || '').trim()
  if (!info) return '未知设备'
  const idx = info.indexOf(' · ')
  return idx > 0 ? info.substring(idx + 3).trim() : info
})

/** 设备图标类型 */
const iconClass = computed(() => {
  const info = (props.session.deviceInfo || '').toLowerCase()
  if (info.includes('windows')) return 'windows'
  if (info.includes('mac')) return 'mac'
  if (info.includes('iphone')) return 'iphone'
  if (info.includes('ipad')) return 'iphone'
  if (info.includes('android')) return 'android'
  if (info.includes('linux')) return 'linux'
  return 'web'
})

function formatRelativeTime(isoStr: string): string {
  if (!isoStr) return '未知'
  try {
    const diff = Date.now() - new Date(isoStr).getTime()
    if (diff < 0) return '刚刚'
    const seconds = Math.floor(diff / 1000)
    if (seconds < 60) return '刚刚'
    const minutes = Math.floor(seconds / 60)
    if (minutes < 60) return `${minutes} 分钟前`
    const hours = Math.floor(minutes / 60)
    if (hours < 24) return `${hours} 小时前`
    const days = Math.floor(hours / 24)
    if (days < 7) return `${days} 天前`
    return new Date(isoStr).toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' })
  } catch { return isoStr }
}

function formatFullTime(isoStr: string): string {
  if (!isoStr) return '未知'
  try {
    return new Date(isoStr).toLocaleString('zh-CN', {
      year: 'numeric', month: '2-digit', day: '2-digit',
      hour: '2-digit', minute: '2-digit',
    })
  } catch { return isoStr }
}
</script>

<style scoped>
/* ===== 卡片行 — Telegram Desktop 密度 ===== */
.session-card {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 10px 20px;
  cursor: pointer;
  transition: background 0.1s;
  user-select: none;
  border-radius: 8px;
  margin: 1px 8px;
}
.session-card:hover { background: var(--bg-hover); }
.session-card.current { background: var(--bg-active-subtle); }

/* 设备图标 */
.session-icon {
  flex-shrink: 0;
  width: 38px; height: 38px;
  border-radius: 50%;
  background: var(--bg-secondary);
  display: flex; align-items: center; justify-content: center;
  color: var(--text-secondary);
  margin-top: 1px;
}
.session-card.current .session-icon {
  background: rgba(94, 170, 240, 0.12); color: var(--accent);
}

/* 信息区 */
.session-info { flex: 1; min-width: 0; }

/* 第一行：App 名称 + 平台 */
.session-top-row {
  display: flex; align-items: center; gap: 4px; flex-wrap: wrap;
}
.session-app-name {
  font-size: 14px; font-weight: 500; color: var(--text-primary);
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 160px;
}
.session-platform {
  font-size: 13px; color: var(--text-tertiary); white-space: nowrap;
}

/* "此设备" 标签 — Telegram 蓝色文字 */
.this-device-label {
  font-size: 12px; color: var(--accent); font-weight: 500;
  margin-left: 4px; white-space: nowrap;
}

/* 活跃指示灯 */
.active-dot {
  width: 7px; height: 7px; border-radius: 50%;
  background: #4DCD5E; flex-shrink: 0; margin-left: 2px;
}

/* 第二行：IP — 最后活跃 */
.session-subtitle {
  font-size: 12px; color: var(--text-tertiary); margin-top: 2px;
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.subtitle-sep { margin: 0 6px; color: var(--text-tertiary); opacity: 0.5; }

/* ===== 展开详情 ===== */
.session-detail {
  margin-top: 10px; padding-top: 10px;
  border-top: 1px solid var(--border-light);
}

.detail-grid {
  display: flex; flex-direction: column; gap: 8px;
}
.detail-item {
  display: flex; justify-content: space-between; align-items: baseline;
}
.detail-label { font-size: 12px; color: var(--text-tertiary); flex-shrink: 0; }
.detail-value { font-size: 12px; color: var(--text-secondary); text-align: right; }

/* 终止会话 — Telegram 红色文字链接 */
.terminate-link {
  display: inline-block; margin-top: 16px;
  border: none; background: transparent;
  color: var(--text-danger); font-size: 13px; font-weight: 500;
  cursor: pointer; font-family: inherit; padding: 0;
  transition: opacity 0.15s;
}
.terminate-link:hover { opacity: 0.8; }

/* 展开动画 */
.expand-detail-enter-active,
.expand-detail-leave-active { transition: all 0.2s ease; overflow: hidden; }
.expand-detail-enter-from,
.expand-detail-leave-to { opacity: 0; max-height: 0; margin-top: 0; padding-top: 0; border-top: none; }
.expand-detail-enter-to,
.expand-detail-leave-from { opacity: 1; max-height: 200px; }
</style>
