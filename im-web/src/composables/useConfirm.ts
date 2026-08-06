/**
 * Telegram Desktop 风格确认对话框
 *
 * 使用方式：
 *   const { showConfirm } = useConfirm()
 *   const ok = await showConfirm({
 *     content: '删除好友「张三」？',
 *     description: '你们的聊天记录和会话将会保留。',
 *     confirmText: '删除',
 *     danger: true,
 *   })
 *   if (!ok) return
 *   await friendStore.removeFriend(...)
 */

import { ref, reactive } from 'vue'

export interface ConfirmOptions {
  content: string
  description?: string
  confirmText?: string
  cancelText?: string
  danger?: boolean
}

interface QueueItem {
  options: ConfirmOptions
  resolve: (value: boolean) => void
}

/* ===== 模块级单例状态 ===== */
const visible = ref(false)
const loading = ref(false)
const options = reactive<ConfirmOptions>({ content: '' })
const queue: QueueItem[] = []

function processQueue(): void {
  if (visible.value || queue.length === 0) return
  const item = queue.shift()!
  Object.assign(options, {
    content: '',
    description: undefined,
    confirmText: '确定',
    cancelText: '取消',
    danger: false,
    ...item.options,
  })
  loading.value = false
  visible.value = true
  ;(visible as any).__resolve = item.resolve
}

/** 显示确认弹窗，返回 Promise：true=确认，false=取消 */
export function showConfirm(opts: ConfirmOptions): Promise<boolean> {
  return new Promise((resolve) => {
    queue.push({ options: opts, resolve })
    processQueue()
  })
}

function _onConfirm(): void {
  loading.value = true
  const resolve = (visible as any).__resolve as ((v: boolean) => void) | undefined
  resolve?.(true)
  visible.value = false
}

function _onCancel(): void {
  if (loading.value) return
  const resolve = (visible as any).__resolve as ((v: boolean) => void) | undefined
  resolve?.(false)
  visible.value = false
  processQueue()
}

/** 由 ConfirmDialog 组件调用，暴露内部状态和方法 */
export function useConfirm() {
  return {
    showConfirm,
    _visible: visible,
    _loading: loading,
    _options: options,
    _onConfirm,
    _onCancel,
  }
}
