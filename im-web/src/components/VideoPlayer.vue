<template>
  <Teleport to="body">
    <div v-if="visible" class="video-player-overlay" @click.self="close">
      <!-- 顶部关闭按钮 -->
      <button class="vp-close" @click="close">&times;</button>

      <!-- 视频容器 -->
      <div class="vp-container" @click.self="close">
        <video
          ref="videoEl"
          :src="src"
          class="vp-video"
          preload="metadata"
          playsinline
          @timeupdate="onTimeUpdate"
          @loadedmetadata="onLoaded"
          @play="playing = true"
          @pause="playing = false"
          @ended="onEnded"
          @click.stop="togglePlay"
        />

        <!-- 中央播放按钮（暂停时显示） -->
        <div v-if="!playing" class="vp-center-play" @click.stop="togglePlay">
          <svg width="48" height="48" viewBox="0 0 24 24" fill="white"><polygon points="6 3 20 12 6 21 6 3" /></svg>
        </div>
      </div>

      <!-- 底部控制栏 -->
      <div class="vp-controls">
        <button class="vp-btn" @click="togglePlay">
          <!-- 播放 -->
          <svg v-if="!playing" width="22" height="22" viewBox="0 0 24 24" fill="white"><polygon points="5 3 19 12 5 21 5 3" /></svg>
          <!-- 暂停 -->
          <svg v-else width="22" height="22" viewBox="0 0 24 24" fill="white"><rect x="6" y="4" width="4" height="16" /><rect x="14" y="4" width="4" height="16" /></svg>
        </button>

        <span class="vp-time">{{ formatTime(currentTime) }}</span>

        <input
          type="range"
          class="vp-progress"
          min="0"
          :max="duration || 0"
          :value="currentTime"
          step="0.1"
          @input="onSeek"
        />

        <span class="vp-time">{{ formatTime(duration) }}</span>

        <button class="vp-btn" @click="toggleMute">
          <!-- 音量开 -->
          <svg v-if="!muted" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="2"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5" /><path d="M19.07 4.93a10 10 0 0 1 0 14.14" /><path d="M15.54 8.46a5 5 0 0 1 0 7.07" /></svg>
          <!-- 静音 -->
          <svg v-else width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="2"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5" /><line x1="23" y1="9" x2="17" y2="15" /><line x1="17" y1="9" x2="23" y2="15" /></svg>
        </button>

        <button class="vp-btn" @click="toggleFullscreen">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <polyline points="15 3 21 3 21 9" /><polyline points="9 21 3 21 3 15" /><line x1="21" y1="3" x2="14" y2="10" /><line x1="3" y1="21" x2="10" y2="14" />
          </svg>
        </button>
      </div>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { ref, watch, onMounted, onUnmounted } from 'vue'

const props = defineProps<{ visible: boolean; src: string }>()
const emit = defineEmits<{ close: [] }>()

const videoEl = ref<HTMLVideoElement>()
const playing = ref(false)
const currentTime = ref(0)
const duration = ref(0)
const muted = ref(false)

watch(() => props.visible, (val) => {
  if (val) {
    playing.value = false
    currentTime.value = 0
    duration.value = 0
  } else {
    // 关闭时暂停并重置
    videoEl.value?.pause()
  }
})

function close() {
  videoEl.value?.pause()
  emit('close')
}

function togglePlay() {
  const el = videoEl.value
  if (!el) return
  if (el.paused) {
    el.play().catch(() => {})
  } else {
    el.pause()
  }
}

function onTimeUpdate() {
  const el = videoEl.value
  if (el) currentTime.value = el.currentTime
}

function onLoaded() {
  const el = videoEl.value
  if (el && isFinite(el.duration)) duration.value = el.duration
}

function onEnded() {
  playing.value = false
  currentTime.value = 0
}

function onSeek(e: Event) {
  const el = videoEl.value
  const val = Number((e.target as HTMLInputElement).value)
  if (el) el.currentTime = val
  currentTime.value = val
}

