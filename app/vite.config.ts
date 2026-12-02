import { defineConfig, loadEnv, type Plugin } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'

/**
 * TDesign 图标组件的样式里写死了腾讯 CDN 上的图标字体地址。
 * 构建时把它改成项目内置的同一份字体（src/static/fonts），安装包离线或 CDN 不可用时图标照常显示。
 */
function localTdesignIconFont(): Plugin {
  const cdn = /https:\/\/tdesign\.gtimg\.com\/icon\/[\d.]+\/fonts\/t\.(eot|woff|ttf|svg)(\?#iefix)?/g
  return {
    name: 'unilink-local-tdesign-icon-font',
    enforce: 'pre',
    transform(code, id) {
      if (!id.includes('@tdesign') || !/icon[\\/]icon\.(css|less|vue)/.test(id) || !cdn.test(code)) return null
      cdn.lastIndex = 0
      return code.replace(cdn, (_match, ext: string) => {
        const local = ext === 'ttf' ? 'tdesign-icons.ttf' : 'tdesign-icons.woff'
        return `/static/fonts/${local}`
      })
    },
  }
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const apiProxyTarget = env.VITE_API_PROXY_TARGET || 'http://localhost:8080'

  return {
    plugins: [localTdesignIconFont(), uni()],
    server: {
      proxy: {
        '/api': {
          target: apiProxyTarget,
          changeOrigin: true,
          ws: true,
        },
      },
    },
  }
})
