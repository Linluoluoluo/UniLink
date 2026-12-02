<template>
  <image class="anon-avatar" :src="uri" mode="aspectFill" :style="{ width: `${size}px`, height: `${size}px` }" aria-hidden="true" />
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { createAvatar } from '@dicebear/core'
import * as glass from '@dicebear/glass'

/**
 * 树洞匿名头像：用开源 DiceBear 的 glass 风格（CC0）按匿名昵称本地生成，
 * 同一昵称永远是同一个头像，不请求外部服务，安装包离线也能显示。
 */
const props = withDefaults(defineProps<{ seed: string; size?: number }>(), { size: 38 })
// 用 glass 自带的渐变配色：比浅色主题色更醒目，在白色卡片上也能一眼分清不同的人。
const uri = computed(() => createAvatar(glass, { seed: props.seed }).toDataUri())
</script>

<style scoped>
.anon-avatar { display: block; flex-shrink: 0; overflow: hidden; border-radius: 13px; }
</style>