function toggleMute() {
  const el = videoEl.value
  if (!el) return
  muted.value = !muted.value
  el.muted = muted.value
}

function toggleFullscreen() {
  const el = videoEl.value
  if (!el) return
  if (document.fullscreenElement) {
    document.exitFullscreen()
  } else {
    el.requestFullscreen().catch(() => {})
  }
}

function formatTime(sec: number): string {
  if (!sec || !isFinite(sec)) return '0:00'
  const h = Math.floor(sec / 3600)
  const m = Math.floor((sec % 3600) / 60)
  const s = Math.floor(sec % 60)
  if (h > 0) return `${h}:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`
  return `${m}:${s.toString().padStart(2, '0')}`
}

function onKeydown(e: KeyboardEvent) {
  if (!props.visible) return
  if (e.key === 'Escape') { close(); e.preventDefault(); return }
  if (e.key === ' ') { togglePlay(); e.preventDefault() }
}

onMounted(() => document.addEventListener('keydown', onKeydown))
onUnmounted(() => document.removeEventListener('keydown', onKeydown))
</script>

<style scoped>
.video-player-overlay {
  position: fixed; inset: 0; z-index: 10000;
  background: rgba(0, 0, 0, 0.92);
  display: flex; flex-direction: column;
  align-items: center; justify-content: center;
}

.vp-close {
  position: absolute; top: 16px; right: 24px;
  background: none; border: none; color: #fff;
  font-size: 36px; cursor: pointer; z-index: 10;
  line-height: 1; opacity: 0.8; transition: opacity 0.15s;
}
.vp-close:hover { opacity: 1; }

.vp-container {
  position: relative; display: flex;
  align-items: center; justify-content: center;
  max-width: 90vw; max-height: calc(90vh - 80px);
}

.vp-video {
  max-width: 90vw; max-height: calc(90vh - 80px);
  object-fit: contain; border-radius: 4px; outline: none;
}

.vp-center-play {
  position: absolute; top: 50%; left: 50%;
  transform: translate(-50%, -50%);
  width: 68px; height: 68px; border-radius: 50%;
  background: rgba(0, 0, 0, 0.5);
  display: flex; align-items: center; justify-content: center;
  cursor: pointer; transition: transform 0.15s;
}
.vp-center-play:hover { transform: translate(-50%, -50%) scale(1.08); }
.vp-center-play svg { margin-left: 4px; }

.vp-controls {
  position: absolute; bottom: 24px; left: 50%;
  transform: translateX(-50%);
  display: flex; align-items: center; gap: 10px;
  background: rgba(0, 0, 0, 0.7); border-radius: 24px;
  padding: 8px 16px; min-width: 360px; max-width: 80vw;
}

.vp-btn {
  background: none; border: none; cursor: pointer;
  display: flex; align-items: center; justify-content: center;
  padding: 4px; border-radius: 50%; transition: background 0.15s;
  flex-shrink: 0;
}
.vp-btn:hover { background: rgba(255, 255, 255, 0.15); }

.vp-time {
  font-size: 13px; color: rgba(255, 255, 255, 0.9);
  white-space: nowrap; min-width: 36px; text-align: center;
  flex-shrink: 0; font-variant-numeric: tabular-nums;
}

/* 进度条 */
.vp-progress {
  flex: 1; height: 4px; -webkit-appearance: none; appearance: none;
  background: rgba(255, 255, 255, 0.3); border-radius: 2px;
  outline: none; cursor: pointer; min-width: 60px;
}
.vp-progress::-webkit-slider-thumb {
  -webkit-appearance: none; width: 14px; height: 14px;
  border-radius: 50%; background: #2AABEE; cursor: pointer;
  border: none; box-shadow: 0 0 4px rgba(0, 0, 0, 0.3);
}
.vp-progress::-moz-range-thumb {
  width: 14px; height: 14px; border-radius: 50%;
  background: #2AABEE; cursor: pointer; border: none;
}
</style>
