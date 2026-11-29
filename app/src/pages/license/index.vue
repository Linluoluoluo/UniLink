<template>
  <view class="page ul-page license-page">
    <view class="ul-appbar">
      <view class="appbar-left">
        <button type="button" class="back-btn" aria-label="返回上一页" @click="goBack">‹</button>
        <text class="ul-appbar-title">公约与协议</text>
      </view>
      <text class="brand-tag">UniLink 规范</text>
    </view>

    <view class="ul-seg-tabs" role="tablist">
      <button
        v-for="doc in docs"
        :key="doc.key"
        type="button"
        :class="['ul-seg-tab', { 'is-active': activeTab === doc.key }]"
        @click="switchTab(doc.key)"
      >
        {{ doc.name }}
      </button>
    </view>

    <view class="ul-panel doc-paper">
      <template v-for="(block, idx) in blocks" :key="`${activeTab}-${idx}`">
        <text v-if="block.kind === 'h1'" class="md-h1">{{ block.text }}</text>
        <view v-else-if="block.kind === 'meta'" class="md-meta-row">
          <text class="md-meta-pill">{{ block.text }}</text>
        </view>
        <text v-else-if="block.kind === 'h2'" class="md-h2">{{ block.text }}</text>
        <text v-else-if="block.kind === 'h3'" class="md-h3">{{ block.text }}</text>
        <view v-else-if="block.kind === 'quote'" class="md-quote">
          <view v-for="(line, lineIdx) in block.lines" :key="lineIdx" class="md-quote-line">
            <template v-for="(span, spanIdx) in line" :key="spanIdx">
              <text v-if="span.bold" class="md-strong">{{ span.text }}</text>
              <text v-else-if="span.href" class="md-link" @click="copyLink(span.href)">{{ span.text }}</text>
              <text v-else>{{ span.text }}</text>
            </template>
          </view>
        </view>
        <view v-else-if="block.kind === 'paragraph'" class="md-p">
          <template v-for="(span, spanIdx) in block.spans" :key="spanIdx">
            <text v-if="span.bold" class="md-strong">{{ span.text }}</text>
            <text v-else-if="span.href" class="md-link" @click="copyLink(span.href)">{{ span.text }}</text>
            <text v-else>{{ span.text }}</text>
          </template>
        </view>
        <view v-else-if="block.kind === 'list'" class="md-list">
          <view
            v-for="(item, itemIdx) in block.items"
            :key="itemIdx"
            :class="['md-list-item', `level-${item.level}`]"
          >
            <text class="md-marker">{{ item.marker }}</text>
            <view class="md-item-body">
              <template v-for="(span, spanIdx) in item.spans" :key="spanIdx">
                <text v-if="span.bold" class="md-strong">{{ span.text }}</text>
                <text v-else-if="span.href" class="md-link" @click="copyLink(span.href)">{{ span.text }}</text>
                <text v-else>{{ span.text }}</text>
              </template>
            </view>
          </view>
        </view>
      </template>

      <view class="doc-footer">
        <text class="doc-footer-text">共建真实、温暖、守信的校园社区 · 联系邮箱 admin@unilink.edu.cn</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'

type DocTab = 'convention' | 'privacy' | 'agreement' | 'collab'

interface InlineSpan {
  text: string
  bold?: boolean
  href?: string
}

interface ListItem {
  marker: string
  level: number
  spans: InlineSpan[]
}

type DocBlock =
  | { kind: 'h1' | 'h2' | 'h3' | 'meta'; text: string }
  | { kind: 'quote'; lines: InlineSpan[][] }
  | { kind: 'paragraph'; spans: InlineSpan[] }
  | { kind: 'list'; items: ListItem[] }

interface DocEntry {
  key: DocTab
  name: string
  markdown: string
}

