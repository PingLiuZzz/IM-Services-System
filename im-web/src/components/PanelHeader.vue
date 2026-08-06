<template>
  <div class="panel-header">
    <button v-if="showBack" class="panel-header-btn" @click="emit('close')">
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
        <polyline points="15 18 9 12 15 6" />
      </svg>
    </button>
    <div v-else class="panel-header-spacer" />

    <h1 class="panel-header-title">{{ title }}</h1>

    <slot name="action">
      <button v-if="showClose" class="panel-header-btn" @click="emit('close')">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <line x1="18" y1="6" x2="6" y2="18" />
          <line x1="6" y1="6" x2="18" y2="18" />
        </svg>
      </button>
      <div v-else-if="showBack" class="panel-header-spacer" />
    </slot>
  </div>
</template>

<script setup lang="ts">
defineProps<{
  title: string
  showBack?: boolean
  showClose?: boolean
}>()

const emit = defineEmits<{
  close: []
}>()
</script>

<style scoped>
.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: var(--panel-header-height, 56px);
  padding: 0 var(--panel-header-btn-size, 36px);
  border-bottom: 1px solid var(--border-color, #e0e0e0);
  flex-shrink: 0;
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
  transition: background-color 0.15s ease;
  flex-shrink: 0;
}
.panel-header-btn:hover {
  background: var(--bg-hover, #f0f0f0);
  color: var(--text-primary, #222);
}
.panel-header-btn:active {
  background: var(--border-color, #e0e0e0);
}
.panel-header-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.panel-header-spacer {
  width: var(--panel-header-btn-size, 36px);
  flex-shrink: 0;
}
.panel-header-title {
  flex: 1;
  font-size: var(--panel-header-title-size, 16px);
  font-weight: var(--panel-header-title-weight, 600);
  color: var(--text-primary, #222);
  text-align: left;
  padding: 0 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
