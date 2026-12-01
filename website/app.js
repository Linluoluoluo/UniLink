const TAB_TITLES = {
  buddy: '找同伴',
  matching: '智能成局',
  team: '竞赛与科研组队',
  schedule: '我的安排',
  chat: '私聊与校园名片',
  treehole: '消息 · 匿名树洞',
};

const BUDDY_ITEMS = [
  {
    id: 'b1',
    cat: '运动',
    title: '今晚北馆羽毛球双打 3=1',
    badge: '距开场 90 分钟 · 保护生效',
    badgeClass: 'warn',
    time: '今日 19:30–21:30',
    place: '校北体育馆 4 号场',
    members: '3 / 4 人（发起人：林夏）',
    tags: ['两小时内退局需发起人同意', '娱乐局不压力', '自带球拍'],
    rule: '当前距开场不足 2 小时：若需退出须填写理由并自动私聊发起人，经同意后释放名额。',
  },
  {
    id: 'b2',
    cat: '自习',
    title: '明早图书馆三楼安静自习打卡',
    badge: '招募中 · 可自由退出',
    badgeClass: 'ok',
    time: '明日 08:30–11:30',
    place: '图书馆三楼东侧自习区',
    members: '2 / 4 人（发起人：周宁）',
    tags: ['开场前 >2h 无责秒退', '高数与线代', '静音专注'],
    rule: '当前距开场超过 2 小时：成员可随时一键自由无责退出，系统立即释放名额。',
  },
  {
    id: 'b3',
    cat: '约饭',
    title: '周五晚东门砂锅烤鱼拼桌',
    badge: '已满员 4 / 4',
    badgeClass: 'muted',
    time: '周五 18:15–19:45',
    place: '东门学生美食街',
    members: '4 / 4 人（发起人：陈屿）',
    tags: ['AA 制', '微辣友好', '同院认识新朋友'],
    rule: '人数已达上限；若开场前有人合规退出释放名额，同校同学可继续报名加入。',
  },
];

const TEAM_ITEMS = [
  {
    id: 't1',
    cat: '科研',
    title: '近海水质多源传感器数据平台',
    badge: '科研 · 匹配 2 岗',
    badgeClass: 'info',
    track: '实验室项目 · 截止 12/20',
    gaps: '后端开发（Spring Boot · 余 1 岗） / 数据分析（Python · 余 1 岗）',
    effort: '每周约 8 小时 · 持续 1 学期',
    tags: ['个人技能卡优先匹配', '限时岗位邀请预留名额', '可附 GitHub 作品链接'],
    flow: '申请指定岗位 → 队长审核通过后发出限时岗位邀请（锁定预留名额）→ 申请人确认接受后正式入队。',
  },
  {
    id: 't2',
    cat: '竞赛',
    title: '全国大学生数学建模国赛冲奖队',
    badge: '竞赛 · 招募中',
    badgeClass: 'ok',
    track: '数学建模 · 截止 12/15',
    gaps: '编程建模手（Python / MATLAB · 余 1 岗） / 论文排版（LaTeX · 余 1 岗）',
    effort: '每周约 6 小时 · 寒假集训',
    tags: ['往届省一队长带队', '角色分工明确', '防并发抢岗超额'],
    flow: '两人同时争抢最后一个名额时，数据库行锁确保仅产生一个有效预留，杜绝超额入队。',
  },
  {
    id: 't3',
    cat: '科研',
    title: '多模态校园协同推荐算法实证研究',
    badge: '科研 · 学术论文合作',
    badgeClass: 'purple',
    track: '学术论文合作 · 截止 12/28',
    gaps: '实验复现与评估（PyTorch · 余 1 岗）',
    effort: '每周约 10 小时 · 持续 4 个月',
    tags: ['图神经网络', '强化学习策略', '指导教师已立项'],
    flow: '支持按「全部 / 竞赛 / 科研」及细分方向筛选，目标方向与技能卡一致的队伍自动排在推荐首位。',
  },
];

