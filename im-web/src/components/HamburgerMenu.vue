<template>
  <Teleport to="body">
    <transition name="menu-fade">
      <div v-if="visible" class="menu-overlay" @click="emit('close')" @contextmenu.prevent="emit('close')" />
    </transition>
    <transition name="menu-slide">
      <div v-if="visible" class="hamburger-menu" @click.stop>
        <!-- Section 1: 通信 -->
        <div class="menu-item" @click="emit('createGroup'); emit('close')">
          <svg class="menu-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>
          </svg>
          <span class="menu-label">新建群组</span>
        </div>
        <div class="menu-item" @click="emit('switchTab', 'contacts'); emit('close')">
          <svg class="menu-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>
          </svg>
          <span class="menu-label">通讯录</span>
        </div>

        <hr class="menu-separator" />

        <!-- Section 2: 设置 -->
        <div class="menu-item" @click="emit('openSettings'); emit('close')">
          <svg class="menu-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06A1.65 1.65 0 0 0 4.68 15a1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06A1.65 1.65 0 0 0 9 4.68V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 2 2 0 0 1-2 2h-.09a1.65 1.65 0 0 0-1.51 1z"/>
          </svg>
          <span class="menu-label">设置</span>
        </div>

        <hr class="menu-separator" />

        <!-- Section 3: 外观 -->
        <div class="menu-item" @click="emit('toggleTheme'); emit('close')">
          <svg class="menu-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path v-if="isDark" d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/>
            <template v-else>
              <circle cx="12" cy="12" r="5"/><line x1="12" y1="1" x2="12" y2="3"/><line x1="12" y1="21" x2="12" y2="23"/><line x1="4.22" y1="4.22" x2="5.64" y2="5.64"/><line x1="18.36" y1="18.36" x2="19.78" y2="19.78"/><line x1="1" y1="12" x2="3" y2="12"/><line x1="21" y1="12" x2="23" y2="12"/><line x1="4.22" y1="19.78" x2="5.64" y2="18.36"/><line x1="18.36" y1="5.64" x2="19.78" y2="4.22"/>
            </template>
          </svg>
          <span class="menu-label">{{ isDark ? '日间模式' : '夜间模式' }}</span>
        </div>
      </div>
    </transition>
  </Teleport>
</template>

<script setup lang="ts">
defineProps<{
  visible: boolean
  activeTab: 'chat' | 'contacts'
  isDark: boolean
}>()

const emit = defineEmits<{
  close: []
  createGroup: []
  switchTab: [tab: 'chat' | 'contacts']
  openSettings: []
  toggleTheme: []
}>()
</script>

<style scoped>
.menu-overlay {
  position: fixed; inset: 0; z-index: 200;
}

.hamburger-menu {
  position: fixed;
  top: 12px;
  left: 54px;
  background: var(--bg-menu);
  border-radius: 12px;
  box-shadow: 0 4px 24px rgba(0, 0, 0, 0.18);
  z-index: 201;
  min-width: 220px;
  padding: 4px 0;
  overflow: hidden;
}

.menu-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  font-size: 14px;
  cursor: pointer;
  color: var(--text-primary);
  transition: background 0.1s;
  white-space: nowrap;
  user-select: none;
}
.menu-item:hover { background: var(--bg-hover); }
.menu-item:active { background: var(--bg-active-subtle); }

.menu-icon {
  flex-shrink: 0;
  width: 20px;
  height: 20px;
  color: var(--text-secondary);
}

.menu-label {
  line-height: 1.4;
}

.menu-separator {
  margin: 4px 0;
  border: none;
  border-top: 1px solid var(--border-color);
  opacity: 0.6;
}

/* 过渡动画 — Telegram 风格从左上角展开 */
.menu-fade-enter-active,
.menu-fade-leave-active { transition: opacity 0.12s; }
.menu-fade-enter-from,
.menu-fade-leave-to { opacity: 0; }

.menu-slide-enter-active,
.menu-slide-leave-active {
  transition: transform 0.18s ease, opacity 0.12s;
  transform-origin: top left;
}
.menu-slide-enter-from,
.menu-slide-leave-to {
  transform: scale(0.92) translateY(-4px);
  opacity: 0;
}
</style>