const docs: DocEntry[] = [
  {
    key: 'convention',
    name: '社区公约',
    markdown: `# UniLink 社区公约（第三版）
更新日期：2026 年 5 月 1 日
UniLink 树洞与校园广场是一个开放包容的高校交流社区，我们欢迎每一位同校伙伴来此愉快交流、倾诉心事、洞见自我。
良好的社区环境离不开每一位参与者的努力，因此，让我们花一点时间做一些共同遵守的约定。
> 注：
> 1. 本公约继承于《UniLink 社区服务使用协议》，如有冲突，相关定义与规定以《UniLink 社区服务使用协议》为准。
> 2. 本公约适用于 UniLink 树洞、地图足迹、时间胶囊及校内群聊等全部内容版块。
## 我们的约定
1. 首先，遵守法律和社会公德的约束。**社区的健康存续是「第一要务」，而后我们才能谈其他事**；
2. **友善地对待每一个人，即使他们和你意见相悖**。无论「有理」还是「没理」，污言秽语总是被抵制的；
3. **树洞与校园广场不是「调情」「约炮」「引战」平台，也不是商业广告平台**；
4. **就事论事、就人论人**。你来这里是为了交流想法或寻找同频伙伴，而非让人「破防」；
5. **保持理性**。有条理的阐释总是胜过只言片语的断言，有理有据的表达更容易赢得同校同学的尊重；
6. **可以发泄负面情绪，但请不要针对任何具体的人**。在树洞里投递心事，你会收到来自同校伙伴的「温暖抱抱」；
7. **隐私是每个人的权利**。匿名随机代号充分维护了你的隐私，因此也请同样保护他人的隐私权；
8. **请牢记：分区与标签很有用**。找搭子去「协作」、留记忆去「探索」、倾诉心事去「树洞」；
9. **你不必和任何人「赌气」**。如果你在浏览时感到不适，那就停下来休息一会儿，去校园里走走做点别的事；
10. **最后，《社区公约》是我们的准绳**。一切管理处置均以它为标准，任何申诉也都依据它来完成。
## 1、用户的权利与义务
1. 在符合国家法律法规及本社区公约的前提下，享有在本校社区内自由发布内容与参与互动的权利。
2. 对于社区中违反本公约的内容，用户有权通过帖子详情页的「举报」功能向管理团队反馈，并有权知悉处理进展。
3. 我们不鼓励用户将本校社区内的匿名树洞或同学协作信息随意搬运出校外，**严禁恶意截图外传引流**。
4. 用户在特定功能模块（如日常搭子、科研组队、校友回校局、时间胶囊）发布内容时，亦须遵守《搭子公约》及对应模块规则。
## 2、管理细则
1. 涉嫌违反国家法律法规的，限制发言 1～7 天；情节严重者永久封禁。
2. 不友善行为（诽谤、嘲讽、谩骂、歧视、威胁、恶意贴标签）将删帖下架并视情节限制发言 1～5 天。
3. 色情低俗、骚扰或不正当关系诱导内容，一经核实立即下架并从严处理。
4. 侵犯他人隐私（「开盒」「挂人」）、未经许可传播他人肖像或私聊截图的，限制发言直至永久封禁。
5. 滥用「先咨询」、好友申请、活动报名或刷屏发布重复内容干扰正常活动的，限制发言 1～3 天。`,
  },
  {
    key: 'privacy',
    name: '隐私政策',
    markdown: `# UniLink 社区服务隐私政策
更新日期：2026 年 5 月 1 日
UniLink 社区尊重并严格保护所有使用服务用户的个人隐私权。为了给您提供真实、安全、同校隔离的校园协作与交流服务，我们会按照本隐私政策收集、使用和保护您的个人信息。
## 1、收集与适用范围
1. 在您注册 UniLink 账户及完成高校身份核验时，您提供的**登录邮箱、社区昵称、用于后台核验备案的真实姓名、校园教育邮箱或上传的学生证/毕业证核验照片**；
2. 系统为实现前后台身份隔离与同校数据隔离所分配的用户唯一标识符（uid）与高校归属标识（schoolId）；
3. 您主动在校园地图足迹中选择的预设地点坐标或自定义位置描述（UniLink 不会在后台静默持续追踪您的实时地理位置）。
## 2、多租户隔离与安全保护
UniLink 收集的有关您的信息加密保存在受控服务器数据库中，并严格执行**高校多租户数据隔离（按 schoolId 隔离）**，不同高校之间的社区内容与用户检索互不可见。您的真实姓名与证件核验原图**仅用于高校身份准入审核与严重违规后台溯源**，前台任何页面与接口均绝不返回。
## 3、匿名树洞与半实名边界
1. **「UniLink 树洞」严格匿名**：每条树洞自动生成随机匿名代号，所有树洞列表与详情接口返回给客户端的数据包均不包含真实 uid、昵称或邮箱字段；
2. **「协作广场」「校园足迹」与「私聊群聊」为校内半实名模块**：前台仅展示您自主设置的「社区昵称」、头像、院系年级及在校生/校友身份标签，不展示真实姓名与证件照片。
## 4、本地凭证与账号安全
1. 登录鉴权凭证（Token）保存在您的设备本地存储中，您可随时通过「退出登录」清除本地凭证；
2. 请妥善保管注册邮箱、密码与一次性验证码，切勿转借校外人员使用。`,
  },
  {
    key: 'agreement',
    name: '用户协议',
    markdown: `# UniLink 社区服务使用协议
更新日期：2026 年 5 月 1 日
## 1、导言
《UniLink 社区服务使用协议》是您与 UniLink 团队之间关于使用 UniLink 校园社区服务的协议。我们面向通过高校身份认证的在校学生、教职工及毕业校友提供核心服务：
- **UniLink 搭子与协作广场**：包含日常找搭子（含智能意向匹配与开场前两小时退局保护）、科研与竞赛结构化组队、校友回校局；
- **UniLink 校园探索**：包含校园矢量地图足迹、校园快讯聚合与定时解锁的「时间胶囊」；
- **UniLink 匿名树洞**：本校隔离的匿名倾诉与「温暖抱抱」陪伴社区；
- **UniLink 同校通讯**：支持「先咨询后建联」防骚扰门禁的同校私聊与活动群聊。
## 2、账户认证与使用责任
1. 您应当提供真实有效的身份核验材料，严禁冒用他人教育邮箱或伪造证件；
2. **账户仅供本人使用，严禁出租、出借、转让或售卖高校认证账号**；在校生与校友享有差异化功能权限；
3. 用户对自己在社区发表的内容、线下邀约行为及沟通言论独立承担法律责任，参与线下搭子或回校聚会时请优先选择校内公共场所并注意安全。
## 3、清爽体验承诺
- 平台不植入商业开屏广告或信息流诱导广告；
- 群聊支持自主开启「静音普通群消息」，仅保留重要活动变更通知；
- 非好友私聊严格执行咨询确认机制，赋予被咨询方随时拒绝与拉黑的权利。`,
  },
  {
    key: 'collab',
    name: '搭子公约',
    markdown: `# UniLink 搭子与协作公约
更新日期：2026 年 5 月 1 日
欢迎来到 UniLink 搭子与协作广场！这里是面向同校师生的真实轻协作平台——你可以发起日常搭子局、通过智能匹配寻找同频伙伴、按技能缺口组建科研竞赛队伍，也可以参与校友回校局。
## 1、活动与组队招募规范
1. 请填写清晰的集合时间、地点与参与方式，不发布时间地点含糊的虚假局；
2. 严禁借搭子、组队或回校局名义实施骚扰、诱导校外消费或商业营销引流；
3. 在科研竞赛组队中请秉持学术诚信，如实填写个人技能卡与每周可投入时长。
## 2、两小时退局保护机制
为兼顾报名灵活性与同行伙伴的时间成本，UniLink 找搭子实行透明的**两小时退局保护**：
- **开场前 > 2 小时退出**：成员可直接在搭子详情页点击退出，自由无责即时释放名额；
- **开场前 ≤ 2 小时退出**：临近开场不再允许静默秒退，需填写临时退出原因——系统将自动向发起人发送私聊说明并生成退局审批待办，经发起人确认同意后方释放名额。
## 3、活动变更与群聊协作
1. 如遇天气或突发情况确需改期、更换地点、移交发起人或取消活动，发起人请提前通过详情页发起活动变更确认；
2. 建议成局后使用「一键建群」对齐集合细节，共同维护守时、友善、零心理负担的同校搭子氛围。`,
  },
]

