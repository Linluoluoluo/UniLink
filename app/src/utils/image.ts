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
