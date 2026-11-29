import { onUnmounted, ref, watch } from 'vue'

const STORAGE_KEY = 'unilink_code_cd_v1'

type CountdownMap = Record<string, number>

function readMap(): CountdownMap {
  try {
    const raw = uni.getStorageSync(STORAGE_KEY)
    if (!raw) return {}
    return typeof raw === 'string' ? (JSON.parse(raw) as CountdownMap) : (raw as CountdownMap)
  } catch {
    return {}
  }
}

function writeMap(next: CountdownMap) {
  try {
    const now = Date.now()
    const pruned: CountdownMap = {}
    for (const [key, until] of Object.entries(next)) {
      if (until > now) pruned[key] = until
    }
    uni.setStorageSync(STORAGE_KEY, JSON.stringify(pruned))
  } catch {
    // ignore storage quota errors
  }
}

export function useCodeCountdown(scene: string, getEmail: () => string) {
  const countdown = ref(0)
  let timer: ReturnType<typeof setInterval> | null = null

  function storageKeyFor(rawEmail: string): string {
    const normalized = rawEmail.trim().toLowerCase()
    return normalized ? `${scene}:${normalized}` : ''
  }

  function stopTimer() {
    if (timer) {
      clearInterval(timer)
      timer = null
    }
  }

  function refreshFromStorage() {
    const key = storageKeyFor(getEmail())
    if (!key) {
      countdown.value = 0
      stopTimer()
      return
    }
    const until = readMap()[key] ?? 0
    const remain = Math.max(0, Math.ceil((until - Date.now()) / 1000))
    countdown.value = remain
    if (remain > 0 && !timer) {
      timer = setInterval(() => {
        const currentKey = storageKeyFor(getEmail())
        const currentUntil = currentKey ? (readMap()[currentKey] ?? 0) : 0
        const nextRemain = Math.max(0, Math.ceil((currentUntil - Date.now()) / 1000))
        countdown.value = nextRemain
        if (nextRemain <= 0) stopTimer()
      }, 1000)
    } else if (remain <= 0) {
      stopTimer()
    }
  }

  function start(seconds = 60) {
    const key = storageKeyFor(getEmail())
    const bounded = Math.max(1, Math.min(300, Math.round(seconds)))
    if (key) {
      const map = readMap()
      map[key] = Date.now() + bounded * 1000
      writeMap(map)
    }
    countdown.value = bounded
    refreshFromStorage()
  }

  function syncFromError(err: unknown) {
    const msg = err instanceof Error ? err.message : String(err ?? '')
    const matched = msg.match(/(\d+)\s*秒/)
    if (matched && matched[1]) {
      start(Number(matched[1]))
      return
    }
    if (msg.includes('频繁')) {
      start(60)
    }
  }

  watch(
    getEmail,
    () => {
      refreshFromStorage()
    },
    { immediate: true },
  )

  onUnmounted(() => {
    stopTimer()
  })

  return { countdown, start, syncFromError, refreshFromStorage }
}
