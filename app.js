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
    badge: '正在招募 · 剩 1 位',
    badgeClass: 'ok',
    time: '今日 19:30–21:30',
    place: '校北体育馆 4 号场',
    members: '3 / 4 人（发起人：林夏）',
    tags: ['娱乐双打', '新手友好', '自带球拍'],
    detailNote: '球场已预约，现场按水平自由组合双打，重在出汗放松。',
  },
  {
    id: 'b2',
    cat: '自习',
    title: '明早图书馆三楼安静自习打卡',
    badge: '正在招募 · 剩 2 位',
    badgeClass: 'ok',
    time: '明日 08:30–11:30',
    place: '图书馆三楼东侧自习区',
    members: '2 / 4 人（发起人：周宁）',
    tags: ['高数与线代', '静音专注', '上午场'],
    detailNote: '各自安静复习，休息时段可顺便交流近期课程疑难点。',
  },
  {
    id: 'b3',
    cat: '拼车',
    title: '周五下午拼车去美兰机场',
    badge: '已满员 4 / 4',
    badgeClass: 'muted',
    time: '周五 14:30–15:30',
    place: '南门公交站',
    members: '4 / 4 人（发起人：陈屿）',
    tags: ['人均约 20 元', '行李一件以内', '准时出发'],
    detailNote: '放假前统一从南门出发，打车费用平摊，同校同学结伴出行更放心。',
  },
];