function parseInline(raw: string): InlineSpan[] {
  const spans: InlineSpan[] = []
  const regex = /(\*\*([^*]+)\*\*|\[([^\]]+)\]\(([^)]+)\))/g
  let lastIndex = 0
  let match = regex.exec(raw)
  while (match !== null) {
    if (match.index > lastIndex) {
      spans.push({ text: raw.slice(lastIndex, match.index) })
    }
    if (match[2] !== undefined) {
      spans.push({ text: match[2], bold: true })
    } else if (match[3] !== undefined && match[4] !== undefined) {
      spans.push({ text: match[3], href: match[4] })
    }
    lastIndex = match.index + match[0].length
    match = regex.exec(raw)
  }
  if (lastIndex < raw.length) {
    spans.push({ text: raw.slice(lastIndex) })
  }
  return spans.length > 0 ? spans : [{ text: raw }]
}

function parseMarkdown(md: string): DocBlock[] {
  const lines = md.replace(/\r\n/g, '\n').split('\n')
  const blocks: DocBlock[] = []
  let i = 0
  while (i < lines.length) {
    const raw = lines[i] ?? ''
    const trimmed = raw.trim()
    if (!trimmed) {
      i += 1
      continue
    }
    if (trimmed.startsWith('# ')) {
      blocks.push({ kind: 'h1', text: trimmed.slice(2).trim() })
      i += 1
    } else if (trimmed.startsWith('### ')) {
      blocks.push({ kind: 'h3', text: trimmed.slice(4).trim() })
      i += 1
    } else if (trimmed.startsWith('## ')) {
      blocks.push({ kind: 'h2', text: trimmed.slice(3).trim() })
      i += 1
    } else if (trimmed.startsWith('更新日期：')) {
      blocks.push({ kind: 'meta', text: trimmed })
      i += 1
    } else if (trimmed.startsWith('>')) {
      const quoteLines: InlineSpan[][] = []
      while (i < lines.length) {
        const cur = (lines[i] ?? '').trim()
        if (!cur.startsWith('>')) break
        const body = cur.replace(/^>\s?/, '').trim()
        if (body) quoteLines.push(parseInline(body))
        i += 1
      }
      if (quoteLines.length > 0) {
        blocks.push({ kind: 'quote', lines: quoteLines })
      }
    } else if (/^(\s*)(?:(\d+)\.|(-))\s+(.*)$/.exec(raw)) {
      const items: ListItem[] = []
      while (i < lines.length) {
        const cur = lines[i] ?? ''
        const m = /^(\s*)(?:(\d+)\.|(-))\s+(.*)$/.exec(cur)
        if (!m) break
        const indent = (m[1] ?? '').length
        const level = indent >= 6 ? 2 : indent >= 2 ? 1 : 0
        const marker = m[2] ? `${m[2]}.` : '•'
        items.push({ marker, level, spans: parseInline((m[4] ?? '').trim()) })
        i += 1
      }
      blocks.push({ kind: 'list', items })
    } else {
      blocks.push({ kind: 'paragraph', spans: parseInline(trimmed) })
      i += 1
    }
  }
  return blocks
}

