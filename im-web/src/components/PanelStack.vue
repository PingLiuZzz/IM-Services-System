<template>
  <div v-if="panels.length > 0" class="panel-stack">
    <transition :name="transitionName" mode="out-in">
      <div
        :key="currentKey"
        class="panel-layer"
      >
        <component
          :is="getComponent(currentPanel.type)"
          v-bind="currentPanel.props ?? {}"
          :panel-index="0"
          @close="popPanel"
          @push="(type: string, props?: Record<string, unknown>) => pushPanel(type as PanelType, props)"
          @send-message="(userId: string) => emit('sendMessage', userId)"
          @accept-request="(userId: string) => emit('acceptRequest', userId)"
          @reject-request="(userId: string) => emit('rejectRequest', userId)"
          @friend-deleted="(userId: string) => emit('friendDeleted', userId)"
          @refresh="emit('refresh')"
        />
      </div>
    </transition>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, defineAsyncComponent, type Component } from 'vue'
import type { PanelType, PanelEntry } from '@/types'

const panels = ref<PanelEntry[]>([])
const transitionName = ref('panel-slide-forward')

const componentMap: Record<PanelType, Component> = {
  Profile: defineAsyncComponent(() => import('./ProfilePanel.vue')),
  UserProfile: defineAsyncComponent(() => import('./UserProfilePanel.vue')),
  Settings: defineAsyncComponent(() => import('./SettingsPanel.vue')),
  EditProfile: defineAsyncComponent(() => import('./EditProfilePanel.vue')),
  PrivacySettings: defineAsyncComponent(() => import('./PrivacySettingsPanel.vue')),
  NotificationSettings: defineAsyncComponent(() => import('./NotificationSettingsPanel.vue')),
  GroupPermission: defineAsyncComponent(() => import('./GroupPermissionPanel.vue')),
  Sessions: defineAsyncComponent(() => import('./SessionsPanel.vue')),
}

const emit = defineEmits<{
  sendMessage: [userId: string]
  acceptRequest: [userId: string]
  rejectRequest: [userId: string]
  friendDeleted: [userId: string]
  refresh: []
}>()

const currentPanel = computed(() => panels.value[panels.value.length - 1])
const currentKey = computed(() => {
  const p = currentPanel.value
  return p ? `${p.type}-${panels.value.length - 1}` : ''
})

function getComponent(type: PanelType): Component {
  return componentMap[type]
}

function pushPanel(type: PanelType, props?: Record<string, unknown>) {
  const top = panels.value[panels.value.length - 1]
  if (top && top.type === type && JSON.stringify(top.props) === JSON.stringify(props)) {
    return
  }
  transitionName.value = 'panel-slide-forward'
  panels.value.push({ type, props })
}

function popPanel() {
  if (panels.value.length <= 1) {
    panels.value = []
    return
  }
  transitionName.value = 'panel-slide-back'
  panels.value.splice(panels.value.length - 1, 1)
}

function clearAll() {
  panels.value = []
}

defineExpose({ pushPanel, popPanel, clearAll, panels })
</script>

<style scoped>
.panel-stack {
  position: relative;
  flex-shrink: 0;
  width: var(--panel-width, 380px);
  cursor: default;
}

.panel-layer {
  width: var(--panel-width, 380px);
  height: 100%;
  overflow-y: auto;
  background: var(--panel-bg, var(--bg-primary, #fff));
  box-shadow: var(--panel-shadow, -2px 0 8px rgba(0, 0, 0, 0.08));
}

/* 前进动画：新面板从右侧滑入 */
.panel-slide-forward-enter-active {
  transition: transform 0.3s var(--ease-out-quart, cubic-bezier(0.165, 0.84, 0.44, 1)),
              opacity 0.25s ease-out;
}
.panel-slide-forward-leave-active {
  transition: transform 0.2s var(--ease-in-quart, cubic-bezier(0.895, 0.03, 0.685, 0.22)),
              opacity 0.15s ease-in;
}
.panel-slide-forward-enter-from {
  transform: translateX(30%);
  opacity: 0;
}
.panel-slide-forward-leave-to {
  transform: translateX(-30%);
  opacity: 0;
}

/* 后退动画：旧面板向右滑出 */
.panel-slide-back-enter-active {
  transition: transform 0.3s var(--ease-out-quart, cubic-bezier(0.165, 0.84, 0.44, 1)),
              opacity 0.25s ease-out;
}
.panel-slide-back-leave-active {
  transition: transform 0.2s var(--ease-in-quart, cubic-bezier(0.895, 0.03, 0.685, 0.22)),
              opacity 0.15s ease-in;
}
.panel-slide-back-enter-from {
  transform: translateX(-30%);
  opacity: 0;
}
.panel-slide-back-leave-to {
  transform: translateX(30%);
  opacity: 0;
}

/* 滚动条 */
.panel-layer::-webkit-scrollbar {
  width: 6px;
}
.panel-layer::-webkit-scrollbar-track {
  background: transparent;
}
.panel-layer::-webkit-scrollbar-thumb {
  background: var(--scrollbar-thumb, #c4c4c4);
  border-radius: 3px;
}
.panel-layer::-webkit-scrollbar-thumb:hover {
  background: var(--scrollbar-thumb-hover, #a0a0a0);
}
.panel-layer {
  scrollbar-width: thin;
  scrollbar-color: var(--scrollbar-thumb, #c4c4c4) transparent;
}
</style>
