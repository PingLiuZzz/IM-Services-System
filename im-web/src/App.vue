<template>
  <n-config-provider :theme="theme">
    <n-message-provider>
      <n-notification-provider>
        <n-dialog-provider>
          <router-view />
          <ConfirmDialog />
        </n-dialog-provider>
      </n-notification-provider>
    </n-message-provider>
  </n-config-provider>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { NConfigProvider, NMessageProvider, NNotificationProvider, NDialogProvider, darkTheme } from 'naive-ui'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import { useThemeStore } from '@/stores/useThemeStore'

const themeStore = useThemeStore()
const theme = computed(() => themeStore.isDark ? darkTheme : undefined)
</script>
