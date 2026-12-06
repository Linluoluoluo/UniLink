import Compressor from 'compressorjs'

export function chooseImageAsBase64(): Promise<string> {
  return new Promise((resolve, reject) => {
    uni.chooseImage({
      count: 1,
      sizeType: ['compressed'],
      sourceType: ['album', 'camera'],
      success: (res) => {
        const path = res.tempFilePaths[0]
        toBase64(path).then(resolve).catch(reject)
      },
      fail: reject,
    })
  })
}

export function chooseAvatarAsBase64(): Promise<string> {
  return new Promise((resolve, reject) => {
    uni.chooseImage({
      count: 1,
      sizeType: ['compressed'],
      sourceType: ['album', 'camera'],
      success: (res) => {
        const path = res.tempFilePaths[0]
        cropSquareAvatar(path).then(resolve).catch(reject)
      },
      fail: reject,
    })
  })
}

function cropSquareAvatar(path: string): Promise<string> {
  // #ifdef H5
  return new Promise((resolve, reject) => {
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.onload = () => {
      const size = 256
      const canvas = document.createElement('canvas')
      canvas.width = size
      canvas.height = size
      const ctx = canvas.getContext('2d')
      if (!ctx) {
        toBase64(path).then(resolve).catch(reject)
        return
      }
      const side = Math.min(img.width, img.height)
      const sx = Math.max(0, (img.width - side) / 2)
      const sy = Math.max(0, (img.height - side) / 2)
      ctx.drawImage(img, sx, sy, side, side, 0, 0, size, size)
      resolve(canvas.toDataURL('image/jpeg', 0.82))
    }
    img.onerror = () => {
      toBase64(path).then(resolve).catch(reject)
    }
    img.src = path
  })
  // #endif
  // #ifndef H5
  return toBase64(path)
  // #endif
}

function toBase64(path: string): Promise<string> {
  // #ifdef H5
  return new Promise((resolve, reject) => {
    fetch(path)
      .then((res) => res.blob())
      .then((blob) => {
        const reader = new FileReader()
        reader.onload = () => resolve(String(reader.result))
        reader.onerror = () => reject(new Error('read file failed'))
        reader.readAsDataURL(blob)
      })
      .catch(reject)
  })
  // #endif
  // #ifndef H5
  return new Promise((resolve, reject) => {
    const fsm = uni.getFileSystemManager()
    fsm.readFile({
      filePath: path,
      encoding: 'base64',
      success: (res) => resolve(`data:image/jpeg;base64,${res.data}`),
      fail: (err) => reject(new Error(err.errMsg)),
    })
  })
  // #endif
}

const CHAT_IMAGE_MAX_SIDE = 1280
const CHAT_IMAGE_QUALITY = 0.8

/**
 * 选一张私聊图片并返回可上传的本地路径。H5（含安卓壳）里用成熟的开源库 Compressor.js
 * 压到长边 1280px、JPEG 0.8；GIF 保持原样以保留动图。其他端交给 chooseImage 的 compressed。
 */
export function chooseChatImage(): Promise<string> {
  return new Promise((resolve, reject) => {
    uni.chooseImage({
      count: 1,
      sizeType: ['compressed'],
      sourceType: ['album', 'camera'],
      success: (res) => {
        const files: unknown = res.tempFiles
        const first = Array.isArray(files) ? files[0] : undefined
        if (typeof File !== 'undefined' && first instanceof File && first.type !== 'image/gif') {
          compressFile(first).then(resolve).catch(reject)
          return
        }
        const path = res.tempFilePaths[0]
        if (path) resolve(path)
        else reject(new Error('未选择图片'))
      },
      fail: reject,
    })
  })
}

/**
 * 一次选多张图片（树洞配图等），H5 同样用 Compressor.js 压缩并重新编码（顺带去掉 EXIF），GIF 保持原样。
 */
export function chooseCompressedImages(count: number): Promise<string[]> {
  return new Promise((resolve, reject) => {
    uni.chooseImage({
      count: Math.max(1, count),
      sizeType: ['compressed'],
      sourceType: ['album', 'camera'],
      success: (res) => {
        const files: unknown = res.tempFiles
        const list = Array.isArray(files) ? files : []
        const paths = Array.isArray(res.tempFilePaths) ? res.tempFilePaths : [res.tempFilePaths]
        const tasks = paths.slice(0, count).map((path: string, index: number) => {
          const file: unknown = list[index]
          if (typeof File !== 'undefined' && file instanceof File && file.type !== 'image/gif') {
            return compressFile(file)
          }
          return Promise.resolve(path)
        })
        Promise.all(tasks).then(resolve).catch(reject)
      },
      fail: reject,
    })
  })
}

function compressFile(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    new Compressor(file, {
      quality: CHAT_IMAGE_QUALITY,
      maxWidth: CHAT_IMAGE_MAX_SIDE,
      maxHeight: CHAT_IMAGE_MAX_SIDE,
      mimeType: 'image/jpeg',
      success: (result) => resolve(URL.createObjectURL(result)),
      error: reject,
    })
  })
}