const TEAM_ITEMS = [
  {
    id: 't1',
    cat: '科研',
    title: '近海水质多源传感器数据平台',
    badge: '科研课题 · 招募中',
    badgeClass: 'info',
    track: '实验室项目 · 截止 12/20',
    gaps: '后端开发（Spring Boot · 余 1 岗） / 数据分析（Python · 余 1 岗）',
    effort: '每周约 8 小时 · 持续 1 学期',
    tags: ['物联网数据', 'Spring Boot', 'Python'],
    detailNote: '依托学院海洋传感实验室课题，完成数据采集网关接口与可视化分析模块。',
  },
  {
    id: 't2',
    cat: '竞赛',
    title: '全国大学生数学建模国赛冲奖队',
    badge: '学科竞赛 · 招募中',
    badgeClass: 'ok',
    track: '数学建模 · 截止 12/15',
    gaps: '编程建模（Python / MATLAB · 余 1 岗） / 论文写作（LaTeX · 余 1 岗）',
    effort: '每周约 6 小时 · 寒假集训',
    tags: ['数学建模', 'LaTeX', '角色分工明确'],
    detailNote: '计划寒假完成三轮真题模拟演练，目标冲刺全国奖项。',
  },
  {
    id: 't3',
    cat: '科研',
    title: '多模态校园协同推荐算法实证研究',
    badge: '论文合作 · 招募中',
    badgeClass: 'purple',
    track: '学术论文合作 · 截止 12/28',
    gaps: '实验复现与评估（PyTorch · 余 1 岗）',
    effort: '每周约 10 小时 · 持续 4 个月',
    tags: ['深度学习', '图神经网络', '实验评估'],
    detailNote: '指导教师课题已立项，主要负责基线实验对比与评估指标整理。',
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
  const cats = ['全部', '运动', '自习', '拼车'];
  const list = state.buddyFilter === '全部'
    ? BUDDY_ITEMS
    : BUDDY_ITEMS.filter((item) => item.cat === state.buddyFilter);

  viewportEl.innerHTML = `
    <div class="blue-card">
      <div>
        <p class="blue-card-title">同校日常同伴邀约</p>
        <p class="blue-card-sub">运动锻炼、图书馆自习、食堂约饭与日常出行，随时发起或加入本校同学的活动计划</p>
      </div>
      <div class="blue-card-stat">
        <strong>12 场</strong>
        <span>正在招募</span>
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
      <span style="font-size:11.5px;color:#74859e;">点击卡片查看活动详情</span>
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
              <span>人数：${escapeHtml(item.members)}</span>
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
        <p class="blue-card-title">发布空闲意向 · 自动撮合成局</p>
        <p class="blue-card-sub">填写想参与的活动与空闲时间段，系统自动将时间重合、兴趣一致的同校同学推荐成组</p>
      </div>
      <div class="blue-card-stat">
        <strong>2 组</strong>
        <span>候选推荐</span>
      </div>
    </div>
    <div class="demo-list">
      <article class="demo-item-card is-static">
        <div class="item-top">
          <h4 class="item-title">我的意向 · 学习自习 / 期末复习</h4>
          <span class="status-badge info">匹配中</span>
        </div>
        <div class="item-meta">
          <span>期望时段：明日 19:00–22:00</span>
          <span>期望人数：2–4 人</span>
        </div>
        <div class="item-tags">
          <span class="mini-tag">安静复习</span>
          <span class="mini-tag">互相答疑</span>
        </div>
      </article>

      <article class="demo-item-card" data-match-group="g1" tabindex="0" role="button">
        <div class="item-top">
          <h4 class="item-title">候选小组 · 期末复习三人组（叶青、林夏、苏然）</h4>
          <span class="status-badge ok">时段高度重合</span>
        </div>
        <div class="item-meta">
          <span>建议时段：明日 19:15–21:45</span>
          <span>活动方向：学习自习 · 期末复习</span>
        </div>
        <div class="item-tags">
          <span class="mini-tag">安静复习</span>
          <span class="mini-tag">互相答疑</span>
        </div>
      </article>

      <article class="demo-item-card" data-match-group="g2" tabindex="0" role="button">
        <div class="item-top">
          <h4 class="item-title">候选小组 · 周四晚羽毛球运动组</h4>
          <span class="status-badge info">2 / 3 人已确认</span>
        </div>
        <div class="item-meta">
          <span>建议时段：周四 20:00–21:30</span>
          <span>活动方向：球类运动 · 羽毛球</span>
        </div>
        <div class="item-tags">
          <span class="mini-tag">晚间运动</span>
          <span class="mini-tag">新手友好</span>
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
        <p class="blue-card-title">学科竞赛与科研课题组队</p>
        <p class="blue-card-sub">围绕具体赛事与实验室研究方向发布岗位分工，高效招募技能互补的同校合作伙伴</p>
      </div>
      <div class="blue-card-stat">
        <strong>8 支</strong>
        <span>招募中队伍</span>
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
      <span style="font-size:11.5px;color:#74859e;">点击队伍查看招募详情</span>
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
            <div style="font-size:12.5px;color:#344660;margin-bottom:8px;">招募岗位：${escapeHtml(item.gaps)}</div>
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
        <p class="blue-card-title">待办事项与近期校园行程</p>
        <p class="blue-card-sub">集中查看待确认的活动通知、岗位邀请、即将开始的同伴邀约以及我参与的队伍</p>
      </div>
      <div class="blue-card-stat">
        <strong>3 项</strong>
        <span>近期安排</span>
      </div>
    </div>
    <div class="demo-list">
      <article class="demo-item-card is-static">
        <div class="item-top">
          <h4 class="item-title">「近海水质传感器数据平台」向你发出「后端开发」岗位邀请</h4>
          <span class="status-badge info">待处理</span>
        </div>
        <div class="item-meta">
          <span>分类：组队岗位邀请</span>
          <span>确认后正式加入该科研队伍</span>
        </div>
      </article>

      <article class="demo-item-card is-static">
        <div class="item-top">
          <h4 class="item-title">明早图书馆三楼安静自习打卡</h4>
          <span class="status-badge ok">明日 08:30</span>
        </div>
        <div class="item-meta">
          <span>分类：同伴邀约 · 我参加的</span>
          <span>地点：图书馆三楼东侧自习区</span>
        </div>
      </article>

      <article class="demo-item-card is-static">
        <div class="item-top">
          <h4 class="item-title">全国大学生数学建模国赛冲奖队</h4>
          <span class="status-badge purple">我的队伍</span>
        </div>
        <div class="item-meta">
          <span>角色：队员 · 编程建模</span>
          <span>状态：寒假集训筹备中</span>
        </div>
      </article>
    </div>
  `;
}

function renderChat() {
  viewportEl.innerHTML = `
    <div class="blue-card">
      <div>
        <p class="blue-card-title">一对一同校私聊与个人名片</p>
        <p class="blue-card-sub">查看同学的院系年级与技能方向，随时沟通活动集合安排与项目分工细节</p>
      </div>
      <div class="blue-card-stat">
        <strong>2 条</strong>
        <span>最近会话</span>
      </div>
    </div>
    <div class="demo-grid-two">
      <div class="demo-list">
        <div class="demo-item-card is-static">
          <div class="item-top">
            <h4 class="item-title">周宁 · 图书馆自习同伴</h4>
            <span class="status-badge info">新消息</span>
          </div>
          <div style="font-size:12.5px;color:#4a5c77;">「你好！看到你发的明早图书馆自习邀约，请问三楼东区插座够用吗？」</div>
        </div>

        <div class="demo-item-card is-static">
          <div class="item-top">
            <h4 class="item-title">叶青 · 数模竞赛队友</h4>
            <span class="status-badge ok">刚刚活跃</span>
          </div>
          <div style="font-size:12.5px;color:#4a5c77;">「[图片] 刚把第一问的数据清洗结果整理好发你啦，晚上一起对一下～」</div>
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
          每周可投入 8–10 小时，关注方向：实验室项目 / 数学建模。
        </div>
        <div class="item-tags">
          <span class="mini-tag">Python</span>
          <span class="mini-tag">Spring Boot</span>
          <span class="mini-tag">数据分析</span>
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
        <p class="blue-card-title">同校匿名心事树洞</p>
        <p class="blue-card-sub">使用随机匿名代号分享校园日常、学业压力、失物招领与生活求助，收获同校温暖回应</p>
      </div>
      <div class="blue-card-stat">
        <strong>6 类</strong>
        <span>精选话题</span>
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
      <span style="font-size:11.5px;color:#74859e;">支持按最新 / 热门浏览</span>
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
              <button type="button" class="hug-btn ${item.hugged ? 'is-hugged' : ''}" data-hug-id="${item.id}" style="margin-left:0;">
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
        ['参与人数', item.members],
        ['活动说明', item.detailNote],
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
        ['课题简介', item.detailNote],
      ]);
    }
    return;
  }

  const matchCard = target.closest('[data-match-group]');
  if (matchCard) {
    const gid = matchCard.getAttribute('data-match-group');
    if (gid === 'g1') {
      openDetailModal('候选小组 · 期末复习三人组', [
        ['匹配项目', '学习自习 · 期末复习'],
        ['建议时段', '明日 19:15–21:45'],
        ['同组成员', '叶青、林夏、苏然（本校在校生）'],
        ['共同标签', '安静复习、互相答疑'],
        ['成局方式', '成员确认接受后即可进入私聊沟通自习座位与安排'],
      ]);
    } else {
      openDetailModal('候选小组 · 周四晚羽毛球运动组', [
        ['匹配项目', '球类运动 · 羽毛球'],
        ['建议时段', '周四 20:00–21:30'],
        ['确认进度', '2 / 3 人已接受候选'],
        ['共同标签', '晚间运动、新手友好'],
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
