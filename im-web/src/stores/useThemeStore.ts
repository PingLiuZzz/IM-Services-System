import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

export const useThemeStore = defineStore('theme', () => {
  const isDark = ref<boolean>(localStorage.getItem('im_theme') === 'dark')

  function toggleTheme() {
    isDark.value = !isDark.value
    localStorage.setItem('im_theme', isDark.value ? 'dark' : 'light')
    applyThemeClass()
  }

  function applyThemeClass() {
    document.documentElement.classList.toggle('dark', isDark.value)
  }

  // 初始化时应用主题 class
  applyThemeClass()

  const themeClass = computed(() => isDark.value ? 'dark' : 'light')

  return { isDark, themeClass, toggleTheme, applyThemeClass }
})
