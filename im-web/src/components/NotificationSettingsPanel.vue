<template>
  <div class="notify-panel">
    <PanelHeader title="通知设置" :show-back="true" @close="emit('close')">
      <template #action>
        <button class="panel-header-btn" :disabled="saving" @click="handleSave">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
            <polyline points="20 6 9 17 4 12" />
          </svg>
        </button>
      </template>
    </PanelHeader>

    <div class="notify-content">
      <div class="toggle-item" @click="toggleNotify('notifySound')">
        <span class="toggle-label">提示音</span>
        <label class="toggle" @click.stop>
          <input type="checkbox" v-model="form.notifySound" :true-value="1" :false-value="0" />
          <span class="toggle-slider"></span>
        </label>
      </div>
      <div class="toggle-item" @click="toggleNotify('notifyPreview')">
        <span class="toggle-label">消息预览</span>
        <label class="toggle" @click.stop>
          <input type="checkbox" v-model="form.notifyPreview" :true-value="1" :false-value="0" />
          <span class="toggle-slider"></span>
        </label>
      </div>
      <div class="toggle-item" @click="toggleNotify('notifyDesktop')">
        <span class="toggle-label">桌面通知</span>
        <label class="toggle" @click.stop>
          <input type="checkbox" v-model="form.notifyDesktop" :true-value="1" :false-value="0" />
          <span class="toggle-slider"></span>
        </label>
      </div>
      <div class="toggle-item" @click="toggleNotify('notifyCall')">
        <span class="toggle-label">通话铃声</span>
        <label class="toggle" @click.stop>
          <input type="checkbox" v-model="form.notifyCall" :true-value="1" :false-value="0" />
          <span class="toggle-slider"></span>
        </label>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { updateNotifySetting, getNotifySettings } from '@/api/user'
import PanelHeader from './PanelHeader.vue'

defineProps<{ panelIndex?: number }>()

const emit = defineEmits<{
  close: []
  push: [type: string, props?: Record<string, unknown>]
}>()

const saving = ref(false)

interface NotifyForm {
  notifySound: number
  notifyPreview: number
  notifyDesktop: number
  notifyCall: number
}

const form = ref<NotifyForm>({
  notifySound: 1,
  notifyPreview: 1,
  notifyDesktop: 1,
  notifyCall: 1,
})

function toggleNotify(key: keyof NotifyForm): void {
  form.value[key] = form.value[key] === 1 ? 0 : 1
}

async function loadSettings(): Promise<void> {
  try {
    const res = await getNotifySettings()
    const settings = res.data.data
    form.value = {
      notifySound: settings.notifySound ?? 1,
      notifyPreview: settings.notifyPreview ?? 1,
      notifyDesktop: settings.notifyDesktop ?? 1,
      notifyCall: settings.notifyCall ?? 1,
    }
  } catch {
    // 加载失败时使用默认值
  }
}

async function handleSave(): Promise<void> {
  if (saving.value) return
  saving.value = true
  try {
    await updateNotifySetting(form.value)
  } catch (err) {
    console.error('保存失败:', err)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  loadSettings()
})
</script>

<style scoped>
.notify-panel {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.notify-content {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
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
  flex-shrink: 0;
  transition: background-color 0.15s ease;
}
.panel-header-btn:hover {
  background: var(--bg-hover, #f0f0f0);
  color: var(--text-primary, #222);
}
.panel-header-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.toggle-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 0;
  border-bottom: 1px solid var(--border-light, #f0f0f0);
  cursor: pointer;
  user-select: none;
}
.toggle-item:last-child {
  border-bottom: none;
}
.toggle-label {
  font-size: 14px;
  color: var(--text-primary, #1a1a1a);
}
.toggle {
  position: relative;
  display: inline-block;
  width: 44px;
  height: 24px;
}
.toggle input {
  opacity: 0;
  width: 0;
  height: 0;
}
.toggle-slider {
  position: absolute;
  cursor: pointer;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background-color: var(--text-tertiary);
  border-radius: 24px;
  transition: 0.3s;
}
.toggle-slider::before {
  position: absolute;
  content: '';
  height: 18px;
  width: 18px;
  left: 3px;
  bottom: 3px;
  background-color: white;
  border-radius: 50%;
  transition: 0.3s;
}
.toggle input:checked + .toggle-slider {
  background-color: var(--accent);
}
.toggle input:checked + .toggle-slider::before {
  transform: translateX(20px);
}
</style>
