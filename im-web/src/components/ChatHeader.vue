<template>
  <header class="chat-header">
    <div class="header-left" @click="emit('openProfile')" style="cursor: pointer;">
      <div class="header-avatar" :style="{ background: avatarColor }">
        <template v-if="roomType === 1">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"/></svg>
        </template>
        <template v-else-if="roomType === 0">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 14H5.17L4 17.17V4h16v12z"/></svg>
        </template>
        <template v-else>{{ initial }}</template>
      </div>
      <div class="header-info">
        <div class="header-title">{{ title }}</div>
        <div class="header-subtitle" :class="{ online: isOnline }">
          <span v-if="isOnline" class="online-indicator"></span>
          {{ subtitle }}
        </div>
      </div>
    </div>
    <div class="header-actions">
      <button class="btn-icon" title="搜索" @click="emit('search')">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="8" /><line x1="21" y1="21" x2="16.65" y2="16.65" /></svg>
      </button>
      <button class="btn-icon" title="语音通话" @click="emit('call', 'audio')">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7A2 2 0 0 1 22 16.92z"/></svg>
      </button>
      <button class="btn-icon" title="视频通话" @click="emit('call', 'video')">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M23 7l-7 5 7 5V7z"/><rect x="1" y="5" width="15" height="14" rx="2" ry="2"/></svg>
      </button>
      <button class="btn-icon" title="更多" @click="emit('openProfile')">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="5" r="1" /><circle cx="12" cy="12" r="1" /><circle cx="12" cy="19" r="1" /></svg>
      </button>
    </div>
  </header>
</template>

<script setup lang="ts">
defineProps<{
  title: string
  subtitle: string
  isOnline: boolean
  avatarColor: string
  initial: string
  roomType: number
}>()

const emit = defineEmits<{
  openProfile: []
  search: []
  call: [type: 'audio' | 'video']
}>()
</script>

<style scoped>
.chat-header { display: flex; align-items: center; justify-content: space-between; padding: 0 16px; height: 56px; background: var(--bg-primary); border-bottom: 1px solid var(--border-color); box-sizing: border-box; flex-shrink: 0; }
.header-left { display: flex; align-items: center; gap: 12px; }
.header-avatar { width: 42px; height: 42px; border-radius: 50%; display: flex; align-items: center; justify-content: center; color: #fff; font-size: 16px; font-weight: 600; flex-shrink: 0; }
.header-info { min-width: 0; }
.header-title { font-size: 15px; font-weight: 600; color: var(--text-primary); line-height: 1.3; }
.header-subtitle { font-size: 13px; color: var(--text-secondary); display: flex; align-items: center; gap: 6px; }
.header-subtitle.online { color: var(--accent-green); }
.online-indicator {
  width: 8px; height: 8px; border-radius: 50%;
  background: var(--accent-green);
  animation: onlinePulse 2s ease-in-out infinite;
}
@keyframes onlinePulse {
  0%, 100% { opacity: 1; transform: scale(1); }
  50% { opacity: 0.5; transform: scale(0.85); }
}
.header-actions { display: flex; align-items: center; gap: 4px; }
.btn-icon { display: flex; align-items: center; justify-content: center; width: 40px; height: 40px; border: none; background: transparent; border-radius: 50%; color: var(--text-secondary); cursor: pointer; transition: background 0.12s; }
.btn-icon:hover:not(:disabled) { background: var(--bg-secondary); color: var(--text-primary); }
</style>
