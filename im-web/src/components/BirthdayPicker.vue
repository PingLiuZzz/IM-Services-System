<template>
  <div class="birthday-picker" ref="triggerRef">
    <div :class="['picker-field', { open: visible, placeholder: !modelValue }]" @click="toggle">
      <svg class="picker-field-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
        <rect x="3" y="4" width="18" height="18" rx="2"/><line x1="16" y1="2" x2="16" y2="6"/><line x1="8" y1="2" x2="8" y2="6"/><line x1="3" y1="10" x2="21" y2="10"/>
      </svg>
      <span class="picker-field-text">{{ displayText }}</span>
      <button v-if="modelValue" class="picker-clear" @click.stop="clearDate" title="清除">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
          <line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/>
        </svg>
      </button>
    </div>

    <!-- 弹出面板 -->
    <Teleport to="body">
      <transition name="picker-popup">
        <div v-if="visible" class="picker-overlay" @click="close">
          <div class="picker-popup" :style="popupStyle" @click.stop>
            <!-- 年月导航 -->
            <div class="picker-nav">
              <button class="nav-btn" @click="prevMonth">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round"><polyline points="15 18 9 12 15 6"/></svg>
              </button>
              <span class="nav-label">{{ year }}年{{ String(month + 1).padStart(2, '0') }}月</span>
              <button class="nav-btn" @click="nextMonth">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round"><polyline points="9 18 15 12 9 6"/></svg>
              </button>
            </div>

            <!-- 星期头 -->
            <div class="picker-weekdays">
              <span v-for="d in weekDays" :key="d" class="weekday">{{ d }}</span>
            </div>

            <!-- 日期网格 -->
            <div class="picker-grid">
              <button
                v-for="(day, idx) in calendarDays"
                :key="idx"
                :class="['day-cell', {
                  empty: !day,
                  today: day && isToday(day),
                  selected: day && isSelected(day),
                  muted: day && !isCurrentMonth(day),
                }]"
                :disabled="!day"
                @click="day && selectDay(day)"
              >
                {{ day ?? '' }}
              </button>
            </div>

            <!-- 快捷操作 -->
            <div class="picker-footer">
              <button class="footer-btn" @click="clearDate">清除</button>
              <button class="footer-btn primary" @click="confirmDate">确定</button>
            </div>
          </div>
        </div>
      </transition>
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, nextTick } from 'vue'