const activeTab = ref<DocTab>('convention')
const currentDoc = computed(() => docs.find((d) => d.key === activeTab.value) ?? docs[0])
const blocks = computed(() => parseMarkdown(currentDoc.value.markdown))

function switchTab(tab: DocTab) {
  activeTab.value = tab
  uni.pageScrollTo({ scrollTop: 0, duration: 150 })
}

function goBack() {
  if (getCurrentPages().length > 1) {
    uni.navigateBack()
  } else {
    uni.reLaunch({ url: '/pages/index/index' })
  }
}

function copyLink(href: string | undefined) {
  if (!href) return
  uni.setClipboardData({
    data: href,
    success: () => {
      uni.showToast({ title: '链接已复制', icon: 'none' })
    },
  })
}

onLoad((options) => {
  const tab = options?.tab
  if (tab === 'convention' || tab === 'privacy' || tab === 'agreement' || tab === 'collab') {
    activeTab.value = tab
  }
})
</script>

<style scoped>
@import '../buddy/buddy-ui.css';

.license-page {
  padding-bottom: 36px;
}

.ul-appbar {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: -14px -16px 2px;
  padding: calc(12px + env(safe-area-inset-top, 0px)) 16px 10px;
  background: rgba(244, 245, 243, 0.92);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid rgba(227, 231, 228, 0.8);
}

.ul-appbar-title {
  font-size: 18px;
  font-weight: 650;
  letter-spacing: -0.3px;
  color: var(--ul-text, #141c18);
}

.appbar-left {
  display: flex;
  align-items: center;
  gap: 6px;
}

.back-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  margin: 0 0 0 -6px;
  padding: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--ul-text, #141c18);
  font-size: 24px;
  font-weight: 500;
  line-height: 1;
}

