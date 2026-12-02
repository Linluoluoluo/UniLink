/**
 * 主题颜色：跟随系统（默认）/ 浅色 / 深色。
 * 选择保存在本地；「跟随系统」时不设 data-theme，由 prefers-color-scheme 决定，见 styles/tdesign-dark.css。
 */
export type ThemeMode = 'system' | 'light' | 'dark'

const STORAGE_KEY = 'unilink_theme'
export const themeModes: ThemeMode[] = ['system', 'light', 'dark']
export const themeLabels: Record<ThemeMode, string> = { system: '跟随系统', light: '浅色', dark: '深色' }

export function getThemeMode(): ThemeMode {
  const saved = uni.getStorageSync(STORAGE_KEY)
  return saved === 'light' || saved === 'dark' ? saved : 'system'
}

export function applyTheme(mode: ThemeMode = getThemeMode()) {
  if (typeof document === 'undefined') return
  const root = document.documentElement
  if (mode === 'system') root.removeAttribute('data-theme')
  else root.setAttribute('data-theme', mode)
}

export function setThemeMode(mode: ThemeMode) {
  uni.setStorageSync(STORAGE_KEY, mode)
  applyTheme(mode)
}
