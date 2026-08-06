<template>
  <div v-if="visible && filteredMembers.length > 0" class="mention-list" :style="positionStyle">
    <div class="mention-header">群成员</div>
    <div
      v-for="(member, index) in filteredMembers"
      :key="member.userId"
      :class="['mention-item', { 'mention-item-selected': index === selectedIndex }]"
      @click="selectMember(member)"
    >
      <div class="mention-avatar" :style="{ background: getColor(member.userId) }">
        {{ member.nickname.charAt(0).toUpperCase() }}
      </div>
      <span class="mention-name">{{ member.nickname }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { GroupMember } from '@/types'

const AVATAR_COLORS = ['#E17076','#7BC862','#EE7E6D','#6EC9CB','#65AADD','#A695E7','#EE7EAE','#FAA774']
function getColor(id: string): string { return AVATAR_COLORS[Math.abs(Number(id)) % AVATAR_COLORS.length] }

const props = defineProps<{
  visible: boolean
  members: GroupMember[]
  query: string
  /** 键盘导航当前选中索引，-1 表示无选中 */
  selectedIndex: number
}>()

const emit = defineEmits<{ select: [member: GroupMember] }>()

const positionStyle = { position: 'absolute' as const, bottom: '100%', left: '60px', zIndex: 100 }

const filteredMembers = computed(() => {
  if (!props.query) return props.members.slice(0, 8)
  const q = props.query.toLowerCase()
  return props.members.filter(m => m.nickname.toLowerCase().includes(q)).slice(0, 8)
})

function selectMember(member: GroupMember) {
  emit('select', member)
}
</script>

<style scoped>
.mention-list {
  background: var(--bg-menu); border-radius: 10px;
  box-shadow: var(--shadow-lg);
  min-width: 200px; max-height: 240px; overflow-y: auto; margin-bottom: 4px;
}
.mention-header { padding: 6px 12px; font-size: 12px; color: var(--text-secondary); border-bottom: 1px solid var(--border-color); }
.mention-item {
  display: flex; align-items: center; gap: 10px;
  padding: 8px 12px; cursor: pointer;
}
.mention-item:hover { background: var(--bg-hover); }
.mention-item-selected { background: var(--bg-hover); }
.mention-avatar {
  width: 32px; height: 32px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 12px; font-weight: 600;
}
.mention-name { font-size: 14px; }
</style>