.back-btn::after {
  border: none;
}

.brand-tag {
  padding: 3px 9px;
  border-radius: 999px;
  background: var(--ul-primary-soft, #e6f2ef);
  color: var(--ul-primary, #0f6b58);
  font-size: 11px;
  font-weight: 600;
}

.ul-seg-tabs {
  display: flex;
  align-items: center;
  gap: 18px;
  overflow-x: auto;
  border-bottom: 1px solid var(--ul-border, #e3e7e4);
  scrollbar-width: none;
}

.ul-seg-tabs::-webkit-scrollbar {
  display: none;
}

.ul-seg-tab {
  position: relative;
  flex-shrink: 0;
  min-height: 40px;
  padding: 8px 2px 10px;
  margin: 0;
  background: transparent;
  border: none;
  color: var(--ul-text-soft, #76827c);
  font-size: 14px;
  font-weight: 500;
  line-height: 1.4;
}

.ul-seg-tab::after {
  border: none;
}

.ul-seg-tab.is-active {
  color: var(--ul-text, #141c18);
  font-weight: 650;
}

.ul-seg-tab.is-active::before {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  border-bottom: 2.5px solid var(--ul-primary, #0f6b58);
  border-radius: 2px;
}

.doc-paper {
  display: flex;
  flex-direction: column;
  padding: 22px 18px 24px;
  background: #fff;
}

.md-h1 {
  display: block;
  font-size: 21px;
  font-weight: 800;
  line-height: 1.35;
  letter-spacing: -0.02em;
  color: var(--ul-text, #141c18);
}

.md-meta-row {
  display: flex;
  margin: 8px 0 14px;
  padding-bottom: 14px;
  border-bottom: 1px solid #eef1ef;
}

.md-meta-pill {
  display: inline-flex;
  align-items: center;
  padding: 3px 9px;
  border-radius: 6px;
  background: #f8f9f8;
  color: var(--ul-text-soft, #76827c);
  font-size: 11px;
}

.md-h2 {
  display: block;
  margin-top: 20px;
  margin-bottom: 8px;
  padding-left: 10px;
  border-left: 3px solid var(--ul-primary, #0f6b58);
  font-size: 16px;
  font-weight: 750;
  line-height: 1.4;
  color: var(--ul-text, #141c18);
}

.md-h3 {
  display: block;
  margin-top: 14px;
  margin-bottom: 6px;
  font-size: 14px;
  font-weight: 700;
  line-height: 1.45;
  color: #24302a;
}

.md-quote {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 12px 0;
  padding: 12px 14px;
  border-left: 3px solid var(--ul-primary, #0f6b58);
  border-radius: 0 10px 10px 0;
  background: #f5f9f7;
  color: #46524c;
  font-size: 12.5px;
  line-height: 1.7;
}

.md-quote-line {
  line-height: 1.7;
}

.md-p {
  margin: 6px 0;
  color: #2b3530;
  font-size: 13.5px;
  line-height: 1.8;
  overflow-wrap: break-word;
}

.md-list {
  display: flex;
  flex-direction: column;
  gap: 7px;
  margin: 6px 0 8px;
}

.md-list-item {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  color: #2b3530;
  font-size: 13.5px;
  line-height: 1.78;
}

.md-list-item.level-1 {
  padding-left: 16px;
  font-size: 13px;
  color: #46524c;
}

.md-list-item.level-2 {
  padding-left: 32px;
  font-size: 12.5px;
  color: #46524c;
}

.md-marker {
  flex-shrink: 0;
  min-width: 18px;
  font-weight: 650;
  color: var(--ul-primary, #0f6b58);
}

.md-list-item.level-1 .md-marker,
.md-list-item.level-2 .md-marker {
  color: var(--ul-text-soft, #76827c);
  font-weight: 600;
}

.md-item-body {
  flex: 1;
  min-width: 0;
  overflow-wrap: break-word;
}

.md-strong {
  font-weight: 700;
  color: var(--ul-text, #141c18);
}

.md-link {
  color: var(--ul-primary, #0f6b58);
  text-decoration: underline;
}

.doc-footer {
  margin-top: 22px;
  padding-top: 14px;
  border-top: 1px solid #eef1ef;
  text-align: center;
}

.doc-footer-text {
  font-size: 11px;
  color: #9aa59f;
}
</style>
