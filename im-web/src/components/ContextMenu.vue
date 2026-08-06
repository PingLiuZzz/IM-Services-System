<template>
  <Teleport to="body">
    <div v-if="visible" class="context-overlay" @click="emit('close')" @contextmenu.prevent="emit('close')"></div>
    <div v-if="visible" class="context-menu" :style="menuStyle">
      <slot />
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ visible: boolean; x: number; y: number }>()
const emit = defineEmits<{ close: [] }>()

/** 边界检测：确保菜单不超出视口 */
const menuStyle = computed(() => {
  const padding = 8
  const menuWidth = 160
  const menuMaxHeight = 300
  const vw = window.innerWidth
  const vh = window.innerHeight

  let left = props.x
  let top = props.y

  // 防止右侧溢出
  if (left + menuWidth > vw - padding) {
    left = vw - menuWidth - padding
  }
  // 防止底部溢出
  if (top + menuMaxHeight > vh - padding) {
    top = vh - menuMaxHeight - padding
  }
  // 确保不超出左侧和顶部
  left = Math.max(padding, left)
  top = Math.max(padding, top)

  return { left: `${left}px`, top: `${top}px` }
})
</script>

<style scoped>
.context-overlay { position: fixed; inset: 0; z-index: 9997; }
.context-menu {
  position: fixed; z-index: 9998;
  background: var(--bg-menu); border-radius: 8px;
  box-shadow: var(--shadow-lg);
  padding: 4px 0; min-width: 120px;
}
</style>