const TREEHOLE_ITEMS = [
  {
    id: 'h1',
    topic: '#学业',
    codename: '池塘里的鲨鱼 #347',
    time: '12 分钟前',
    content: '期末周复习破防了，图书馆闭馆音乐响起的时候突然觉得好孤单，求一点同校同学的好运抱抱！',
    hugs: 28,
    hugged: false,
    replies: [
      { who: '同学A', text: '抱抱洞主！三楼靠窗那排每天都在一起熬，稳住一定能过！' },
      { who: '洞主', text: '谢谢同学A，看到这句瞬间暖到了，明天继续早起！' },
      { who: '同学B', text: '祝高数线代全都高分飘过，买杯热牛奶早点睡～' },
    ],
  },
  {
    id: 'h2',
    topic: '#求助',
    codename: '晚风里的橘猫 #118',
    time: '35 分钟前',
    content: '请问二教 B204 傍晚有人捡到一个深蓝色罗技鼠标吗？装在灰色绒布袋里，万分感谢！',
    hugs: 11,
    hugged: false,
    replies: [
      { who: '同学A', text: '刚刚下课看到讲台左边抽屉旁有一个灰袋子，帮你放到一楼值班室啦。' },
      { who: '洞主', text: '太感谢同学A了！！这就去拿！' },
    ],
  },
];

const state = {
  activeTab: 'buddy',
  buddyFilter: '全部',
  teamFilter: '全部',
  holeFilter: '全部',
};

const viewportEl = document.getElementById('demo-viewport');
const toolbarTitleEl = document.getElementById('demo-toolbar-title');
const downloadDialog = document.getElementById('download-dialog');
const detailDialog = document.getElementById('detail-dialog');
const detailTitleEl = document.getElementById('detail-dialog-title');
const detailBodyEl = document.getElementById('detail-dialog-body');
const headerEl = document.getElementById('site-header');

