// 构建 UniLink 安卓壳 APK：把 H5 构建产物打进 assets/www，由 MainActivity 通过
// https://appassets.unilink.local 加载。只依赖 JDK 17+ 与 Android SDK（build-tools + platform）。
//
// 用法（在 app/ 目录）：
//   npm run build:apk -- [--www <H5 产物目录>] [--out <输出 APK 路径>]
// 签名：设置 UNILINK_KEYSTORE / UNILINK_KEYSTORE_PASS / UNILINK_KEY_ALIAS 使用已有密钥库；
// 未设置时自动在 android-shell/.signing/ 生成本地密钥库（不入库，务必备份，否则后续无法覆盖安装）。
import { execFileSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import {
  cpSync,
  existsSync,
  mkdirSync,
  readdirSync,
  readFileSync,
  rmSync,
  statSync,
  writeFileSync,
} from 'node:fs'
import { homedir } from 'node:os'
import { dirname, join, relative, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'

const shellDir = dirname(fileURLToPath(import.meta.url))
const appDir = resolve(shellDir, '..')
const isWindows = process.platform === 'win32'
const KEYSTORE_PASS_ENV = 'UNILINK_APK_KEYSTORE_PASS'
const LOCAL_KEY_ALIAS = 'unilink'
const LOCAL_KEY_DNAME = 'CN=UniLink, OU=Campus, O=UniLink, L=Haikou, ST=Hainan, C=CN'

function parseArgs(argv) {
  const options = {
    www: join(appDir, 'dist', 'build', 'h5'),
    out: join(appDir, 'dist', 'android', 'UniLink.apk'),
  }
  for (let i = 0; i < argv.length; i++) {
    const flag = argv[i]
    const value = argv[i + 1]
    if ((flag === '--www' || flag === '--out') && value) {
      options[flag.slice(2)] = resolve(value)
      i++
    } else {
      throw new Error(`无法识别的参数：${flag}（支持 --www <目录>、--out <文件>）`)
    }
  }
  return options
}

function run(command, args, options = {}) {
  execFileSync(command, args, { stdio: 'inherit', ...options })
}

function exe(name) {
  return isWindows ? `${name}.exe` : name
}

function byVersion(a, b) {
  return a.localeCompare(b, undefined, { numeric: true })
}

function findAndroidSdk() {
  const candidates = [
    process.env.ANDROID_HOME,
    process.env.ANDROID_SDK_ROOT,
    process.env.LOCALAPPDATA && join(process.env.LOCALAPPDATA, 'Android', 'Sdk'),
    join(homedir(), 'Library', 'Android', 'sdk'),
    join(homedir(), 'Android', 'Sdk'),
  ].filter(Boolean)
  const sdk = candidates.find((dir) => existsSync(join(dir, 'build-tools')))
  if (!sdk) {
    throw new Error('未找到 Android SDK，请设置 ANDROID_HOME 指向 SDK 目录')
  }
  return sdk
}

function latestChild(parent, accept) {
  const names = existsSync(parent) ? readdirSync(parent).filter(accept).sort(byVersion) : []
  if (names.length === 0) {
    throw new Error(`${parent} 下没有可用版本，请用 SDK Manager 安装`)
  }
  return join(parent, names[names.length - 1])
}

function javaTool(name) {
  const fromHome = process.env.JAVA_HOME && join(process.env.JAVA_HOME, 'bin', exe(name))
  return fromHome && existsSync(fromHome) ? fromHome : name
}

function listFiles(dir, suffix) {
  return readdirSync(dir, { recursive: true })
    .map((name) => join(dir, String(name)))
    .filter((file) => file.endsWith(suffix))
}

// API 基址未写成完整地址时，H5 会请求 https://appassets.unilink.local/api，在壳里必然 404。
function warnIfApiBaseIsRelative(wwwDir) {
  const bundles = listFiles(join(wwwDir, 'assets'), '.js')
  const hasAbsoluteApi = bundles.some((file) =>
    /https?:\/\/[^"'`\s]+\/api\b/.test(readFileSync(file, 'utf8')),
  )
  if (!hasAbsoluteApi) {
    console.warn(
      '\n[warn] H5 产物里没有找到完整的 API 地址，安装包内将无法访问后端。' +
        '\n       请用 VITE_API_BASE_URL=https://<域名>/api 重新执行 npm run build:h5。\n',
    )
  }
}

// 不用 aapt2 link -A：它在 Windows 上会把子目录写成反斜杠（assets/www\static\...），
// 导致 AssetManager 找不到文件。改用 aapt add 以正斜杠相对路径逐批加入。
// PMTiles 依赖 Range 请求（AssetManager#openFd），与已压缩的媒体文件一起不压缩存储。
const STORED_ASSET = /\.(pmtiles|pbf|png|jpe?g|webp|gif|woff2?|mp3|mp4|ogg)$/i
const ASSET_BATCH_CHARS = 6000

function addAssets(aapt, apk, workDir) {
  const assets = listFiles(join(workDir, 'assets'), '').filter((file) => statSync(file).isFile())
  const entries = assets.map((file) => relative(workDir, file).split(sep).join('/'))
  for (const stored of [false, true]) {
    const group = entries.filter((entry) => STORED_ASSET.test(entry) === stored)
    for (let start = 0; start < group.length; ) {
      const batch = []
      let chars = 0
      while (start < group.length && (batch.length === 0 || chars < ASSET_BATCH_CHARS)) {
        chars += group[start].length + 1
        batch.push(group[start++])
      }
      const compression = stored ? ['-0', ''] : []
      execFileSync(aapt, ['add', ...compression, apk, ...batch], { cwd: workDir, stdio: 'ignore' })
    }
  }
  console.log(`已加入 ${entries.length} 个 H5 资源文件`)
}

function resolveSigning(keytool) {
  if (process.env.UNILINK_KEYSTORE) {
    const password = process.env.UNILINK_KEYSTORE_PASS
    if (!password) {
      throw new Error('设置了 UNILINK_KEYSTORE 时必须同时设置 UNILINK_KEYSTORE_PASS')
    }
    return {
      keystore: resolve(process.env.UNILINK_KEYSTORE),
      alias: process.env.UNILINK_KEY_ALIAS || LOCAL_KEY_ALIAS,
      password,
    }
  }

  const signingDir = join(shellDir, '.signing')
  const keystore = join(signingDir, 'unilink-local.jks')
  const passwordFile = join(signingDir, 'keystore-password.txt')
  if (!existsSync(keystore)) {
    mkdirSync(signingDir, { recursive: true })
    const password = randomBytes(24).toString('base64url')
    run(
      keytool,
      [
        '-genkeypair',
        '-keystore',
        keystore,
        '-storetype',
        'PKCS12',
        '-storepass:env',
        KEYSTORE_PASS_ENV,
        '-alias',
        LOCAL_KEY_ALIAS,
        '-keyalg',
        'RSA',
        '-keysize',
        '2048',
        '-validity',
        '10000',
        '-dname',
        LOCAL_KEY_DNAME,
      ],
      { env: { ...process.env, [KEYSTORE_PASS_ENV]: password } },
    )
    writeFileSync(passwordFile, `${password}\n`)
    console.log(`\n已生成本地签名密钥库：${relative(appDir, keystore)}（请妥善备份）\n`)
  }
  return {
    keystore,
    alias: LOCAL_KEY_ALIAS,
    password: readFileSync(passwordFile, 'utf8').trim(),
  }
}

function main() {
  const options = parseArgs(process.argv.slice(2))
  if (!existsSync(join(options.www, 'index.html'))) {
    throw new Error(`${options.www} 下没有 index.html，请先执行 npm run build:h5`)
  }
  warnIfApiBaseIsRelative(options.www)

  const sdk = findAndroidSdk()
  const buildTools = latestChild(join(sdk, 'build-tools'), (name) => /^\d/.test(name))
  const platformDir = latestChild(
    join(sdk, 'platforms'),
    (name) => /^android-\d/.test(name) && existsSync(join(sdk, 'platforms', name, 'android.jar')),
  )
  const androidJar = join(platformDir, 'android.jar')
  const aapt2 = join(buildTools, exe('aapt2'))
  const aapt = join(buildTools, exe('aapt'))
  const zipalign = join(buildTools, exe('zipalign'))
  const d8Jar = join(buildTools, 'lib', 'd8.jar')
  const apksignerJar = join(buildTools, 'lib', 'apksigner.jar')
  const java = javaTool('java')
  console.log(`Android SDK: ${sdk}\nbuild-tools: ${buildTools}\nplatform: ${platformDir}`)

  const work = join(appDir, 'dist', 'android', 'build')
  const genDir = join(work, 'gen')
  const classesDir = join(work, 'classes')
  const dexDir = join(work, 'dex')
  const unsignedApk = join(work, 'unsigned.apk')
  const alignedApk = join(work, 'aligned.apk')
  rmSync(work, { recursive: true, force: true })
  for (const dir of [genDir, classesDir, dexDir]) {
    mkdirSync(dir, { recursive: true })
  }
  cpSync(options.www, join(work, 'assets', 'www'), { recursive: true })

  // 资源与清单
  run(aapt2, ['compile', '--dir', join(shellDir, 'res'), '-o', join(work, 'res.zip')])
  run(aapt2, [
    'link',
    '-I',
    androidJar,
    '--manifest',
    join(shellDir, 'AndroidManifest.xml'),
    '--java',
    genDir,
    '-o',
    unsignedApk,
    join(work, 'res.zip'),
  ])
  addAssets(aapt, unsignedApk, work)

  // Java → class → dex
  const sources = [...listFiles(join(shellDir, 'src'), '.java'), ...listFiles(genDir, '.java')]
  run(javaTool('javac'), [
    '--release',
    '11',
    '-encoding',
    'UTF-8',
    '-Xlint:all,-options,-deprecation',
    '-Werror',
    '-classpath',
    androidJar,
    '-d',
    classesDir,
    ...sources,
  ])
  run(java, [
    '-cp',
    d8Jar,
    'com.android.tools.r8.D8',
    '--release',
    '--min-api',
    '24',
    '--lib',
    androidJar,
    '--output',
    dexDir,
    ...listFiles(classesDir, '.class'),
  ])
  run(aapt, ['add', unsignedApk, 'classes.dex'], { cwd: dexDir })

  // 对齐并签名
  const signing = resolveSigning(javaTool('keytool'))
  mkdirSync(dirname(options.out), { recursive: true })
  run(zipalign, ['-f', '-p', '4', unsignedApk, alignedApk])
  run(
    java,
    [
      '-jar',
      apksignerJar,
      'sign',
      '--ks',
      signing.keystore,
      '--ks-key-alias',
      signing.alias,
      '--ks-pass',
      `env:${KEYSTORE_PASS_ENV}`,
      '--out',
      options.out,
      alignedApk,
    ],
    { env: { ...process.env, [KEYSTORE_PASS_ENV]: signing.password } },
  )
  run(java, ['-jar', apksignerJar, 'verify', options.out])
  console.log(`\nAPK 已生成：${options.out}`)
}

main()
