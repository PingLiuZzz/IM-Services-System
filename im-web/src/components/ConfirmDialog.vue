<template>
  <Teleport to="body">
    <Transition name="tg-dialog">
      <div v-if="visible" class="tg-overlay" @click.self="onCancel">
        <div class="tg-dialog">
          <p class="tg-dialog-text">{{ options.content }}</p>
          <p v-if="options.description" class="tg-dialog-desc">{{ options.description }}</p>
          <div class="tg-dialog-actions">
            <button class="tg-btn tg-btn-cancel" @click="onCancel">
              {{ options.cancelText || '取消' }}
            </button>
            <button
              class="tg-btn"
              :class="options.danger ? 'tg-btn-danger' : 'tg-btn-confirm'"
              :disabled="loading"
              @click="onConfirm"
            >
              {{ loading ? '请稍候...' : (options.confirmText || '确定') }}
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<script setup lang="ts">
import { useConfirm } from '@/composables/useConfirm'

const { _visible: visible, _loading: loading, _options: options, _onConfirm: onConfirm, _onCancel: onCancel } = useConfirm()
</script>

<style scoped>
/* ===== 遮罩 ===== */
.tg-overlay {
  position: fixed;
  inset: 0;
  z-index: 10000;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.4);
}

/* ===== 弹窗卡片 ===== */
.tg-dialog {
  width: 360px;
  max-width: 90vw;
  background: var(--bg-dialog, #fff);
  border-radius: 14px;
  padding: 24px 28px 18px;
  box-shadow: var(--shadow-lg);
  border: 1px solid var(--border-color);
  text-align: center;
}

/* ===== 正文 ===== */
.tg-dialog-text {
  margin: 0;
  font-size: 15px;
  font-weight: 500;
  line-height: 1.5;
  color: var(--text-primary, #1a1a1a);
  word-break: break-word;
}

/* ===== 辅助说明 ===== */
.tg-dialog-desc {
  margin: 8px 0 0 0;
  font-size: 13px;
  line-height: 1.45;
  color: var(--text-tertiary, #999);
}

/* ===== 按钮区 ===== */
.tg-dialog-actions {
  display: flex;
  gap: 12px;
  margin-top: 20px;
}

.tg-btn {
  flex: 1;
  height: 42px;
  border: none;
  border-radius: 10px;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 0.15s, background 0.15s, transform 0.1s;
  font-family: inherit;
  letter-spacing: 0.02em;
}

.tg-btn:active:not(:disabled) {
  transform: scale(0.96);
}

.tg-btn-cancel {
  background: var(--bg-btn-secondary, #f0f0f0);
  color: var(--text-primary, #1a1a1a);
}
.tg-btn-cancel:hover {
  background: var(--bg-btn-secondary-hover, #e2e2e2);
}

.tg-btn-confirm {
  background: var(--accent, #4D94FF);
  color: #fff;
}
.tg-btn-confirm:hover {
  opacity: 0.9;
}

.tg-btn-danger {
  background: var(--text-danger);
  color: #fff;
}
.tg-btn-danger:hover {
  opacity: 0.88;
}

.tg-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

/* ===== 动画 ===== */
.tg-dialog-enter-active {
  transition: opacity 0.15s ease;
}
.tg-dialog-leave-active {
  transition: opacity 0.12s ease;
}
.tg-dialog-enter-from,
.tg-dialog-leave-to {
  opacity: 0;
}

.tg-dialog-enter-active .tg-dialog {
  animation: tg-pop-in 0.18s cubic-bezier(0.175, 0.885, 0.32, 1.275);
}
.tg-dialog-leave-active .tg-dialog {
  animation: tg-pop-out 0.1s ease;
}

@keyframes tg-pop-in {
  from {
    transform: scale(0.88);
    opacity: 0;
  }
  to {
    transform: scale(1);
    opacity: 1;
  }
}
@keyframes tg-pop-out {
  from {
    transform: scale(1);
    opacity: 1;
  }
  to {
    transform: scale(0.92);
    opacity: 0;
  }
}
</style>
