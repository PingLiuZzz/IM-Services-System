<template>
  <nav class="icon-bar">
    <button class="icon-btn" title="菜单" @click.stop="emit('toggleMenu')">
      <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><line x1="4" y1="6" x2="20" y2="6" /><line x1="4" y1="12" x2="20" y2="12" /><line x1="4" y1="18" x2="20" y2="18" /></svg>
    </button>

    <button
      class="icon-btn"
      :class="{ active: activeTab === 'chat' }"
      title="全部聊天"
      @click="emit('selectTab', 'chat')"
    >
      <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z" /></svg>
      <span v-if="unreadTotal > 0" class="icon-badge">{{ unreadTotal > 99 ? '99+' : unreadTotal }}</span>
    </button>

    <button
      class="icon-btn"
      :class="{ active: activeTab === 'contacts' }"
      title="通讯录"
      @click="emit('selectTab', 'contacts')"
    >
      <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>
      <span v-if="pendingCount > 0" class="icon-badge">{{ pendingCount > 99 ? '99+' : pendingCount }}</span>
    </button>

  </nav>
</template>

<script setup lang="ts">
defineProps<{
  activeTab: 'chat' | 'contacts'
  unreadTotal: number
  pendingCount: number
}>()

const emit = defineEmits<{
  toggleMenu: []
  selectTab: [tab: 'chat' | 'contacts']
}>()
</script>

<style scoped>
.icon-bar {
  width: 48px;
  min-width: 48px;
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 8px 0;
  background: var(--bg-chat);
  border-right: 1px solid var(--border-color);
  user-select: none;
}
.icon-btn {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border: none;
  background: transparent;
  border-radius: 50%;
  color: var(--text-secondary);
  cursor: pointer;
  margin: 1px 0;
  transition: background 0.15s, color 0.15s;
}
.icon-btn:hover { background: var(--bg-hover); color: var(--text-primary); }
.icon-btn.active { background: var(--bg-active); color: #fff; }
.icon-badge {
  position: absolute;
  top: 2px;
  right: 2px;
  min-width: 16px;
  height: 16px;
  font-size: 10px;
  font-weight: 700;
  background: var(--text-danger, #f56c6c);
  color: #fff;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0 4px;
  line-height: 1;
}
</style>
