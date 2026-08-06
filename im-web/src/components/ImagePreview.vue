<template>
  <Teleport to="body">
    <div
      v-if="visible"
      class="image-preview-overlay"
      @click.self="close"
      @wheel.prevent="onWheel"
      @mousedown="onMouseDown"
      @mousemove="onMouseMove"
      @mouseup="onMouseUp"
      @mouseleave="onMouseUp"
    >
      <button class="preview-close" @click="close">
        <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>
      </button>
      <button class="preview-reset" @click="resetTransform" title="重置缩放">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="1 4 1 10 7 10"/><path d="M3.51 15a9 9 0 1 0 2.13-9.36L1 10"/></svg>
      </button>
      <img
        ref="imgRef"
        :src="src"
        class="preview-image"
        :style="transformStyle"
        @click.stop
        draggable="false"
      />
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'

const props = defineProps<{ visible: boolean; src: string }>()
const emit = defineEmits<{ close: [] }>()

const imgRef = ref<HTMLImageElement>()
const scale = ref(1)
const offsetX = ref(0)
const offsetY = ref(0)
const dragging = ref(false)
const dragStartX = ref(0)
const dragStartY = ref(0)
const dragOffsetStartX = ref(0)
const dragOffsetStartY = ref(0)

const MIN_SCALE = 0.3
const MAX_SCALE = 8
const ZOOM_STEP = 0.15

const transformStyle = computed(() => ({
  transform: `translate(${offsetX.value}px, ${offsetY.value}px) scale(${scale.value})`,
  cursor: dragging.value ? 'grabbing' : scale.value > 1 ? 'grab' : 'default',
  transition: dragging.value ? 'none' : 'transform 0.15s ease',
}))

/** 关闭时重置变换状态 */
watch(() => props.visible, (v) => {
  if (!v) resetTransform()
})

function resetTransform(): void {
  scale.value = 1
  offsetX.value = 0
  offsetY.value = 0
}

function close(): void {
  emit('close')
}

/** 鼠标滚轮缩放 */
function onWheel(e: WheelEvent): void {
  const delta = e.deltaY > 0 ? -ZOOM_STEP : ZOOM_STEP
  const newScale = Math.min(MAX_SCALE, Math.max(MIN_SCALE, scale.value + delta * scale.value))
  scale.value = newScale
}

/** 拖拽平移 */
function onMouseDown(e: MouseEvent): void {
  if (scale.value <= 1) return
  dragging.value = true
  dragStartX.value = e.clientX
  dragStartY.value = e.clientY
  dragOffsetStartX.value = offsetX.value
  dragOffsetStartY.value = offsetY.value
}

function onMouseMove(e: MouseEvent): void {
  if (!dragging.value) return
  offsetX.value = dragOffsetStartX.value + (e.clientX - dragStartX.value)
  offsetY.value = dragOffsetStartY.value + (e.clientY - dragStartY.value)
}

function onMouseUp(): void {
  dragging.value = false
}
</script>

<style scoped>
.image-preview-overlay {
  position: fixed; inset: 0; z-index: 9999;
  background: rgba(0, 0, 0, 0.92);
  display: flex; align-items: center; justify-content: center;
  user-select: none;
}
.preview-close {
  position: absolute; top: 14px; right: 18px;
  background: rgba(255,255,255,0.12); border: none; color: #fff;
  width: 40px; height: 40px; border-radius: 50%; cursor: pointer; z-index: 10;
  display: flex; align-items: center; justify-content: center;
  opacity: 0.85; transition: all 0.15s;
}
.preview-close:hover { opacity: 1; background: rgba(255,255,255,0.22); }
.preview-reset {
  position: absolute; top: 16px; right: 66px;
  background: rgba(255,255,255,0.12); border: none; color: #fff;
  width: 36px; height: 36px; border-radius: 50%; cursor: pointer; z-index: 10;
  display: flex; align-items: center; justify-content: center;
  opacity: 0.85; transition: all 0.15s;
}
.preview-reset:hover { opacity: 1; background: rgba(255,255,255,0.22); }
.preview-image {
  max-width: 90vw; max-height: 90vh;
  object-fit: contain; border-radius: 4px;
  transform-origin: center center;
}
</style>