const props = defineProps<{ modelValue: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const weekDays = ['一', '二', '三', '四', '五', '六', '日']

const triggerRef = ref<HTMLElement>()
const visible = ref(false)

// 日历导航状态
const today = new Date()
const viewDate = ref(new Date(today.getFullYear(), today.getMonth(), 1))
const year = computed(() => viewDate.value.getFullYear())
const month = computed(() => viewDate.value.getMonth())

// 临时选中（确认后才提交）
const tempSelected = ref<Date | null>(null)

// 弹出位置
const popupStyle = ref<Record<string, string>>({})

const displayText = computed(() => {
  if (!props.modelValue) return '未设置'
  try {
    const d = new Date(props.modelValue)
    if (isNaN(d.getTime())) return '未设置'
    return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`
  } catch { return '未设置' }
})

/** 生成日历网格：42格（6行×7列） */
const calendarDays = computed(() => {
  const y = year.value
  const m = month.value
  const firstDay = new Date(y, m, 1)
  // 周一=0，周日=6
  let startDow = firstDay.getDay() - 1
  if (startDow < 0) startDow = 6

  const daysInMonth = new Date(y, m + 1, 0).getDate()
  const daysInPrev = new Date(y, m, 0).getDate()

  const cells: (number | null)[] = []
  // 上月尾部
  for (let i = startDow - 1; i >= 0; i--) {
    cells.push(daysInPrev - i)
  }
  // 当月
  for (let i = 1; i <= daysInMonth; i++) {
    cells.push(i)
  }
  // 下月首部
  const remaining = 42 - cells.length
  for (let i = 1; i <= remaining; i++) {
    cells.push(i)
  }
  return cells
})

function isCurrentMonth(day: number): boolean {
  const idx = calendarDays.value.indexOf(day)
  if (idx < startDowOfMonth()) return false
  const daysInMonth = new Date(year.value, month.value + 1, 0).getDate()
  return idx < startDowOfMonth() + daysInMonth
}

function startDowOfMonth(): number {
  const firstDay = new Date(year.value, month.value, 1)
  let sd = firstDay.getDay() - 1
  if (sd < 0) sd = 6
  return sd
}

function isToday(day: number): boolean {
  if (!isCurrentMonth(day)) return false
  return year.value === today.getFullYear()
    && month.value === today.getMonth()
    && day === today.getDate()
}

function isSelected(day: number): boolean {
  if (!tempSelected.value || !isCurrentMonth(day)) return false
  return year.value === tempSelected.value.getFullYear()
    && month.value === tempSelected.value.getMonth()
    && day === tempSelected.value.getDate()
}

function selectDay(day: number): void {
  tempSelected.value = new Date(year.value, month.value, day)
}

function clearDate(): void {
  tempSelected.value = null
  emit('update:modelValue', '')
  visible.value = false
}

function confirmDate(): void {
  if (tempSelected.value) {
    const y = tempSelected.value.getFullYear()
    const m = String(tempSelected.value.getMonth() + 1).padStart(2, '0')
    const d = String(tempSelected.value.getDate()).padStart(2, '0')
    emit('update:modelValue', `${y}-${m}-${d}`)
  }
  visible.value = false
}

function prevMonth(): void {
  viewDate.value = new Date(year.value, month.value - 1, 1)
}

function nextMonth(): void {
  viewDate.value = new Date(year.value, month.value + 1, 1)
}

function toggle(): void {
  if (visible.value) { visible.value = false; return }
  // 初始化临时选中和视图位置
  if (props.modelValue) {
    try {
      const d = new Date(props.modelValue)
      if (!isNaN(d.getTime())) {
        tempSelected.value = d
        viewDate.value = new Date(d.getFullYear(), d.getMonth(), 1)
      } else {
        tempSelected.value = null
      }
    } catch { tempSelected.value = null }
  } else {
    tempSelected.value = null
  }
  visible.value = true
  nextTick(() => { calcPosition() })
}

function close(): void {
  visible.value = false
}

/** 计算弹出位置：尽量在触发元素下方对齐 */
function calcPosition(): void {
  const el = triggerRef.value
  if (!el) { popupStyle.value = { top: '50%', left: '50%', transform: 'translate(-50%, -50%)' }; return }
  const rect = el.getBoundingClientRect()
  const popupW = 300
  const popupH = 380
  let left = rect.left
  let top = rect.bottom + 6
  if (left + popupW > window.innerWidth - 8) left = window.innerWidth - popupW - 8
  if (top + popupH > window.innerHeight - 8) top = rect.top - popupH - 6
  left = Math.max(8, left)
  top = Math.max(8, top)
  popupStyle.value = { left: `${left}px`, top: `${top}px` }
}

watch(visible, (v) => {
  if (v) {
    nextTick(() => { calcPosition() })
    document.addEventListener('keydown', onKeydown)
  } else {
    document.removeEventListener('keydown', onKeydown)
  }
})

function onKeydown(e: KeyboardEvent): void {
  if (e.key === 'Escape') { visible.value = false }
  if (e.key === 'ArrowLeft') { prevMonth(); e.preventDefault() }
  if (e.key === 'ArrowRight') { nextMonth(); e.preventDefault() }
}
</script>

<style scoped>
.birthday-picker { position: relative; }

/* 触发字段 — 与其他 form-input 统一风格 */
.picker-field {
  display: flex; align-items: center; gap: 10px;
  width: 100%; padding: 10px 12px;
  border: 1px solid var(--border-color);
  border-radius: 8px; font-size: 14px;
  color: var(--text-primary);
  background: var(--bg-primary);
  cursor: pointer; box-sizing: border-box;
  transition: border-color 0.15s;
  font-family: inherit; user-select: none;
}
.picker-field:hover { border-color: var(--accent); }
.picker-field.open { border-color: var(--accent); }
.picker-field.placeholder { color: var(--text-tertiary); }
.picker-field-icon { flex-shrink: 0; color: var(--text-secondary); }
.picker-field-text { flex: 1; }
.picker-clear {
  flex-shrink: 0; width: 24px; height: 24px;
  border: none; background: transparent; border-radius: 50%;
  color: var(--text-secondary); cursor: pointer;
  display: flex; align-items: center; justify-content: center;
  transition: all 0.12s;
}
.picker-clear:hover { background: var(--bg-hover); color: var(--text-primary); }

/* 弹出面板 */
.picker-overlay { position: fixed; inset: 0; z-index: 4500; }
.picker-popup {
  position: fixed; z-index: 4501;
  width: 300px; background: var(--bg-dialog);
  border-radius: 12px; box-shadow: 0 8px 32px rgba(0, 0, 0, 0.18);
  padding: 16px;
}

/* 导航栏 */
.picker-nav {
  display: flex; align-items: center; justify-content: space-between;
  margin-bottom: 12px;
}
.nav-btn {
  width: 32px; height: 32px; border: none; background: transparent;
  border-radius: 8px; color: var(--text-secondary); cursor: pointer;
  display: flex; align-items: center; justify-content: center;
  transition: all 0.12s;
}
.nav-btn:hover { background: var(--bg-hover); color: var(--text-primary); }
.nav-label {
  font-size: 14px; font-weight: 600; color: var(--text-primary);
  user-select: none;
}

/* 星期头 */
.picker-weekdays {
  display: grid; grid-template-columns: repeat(7, 1fr);
  margin-bottom: 4px;
}
.weekday {
  text-align: center; font-size: 11px; font-weight: 600;
  color: var(--text-tertiary); padding: 4px 0;
}

/* 日期网格 */
.picker-grid {
  display: grid; grid-template-columns: repeat(7, 1fr);
  gap: 2px;
}
.day-cell {
  aspect-ratio: 1; border: none; background: transparent;
  border-radius: 50%; font-size: 13px; font-family: inherit;
  color: var(--text-primary); cursor: pointer;
  transition: all 0.1s;
  display: flex; align-items: center; justify-content: center;
}
.day-cell:hover { background: var(--bg-hover); }
.day-cell.empty { cursor: default; }
.day-cell.muted { color: var(--text-tertiary); opacity: 0.4; }
.day-cell.today { font-weight: 700; color: var(--accent); }
.day-cell.selected { background: var(--accent); color: #fff; font-weight: 600; }
.day-cell.selected.today { background: var(--accent); color: #fff; }

/* 底部操作 */
.picker-footer {
  display: flex; justify-content: flex-end; gap: 10px;
  margin-top: 12px; padding-top: 12px;
  border-top: 1px solid var(--border-light);
}
.footer-btn {
  padding: 6px 20px; border: none; border-radius: 8px;
  font-size: 13px; font-weight: 500; cursor: pointer; font-family: inherit;
  background: transparent; color: var(--text-secondary);
  transition: all 0.12s;
}
.footer-btn:hover { background: var(--bg-hover); color: var(--text-primary); }
.footer-btn.primary {
  background: var(--accent); color: #fff;
}
.footer-btn.primary:hover { opacity: 0.9; }

/* 弹出动画 */
.picker-popup-enter-active { transition: all 0.2s ease-out; }
.picker-popup-leave-active { transition: all 0.15s ease-in; }
.picker-popup-enter-from { opacity: 0; transform: translateY(-6px); }
.picker-popup-leave-to { opacity: 0; transform: translateY(-4px); }
</style>