function escapeHtml(str) {
  return String(str)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

function openDetailModal(title, rows) {
  if (!detailDialog || !detailTitleEl || !detailBodyEl) return;
  detailTitleEl.textContent = title;
  detailBodyEl.innerHTML = rows
    .map(
      ([label, val]) => `
        <div class="detail-row">
          <dt>${escapeHtml(label)}</dt>
          <dd>${escapeHtml(val)}</dd>
        </div>`
    )
    .join('');
  detailDialog.showModal();
}

function renderBuddy() {
  const cats = ['全部', '运动', '自习', '约饭'];
  const list = state.buddyFilter === '全部'
    ? BUDDY_ITEMS
    : BUDDY_ITEMS.filter((item) => item.cat === state.buddyFilter);

  viewportEl.innerHTML = `
    <div class="blue-card">
      <div>
        <p class="blue-card-title">两小时退局保护机制</p>
        <p class="blue-card-sub">开场前 &gt; 2h 自由无责退出；≤ 2h 需填写理由自动私聊发起人并经同意后释放名额</p>
      </div>
      <div class="blue-card-stat">
        <strong>2h</strong>
        <span>防鸽保护窗</span>
      </div>
    </div>
    <div class="filter-bar">
      <div class="pill-tabs" role="group" aria-label="同伴邀约分类筛选">
        ${cats
          .map(
            (c) => `<button type="button" class="pill-tab ${state.buddyFilter === c ? 'is-active' : ''}" data-buddy-cat="${c}">${c}</button>`
          )
          .join('')}
      </div>
      <span style="font-size:11.5px;color:#74859e;">点击卡片查看退出规则详情</span>
    </div>
    <div class="demo-list">
      ${list
        .map(
          (item) => `
          <article class="demo-item-card" data-buddy-id="${item.id}" tabindex="0" role="button" aria-label="查看 ${escapeHtml(item.title)} 详情">
            <div class="item-top">
              <h4 class="item-title">${escapeHtml(item.title)}</h4>
              <span class="status-badge ${item.badgeClass}">${escapeHtml(item.badge)}</span>
            </div>
            <div class="item-meta">
              <span>时间：${escapeHtml(item.time)}</span>
              <span>地点：${escapeHtml(item.place)}</span>
              <span>名额：${escapeHtml(item.members)}</span>
            </div>
            <div class="item-tags">
              ${item.tags.map((t) => `<span class="mini-tag">${escapeHtml(t)}</span>`).join('')}
            </div>
          </article>`
        )
        .join('')}
    </div>
  `;
}

function renderMatching() {
  viewportEl.innerHTML = `
    <div class="blue-card">
      <div>
        <p class="blue-card-title">异构图神经网络 + 强化学习智能成局</p>
        <p class="blue-card-sub">发布空闲时间窗与活动意向，自动将时间重叠、兴趣相近的同校同学聚合成候选组</p>
      </div>
      <div class="blue-card-stat">
        <strong>94%</strong>
        <span>最高匹配度</span>
      </div>
    </div>
    <div class="demo-list">
      <article class="demo-item-card is-static">
        <div class="item-top">
          <h4 class="item-title">我的活跃意向 · 学习自习 / 期末复习</h4>
          <span class="status-badge info">智能寻伴中</span>
        </div>
        <div class="item-meta">
          <span>期望时段：明日 19:00–22:00</span>
          <span>期望人数：2–4 人</span>
        </div>
        <div class="item-tags">
          <span class="mini-tag">安静复习</span>
          <span class="mini-tag">互相答疑</span>
          <span class="mini-tag">同校去重防拉黑</span>
        </div>
      </article>

      <article class="demo-item-card" data-match-group="g1" tabindex="0" role="button">
        <div class="item-top">
          <h4 class="item-title">推荐候选组 #A1 · 期末复习四人组（叶青、林夏、苏然）</h4>
          <span class="status-badge ok">匹配约 94%</span>
        </div>
        <div class="item-meta">
          <span>公共重叠时段：明日 19:15–21:45</span>
          <span>策略引擎：ONNX 图模型在线推理</span>
        </div>
        <div class="item-tags">
          <span class="mini-tag">点头像可看校园名片</span>
          <span class="mini-tag">全员确认后锁定唯一席位</span>
        </div>
      </article>

      <article class="demo-item-card" data-match-group="g2" tabindex="0" role="button">
        <div class="item-top">
          <h4 class="item-title">推荐候选组 #B2 · 周四晚羽毛球运动组</h4>
          <span class="status-badge info">匹配约 89%</span>
        </div>
        <div class="item-meta">
          <span>公共重叠时段：周四 20:00–21:30</span>
          <span>当前进度：2 / 3 人已接受候选</span>
        </div>
        <div class="item-tags">
          <span class="mini-tag">智能招募帖联合撮合</span>
          <span class="mini-tag">冲突自动释放承诺</span>
        </div>
      </article>
    </div>
  `;
}

function renderTeam() {
  const cats = ['全部', '科研', '竞赛'];
  const list = state.teamFilter === '全部'
    ? TEAM_ITEMS
    : TEAM_ITEMS.filter((item) => item.cat === state.teamFilter);

  viewportEl.innerHTML = `
    <div class="blue-card">
      <div>
        <p class="blue-card-title">按技能缺口精准招募 · 竞赛与科研并重</p>
        <p class="blue-card-sub">填写个人技能卡，自动置顶目标赛事或科研方向一致且仍有空缺岗位的队伍</p>
      </div>
      <div class="blue-card-stat">
        <strong>2 类</strong>
        <span>竞赛 &amp; 科研</span>
      </div>
    </div>
    <div class="filter-bar">
      <div class="pill-tabs" role="group" aria-label="组队类型筛选">
        ${cats
          .map(
            (c) => `<button type="button" class="pill-tab ${state.teamFilter === c ? 'is-active' : ''}" data-team-cat="${c}">${c}</button>`
          )
          .join('')}
      </div>
      <span style="font-size:11.5px;color:#74859e;">点击队伍查看岗位邀请机制</span>
    </div>
    <div class="demo-list">
      ${list
        .map(
          (item) => `
          <article class="demo-item-card" data-team-id="${item.id}" tabindex="0" role="button">
            <div class="item-top">
              <h4 class="item-title">${escapeHtml(item.title)}</h4>
              <span class="status-badge ${item.badgeClass}">${escapeHtml(item.badge)}</span>
            </div>
            <div class="item-meta">
              <span>方向：${escapeHtml(item.track)}</span>
              <span>投入：${escapeHtml(item.effort)}</span>
            </div>
            <div style="font-size:12.5px;color:#344660;margin-bottom:8px;">空缺岗位：${escapeHtml(item.gaps)}</div>
            <div class="item-tags">
              ${item.tags.map((t) => `<span class="mini-tag">${escapeHtml(t)}</span>`).join('')}
            </div>
          </article>`
        )
        .join('')}
    </div>
  `;
}

function renderSchedule() {
  viewportEl.innerHTML = `
    <div class="blue-card">
      <div>
        <p class="blue-card-title">我的安排 · 待处理与行程集中闭环</p>
        <p class="blue-card-sub">集中收拢退局申请审批、活动变更确认、发起人转让、岗位申请与限时岗位邀请</p>
      </div>
      <div class="blue-card-stat">
        <strong>2 项</strong>
        <span>待你处理</span>
      </div>
    </div>
    <div class="demo-list">
      <article class="demo-item-card is-static">
        <div class="item-top">
          <h4 class="item-title">[退局审批] 陈屿 申请退出「今晚北馆羽毛球双打」</h4>
          <span class="status-badge warn">待发起人确认</span>
        </div>
        <div class="item-meta">
          <span>提交时间：距开场 88 分钟</span>
          <span>联动：退出说明已自动同步至私聊</span>
        </div>
        <div style="font-size:12.5px;color:#465873;">退局理由：「导师临时通知晚间组会汇报，实在抱歉，下次请大家喝水！」</div>
      </article>

      <article class="demo-item-card is-static">
        <div class="item-top">
          <h4 class="item-title">[岗位邀请] 「近海水质传感器数据平台」邀请你担任「后端开发」</h4>
          <span class="status-badge info">名额已预留 · 23h 后到期</span>
        </div>
        <div class="item-meta">
          <span>队长已通过你的岗位申请</span>
          <span>接受邀请后正式计入队伍成员</span>
        </div>
        <div class="item-tags">
          <span class="mini-tag">处理后待办自动关闭</span>
          <span class="mini-tag">拒绝或超时自动释放预留</span>
        </div>
      </article>

      <article class="demo-item-card is-static">
        <div class="item-top">
          <h4 class="item-title">[近期行程] 明早图书馆三楼安静自习打卡</h4>
          <span class="status-badge ok">已报名 · 明日 08:30</span>
        </div>
        <div class="item-meta">
          <span>地点：图书馆三楼东侧自习区</span>
          <span>全部申请审完后冗余提醒自动清零</span>
        </div>
      </article>
    </div>
  `;
}

function renderChat() {
  viewportEl.innerHTML = `
    <div class="blue-card">
      <div>
        <p class="blue-card-title">陌生人首条确认防骚扰 · 半实名校园名片</p>
        <p class="blue-card-sub">对方接受或回复前仅可发 1 条文字；确认后解锁互聊与压缩发图，跨页面顶部横幅实时提醒</p>
      </div>
      <div class="blue-card-stat">
        <strong>1 条</strong>
        <span>未确认前限流</span>
      </div>
    </div>
    <div class="demo-grid-two">
      <div class="demo-list">
        <div class="demo-item-card is-static">
          <div class="item-top">
            <h4 class="item-title">周宁 · 陌生人私信请求</h4>
            <span class="status-badge warn">待你确认</span>
          </div>
          <div style="font-size:12.5px;color:#4a5c77;margin-bottom:8px;">「你好！看到你发的明早图书馆自习局，请问可以带电脑敲代码吗？」</div>
          <div class="item-tags">
            <span class="mini-tag">确认前拦截第 2 条消息</span>
            <span class="mini-tag">确认前禁止发图</span>
          </div>
        </div>

        <div class="demo-item-card is-static">
          <div class="item-top">
            <h4 class="item-title">叶青 · 数模竞赛队友</h4>
            <span class="status-badge ok">已确认互聊 · 未读 1</span>
          </div>
          <div style="font-size:12.5px;color:#4a5c77;margin-bottom:8px;">「[图片] 刚把第一问的数据清洗结果截图发你啦，晚上讨论～」</div>
          <div class="item-tags">
            <span class="mini-tag">长边 1280px 自动压缩上传</span>
            <span class="mini-tag">WebSocket 实时送达</span>
          </div>
        </div>
      </div>

      <div class="profile-card-mock">
        <div style="display:flex;align-items:center;gap:11px;margin-bottom:12px;">
          <div class="avatar-circle">林</div>
          <div>
            <div style="font-size:14.5px;font-weight:700;color:#233047;">林夏</div>
            <div style="font-size:12px;color:#627087;">计算机学院 · 2024 级本科</div>
          </div>
        </div>
        <div style="font-size:12px;color:#52647f;margin-bottom:10px;line-height:1.6;">
          每周可投入 8–10 小时，目标方向：实验室项目 / 数学建模。
        </div>
        <div class="item-tags" style="margin-bottom:12px;">
          <span class="mini-tag">Python</span>
          <span class="mini-tag">Spring Boot</span>
          <span class="mini-tag">数据分析</span>
        </div>
        <div style="padding-top:10px;border-top:1px solid #e6edf7;font-size:11.5px;color:#74859e;">
          安全边界：名片绝不返回真实姓名、邮箱与证件照；可随时一键私聊或双向拉黑。
        </div>
      </div>
    </div>
  `;
}

function renderTreehole() {
  const topics = ['全部', '#学业', '#求助'];
  const list = state.holeFilter === '全部'
    ? TREEHOLE_ITEMS
    : TREEHOLE_ITEMS.filter((item) => item.topic === state.holeFilter);

  viewportEl.innerHTML = `
    <div class="blue-card">
      <div>
        <p class="blue-card-title">同校匿名树洞 · 「洞主 / 同学A」固定代号串</p>
        <p class="blue-card-sub">每帖自动生成随机代号，同一帖内回复者按序固定为同学A、同学B，前台接口零真实身份字段</p>
      </div>
      <div class="blue-card-stat">
        <strong>0 实名</strong>
        <span>前台数据包</span>
      </div>
    </div>
    <div class="filter-bar">
      <div class="pill-tabs" role="group" aria-label="树洞话题筛选">
        ${topics
          .map(
            (t) => `<button type="button" class="pill-tab ${state.holeFilter === t ? 'is-active' : ''}" data-hole-topic="${t}">${t}</button>`
          )
          .join('')}
      </div>
      <span style="font-size:11.5px;color:#74859e;">支持最新 / 热门 / 最新回复排序</span>
    </div>
    <div class="demo-list">
      ${list
        .map(
          (item) => `
          <article class="demo-item-card is-static">
            <div class="item-top">
              <div>
                <span style="font-size:13.5px;font-weight:650;color:#233047;">${escapeHtml(item.codename)}</span>
                <span style="font-size:11.5px;color:#7d8ea6;margin-left:8px;">${escapeHtml(item.time)}</span>
              </div>
              <span class="status-badge purple">${escapeHtml(item.topic)}</span>
            </div>
            <div style="font-size:13px;color:#2d3c54;line-height:1.68;margin-bottom:8px;">${escapeHtml(item.content)}</div>
            <div class="item-tags">
              <span class="mini-tag">匿名保护 · 点击头像不弹名片</span>
              <button type="button" class="hug-btn ${item.hugged ? 'is-hugged' : ''}" data-hug-id="${item.id}">
                <span>温暖抱抱</span>
                <span>${item.hugs}</span>
              </button>
            </div>
            <div class="thread-box">
              ${item.replies
                .map(
                  (r) => `<div><span class="thread-speaker">${escapeHtml(r.who)}：</span><span>${escapeHtml(r.text)}</span></div>`
                )
                .join('')}
            </div>
          </article>`
        )
        .join('')}
    </div>
  `;
}

function renderActiveTab() {
  if (!viewportEl || !toolbarTitleEl) return;
  toolbarTitleEl.textContent = TAB_TITLES[state.activeTab] || '找同伴';
  switch (state.activeTab) {
    case 'buddy':
      renderBuddy();
      break;
    case 'matching':
      renderMatching();
      break;
    case 'team':
      renderTeam();
      break;
    case 'schedule':
      renderSchedule();
      break;
    case 'chat':
      renderChat();
      break;
    case 'treehole':
      renderTreehole();
      break;
    default:
      renderBuddy();
  }
}

// Sidebar Tab Switching
for (const tabBtn of document.querySelectorAll('.demo-tab')) {
  tabBtn.addEventListener('click', () => {
    const tab = tabBtn.getAttribute('data-tab');
    if (!tab) return;
    state.activeTab = tab;
    for (const el of document.querySelectorAll('.demo-tab')) {
      const active = el === tabBtn;
      el.classList.toggle('is-active', active);
      el.setAttribute('aria-selected', String(active));
    }
    renderActiveTab();
  });
}

// Interactive Events inside Demo Viewport
viewportEl?.addEventListener('click', (event) => {
  const target = event.target instanceof Element ? event.target : null;
  if (!target) return;

  const buddyCatBtn = target.closest('[data-buddy-cat]');
  if (buddyCatBtn) {
    state.buddyFilter = buddyCatBtn.getAttribute('data-buddy-cat') || '全部';
    renderBuddy();
    return;
  }

  const teamCatBtn = target.closest('[data-team-cat]');
  if (teamCatBtn) {
    state.teamFilter = teamCatBtn.getAttribute('data-team-cat') || '全部';
    renderTeam();
    return;
  }

  const holeTopicBtn = target.closest('[data-hole-topic]');
  if (holeTopicBtn) {
    state.holeFilter = holeTopicBtn.getAttribute('data-hole-topic') || '全部';
    renderTreehole();
    return;
  }

  const hugBtn = target.closest('[data-hug-id]');
  if (hugBtn) {
    const id = hugBtn.getAttribute('data-hug-id');
    const post = TREEHOLE_ITEMS.find((h) => h.id === id);
    if (post) {
      post.hugged = !post.hugged;
      post.hugs += post.hugged ? 1 : -1;
      renderTreehole();
    }
    return;
  }

  const buddyCard = target.closest('[data-buddy-id]');
  if (buddyCard) {
    const id = buddyCard.getAttribute('data-buddy-id');
    const item = BUDDY_ITEMS.find((b) => b.id === id);
    if (item) {
      openDetailModal(item.title, [
        ['活动类型', item.cat],
        ['活动时间', item.time],
        ['集合地点', item.place],
        ['当前成员', item.members],
        ['退局规则', item.rule],
      ]);
    }
    return;
  }

  const teamCard = target.closest('[data-team-id]');
  if (teamCard) {
    const id = teamCard.getAttribute('data-team-id');
    const item = TEAM_ITEMS.find((t) => t.id === id);
    if (item) {
      openDetailModal(item.title, [
        ['队伍类别', item.cat],
        ['所属赛道', item.track],
        ['招募岗位', item.gaps],
        ['投入预期', item.effort],
        ['入队机制', item.flow],
      ]);
    }
    return;
  }

  const matchCard = target.closest('[data-match-group]');
  if (matchCard) {
    const gid = matchCard.getAttribute('data-match-group');
    if (gid === 'g1') {
      openDetailModal('推荐候选组 #A1 · 期末复习四人组', [
        ['匹配项目', '学习自习 · 期末复习'],
        ['公共时段', '明日 19:15–21:45（3 人时间窗重叠）'],
        ['候选成员', '叶青、林夏、苏然（均为本校已认证学生）'],
        ['匹配依据', '关键词「安静复习」「互相答疑」高度重合，无双向拉黑记录'],
        ['成局规则', '达到最少人数且当前候选成员均点击接受后正式锁定成局，成员可通过名片发起私聊'],
      ]);
    } else {
      openDetailModal('推荐候选组 #B2 · 周四晚羽毛球运动组', [
        ['匹配项目', '球类运动 · 羽毛球'],
        ['公共时段', '周四 20:00–21:30'],
        ['当前状态', '2 / 3 人已接受，等待最后 1 位同学确认'],
        ['安全兜底', '若候选组超时或有人拒绝，系统自动释放承诺并恢复原有效意向'],
      ]);
    }
  }
});

// Keyboard Enter/Space support for interactive preview cards
viewportEl?.addEventListener('keydown', (event) => {
  if (event.key !== 'Enter' && event.key !== ' ') return;
  const target = event.target instanceof HTMLElement ? event.target : null;
  if (target?.matches('[role="button"]')) {
    event.preventDefault();
    target.click();
  }
});

// Open Platform Download / Web Modal
for (const btn of document.querySelectorAll('[data-open-download]')) {
  btn.addEventListener('click', () => {
    downloadDialog?.showModal();
  });
}

// Header subtle border on scroll
window.addEventListener(
  'scroll',
  () => {
    headerEl?.classList.toggle('is-scrolled', window.scrollY > 8);
  },
  { passive: true }
);

// Fallback for <dialog closedby="any"> in browsers without native closedBy support (e.g. Safari)
if (typeof HTMLDialogElement !== 'undefined' && !('closedBy' in HTMLDialogElement.prototype)) {
  for (const dialog of document.querySelectorAll('dialog[closedby="any"]')) {
    dialog.addEventListener('click', (event) => {
      if (event.target !== dialog) return;
      const rect = dialog.getBoundingClientRect();
      const inside =
        rect.top <= event.clientY &&
        event.clientY <= rect.top + rect.height &&
        rect.left <= event.clientX &&
        event.clientX <= rect.left + rect.width;
      if (!inside) {
        dialog.close();
      }
    });
  }
}

// Fallback for mutually exclusive <details name="..."> in older browsers
if (typeof HTMLDetailsElement !== 'undefined' && !Object.hasOwn(HTMLDetailsElement.prototype, 'name')) {
  document.addEventListener(
    'toggle',
    (event) => {
      const details = event.target;
      if (!(details instanceof HTMLDetailsElement) || !details.open || !details.hasAttribute('name')) return;
      const groupName = CSS.escape(details.getAttribute('name') || '');
      for (const other of document.querySelectorAll(`details[name="${groupName}"]`)) {
        if (other !== details) other.open = false;
      }
    },
    { capture: true }
  );
}

renderActiveTab();
