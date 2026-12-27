(function () {
  'use strict';

  const $ = (s) => document.querySelector(s);
  const state = {
    auth: sessionStorage.getItem('promo_sys_auth') || '',
    tab: 'board',
    campaigns: [],
    channels: [],
    editingCampaignId: null,
    distCampaignId: null,
    distResult: [],
  };

  function esc(v) {
    return String(v == null ? '' : v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  }
  function toast(msg, isErr) {
    const el = $('#toast');
    el.textContent = msg;
    el.className = 'toast' + (isErr ? ' error' : '');
    clearTimeout(toast.t);
    toast.t = setTimeout(() => el.classList.add('hidden'), 2400);
  }
  function showLogin() { $('#loginOverlay').classList.remove('hidden'); $('#loginError').textContent = ''; }

  async function api(path, opts) {
    opts = opts || {};
    const headers = Object.assign({ Authorization: 'Basic ' + state.auth }, opts.headers || {});
    if (opts.body && typeof opts.body !== 'string') {
      headers['Content-Type'] = 'application/json';
      opts.body = JSON.stringify(opts.body);
    }
    const res = await fetch(path, Object.assign({}, opts, { headers }));
    if (res.status === 401) { showLogin(); throw new Error('登录已失效'); }
    const data = await res.json().catch(() => ({}));
    if (!res.ok || data.code !== 0) throw new Error(data.message || ('请求失败 ' + res.status));
    return data.data;
  }
  function copyText(text) {
    const done = () => toast('已复制');
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(done, () => fallbackCopy(text, done));
    } else fallbackCopy(text, done);
  }
  function fallbackCopy(text, done) {
    const ta = document.createElement('textarea');
    ta.value = text; document.body.appendChild(ta); ta.select();
    try { document.execCommand('copy'); done(); } catch (e) { toast('复制失败，请手动选择', true); }
    document.body.removeChild(ta);
  }

  // ---------- 登录 ----------
  $('#loginForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const u = $('#loginUser').value.trim(), p = $('#loginPass').value;
    state.auth = btoa(unescape(encodeURIComponent(u + ':' + p)));
    api('/api/admin/promo/overview?days=30').then(() => {
      sessionStorage.setItem('promo_sys_auth', state.auth);
      $('#loginOverlay').classList.add('hidden');
      loadAll();
    }).catch((err) => {
      state.auth = '';
      $('#loginError').textContent = err.message || '登录失败';
    });
  });

  function loadAll() {
    loadBoard(); loadCampaigns(); loadChannels(); loadLeads();
  }

  // ---------- Tab ----------
  document.querySelectorAll('.tab').forEach((btn) => btn.addEventListener('click', () => {
    state.tab = btn.dataset.tab;
    document.querySelectorAll('.tab').forEach((b) => b.classList.toggle('active', b === btn));
    document.querySelectorAll('.panel').forEach((p) => p.classList.toggle('active', p.id === 'tab-' + state.tab));
    if (state.tab === 'board') loadBoard();
    if (state.tab === 'campaigns') loadCampaigns();
    if (state.tab === 'channels') loadChannels();
    if (state.tab === 'leads') loadLeads();
    if (state.tab === 'calendar') renderCalendar();
  }));

  // ---------- 数据看板 ----------
  function loadBoard() {
    const days = $('#rangeSel').value;
    api('/api/admin/promo/overview?days=' + days).then(renderBoard).catch((e) => toast(e.message, true));
  }
  function renderBoard(d) {
    const cards = [
      ['渠道访问', d.visit, '短链 / 落地页访问次数'],
      ['留资线索', d.lead, '访问后留资转化 ' + d.visitToLead + '%'],
      ['成交转化', d.convert, '留资后转化 ' + d.leadToConvert + '%'],
      ['投放花费', '¥' + d.totalSpend, '渠道数 ' + d.channels + ' · 计划数 ' + (d.campaigns || 0)],
      ['单个线索成本', d.costPerLead == null ? '—' : '¥' + d.costPerLead, '花费 / 线索数'],
    ];
    $('#statCards').innerHTML = cards.map((c) => (
      '<div class="card"><div class="k">' + esc(c[0]) + '</div><div class="v">' + esc(c[1]) + '</div><div class="s">' + esc(c[2]) + '</div></div>'
    )).join('');

    const max = Math.max(1, d.visit, d.lead, d.convert);
    const rows = [
      ['访问', d.visit, 'funnel-bar', d.visit],
      ['留资', d.lead, 'funnel-bar b2', d.lead],
      ['转化', d.convert, 'funnel-bar b3', d.convert],
    ];
    $('#funnel').innerHTML = rows.map((r) => (
      '<div class="funnel-row"><span class="funnel-label">' + r[0] + '</span>' +
      '<div class="' + r[2] + '" style="width:' + Math.max(2, Math.round(r[3] / max * 62)) + '%"></div>' +
      '<span class="funnel-num">' + r[1] + '</span></div>'
    )).join('');

    const daily = d.daily || [];
    const dmax = Math.max(1, ...daily.map((x) => x.visit + x.lead + x.convert));
    $('#trend').innerHTML = daily.map((x) => {
      const h = (n) => Math.round(n / dmax * 86);
      const segs = (x.visit ? '<div class="trend-seg open" style="height:' + h(x.visit) + 'px"></div>' : '') +
        (x.lead ? '<div class="trend-seg login" style="height:' + h(x.lead) + 'px"></div>' : '') +
        (x.convert ? '<div class="trend-seg post" style="height:' + h(x.convert) + 'px"></div>' : '');
      return '<div class="trend-col" title="' + esc(x.date) + ' 访问' + x.visit + ' 留资' + x.lead + ' 转化' + x.convert + '">' +
        '<div class="trend-stack">' + segs + '</div><span class="trend-day">' + esc(x.date) + '</span></div>';
    }).join('') + '<div class="legend"><span><i style="background:#fbd0c1"></i>访问</span><span><i style="background:#f79a7e"></i>留资</span><span><i style="background:#f26743"></i>转化</span></div>';

    $('#platformTable tbody').innerHTML = (d.platforms || []).map((p) => (
      '<tr><td>' + esc(p.platform) + '</td><td class="num">' + p.channels + '</td><td class="num">' + p.visit + '</td>' +
      '<td class="num">' + p.lead + '</td><td class="num">' + p.convert + '</td><td class="num">¥' + p.spend + '</td>' +
      '<td class="num">' + (p.costPerLead == null ? '—' : '¥' + p.costPerLead) + '</td><td class="num">' + p.visitToLead + '%</td></tr>'
    )).join('') || '<tr><td colspan="8" style="color:var(--muted)">还没有平台数据</td></tr>';

    $('#rankTable tbody').innerHTML = (d.rows || []).map((r) => (
      '<tr><td>' + esc(r.name) + '</td><td>' + esc(r.platform) + '</td>' +
      '<td class="num">' + r.visit + '</td><td class="num">' + r.lead + '</td><td class="num">' + r.convert + '</td>' +
      '<td class="num">¥' + r.spend + '</td><td class="num">' + (r.costPerLead == null ? '—' : '¥' + r.costPerLead) + '</td></tr>'
    )).join('') || '<tr><td colspan="7" style="color:var(--muted)">还没有渠道数据，去「推广计划」或「渠道管理」新建一个</td></tr>';
  }
  $('#rangeSel').addEventListener('change', loadBoard);

  // ---------- 推广计划 ----------
  const ALL_PLATFORMS = ['视频号', '抖音', '小红书', '朋友圈', '微信群', '公众号', '微博', '线下海报', '其他'];
  const DEFAULT_CHECKED = ['视频号', '抖音', '小红书', '朋友圈', '微信群'];

  function loadCampaigns() {
    api('/api/admin/promo/campaigns?days=30').then((list) => {
      state.campaigns = list;
      const tb = $('#campTable tbody');
      if (!list.length) { tb.innerHTML = '<tr><td colspan="8" style="color:var(--muted)">暂无推广计划，先在上方创建一个</td></tr>'; return; }
      tb.innerHTML = list.map((c) => (
        '<tr><td>' + esc(c.name) + '<div style="color:var(--muted);font-size:12px">' + (c.platforms || []).map(esc).join(' / ') + '</div></td>' +
        '<td style="white-space:normal;max-width:240px"><div>' + esc(c.title || '') + '</div><div style="color:var(--muted);font-size:12px">' + esc(c.subtitle || '') + '</div></td>' +
        '<td class="num">' + c.channelCount + '</td><td class="num">' + c.visit + '</td><td class="num">' + c.lead + '</td>' +
        '<td class="num">' + c.convert + '</td><td class="num">¥' + c.spend + '</td>' +
        '<td><button class="btn primary mini" data-dist="' + c.id + '">多渠道分发</button> ' +
        '<button class="btn mini" data-edit="' + c.id + '">编辑</button> ' +
        '<button class="btn mini danger" data-campdel="' + c.id + '">删除</button></td></tr>'
      )).join('');
    }).catch((e) => toast(e.message, true));
  }

  function resetCampaignForm() {
    state.editingCampaignId = null;
    $('#campName').value = ''; $('#campTitle').value = ''; $('#campSubtitle').value = '';
    $('#campDesc').value = ''; $('#campCta').value = ''; $('#campTarget').value = '';
    $('#campFormTitle').textContent = '新建推广计划';
    $('#campSubmitBtn').textContent = '创建计划';
    $('#campCancelEdit').classList.add('hidden');
  }

  $('#campForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const body = {
      name: $('#campName').value.trim(),
      title: $('#campTitle').value.trim(),
      subtitle: $('#campSubtitle').value.trim(),
      description: $('#campDesc').value.trim(),
      ctaText: $('#campCta').value.trim(),
      targetUrl: $('#campTarget').value.trim(),
    };
    const req = state.editingCampaignId
      ? api('/api/admin/promo/campaigns/' + state.editingCampaignId, { method: 'PUT', body })
      : api('/api/admin/promo/campaigns', { method: 'POST', body });
    req.then(() => {
      toast(state.editingCampaignId ? '计划已更新' : '计划已创建');
      resetCampaignForm(); loadCampaigns(); loadBoard();
    }).catch((err) => toast(err.message, true));
  });
  $('#campCancelEdit').addEventListener('click', resetCampaignForm);

  $('#campTable').addEventListener('click', (e) => {
    const t = e.target;
    if (t.dataset.dist) { openDistribute(Number(t.dataset.dist)); return; }
    if (t.dataset.edit) {
      const c = state.campaigns.find((x) => x.id === Number(t.dataset.edit));
      if (!c) return;
      state.editingCampaignId = c.id;
      $('#campName').value = c.name || ''; $('#campTitle').value = c.title || '';
      $('#campSubtitle').value = c.subtitle || ''; $('#campDesc').value = c.description || '';
      $('#campCta').value = c.ctaText || ''; $('#campTarget').value = c.targetUrl || '';
      $('#campFormTitle').textContent = '编辑推广计划';
      $('#campSubmitBtn').textContent = '保存修改';
      $('#campCancelEdit').classList.remove('hidden');
      window.scrollTo({ top: 0, behavior: 'smooth' });
      return;
    }
    if (t.dataset.campdel) {
      if (!confirm('确定删除该推广计划？已生成的渠道会保留但不再归属该计划。')) return;
      api('/api/admin/promo/campaigns/' + t.dataset.campdel, { method: 'DELETE' })
        .then(() => { toast('已删除'); loadCampaigns(); loadChannels(); loadBoard(); }).catch((err) => toast(err.message, true));
    }
  });

  function openDistribute(id) {
    const c = state.campaigns.find((x) => x.id === id);
    if (!c) return;
    state.distCampaignId = id;
    state.distResult = [];
    $('#distTitle').textContent = '多渠道分发 · ' + c.name;
    $('#distPlatforms').innerHTML = ALL_PLATFORMS.map((p) => (
      '<label><input type="checkbox" value="' + esc(p) + '"' + (DEFAULT_CHECKED.includes(p) ? ' checked' : '') + ' /> ' + esc(p) + '</label>'
    )).join('');
    $('#distSpend').value = '';
    $('#distResult').innerHTML = '';
    $('#distBox').classList.remove('hidden');
    $('#distBox').scrollIntoView({ behavior: 'smooth', block: 'start' });
  }
  $('#distClose').addEventListener('click', () => $('#distBox').classList.add('hidden'));
  $('#distSubmit').addEventListener('click', () => {
    if (!state.distCampaignId) return;
    const platforms = Array.from($('#distPlatforms').querySelectorAll('input:checked')).map((i) => i.value);
    if (!platforms.length) { toast('请至少选择一个平台', true); return; }
    api('/api/admin/promo/campaigns/' + state.distCampaignId + '/distribute', {
      method: 'POST',
      body: { platforms: platforms, spend: Number($('#distSpend').value || 0) },
    }).then((list) => {
      state.distResult = list;
      renderDistResult();
      toast('已生成 ' + list.length + ' 个渠道');
      loadCampaigns(); loadChannels(); loadBoard();
    }).catch((err) => toast(err.message, true));
  });

  function renderDistResult() {
    const list = state.distResult;
    if (!list.length) { $('#distResult').innerHTML = ''; return; }
    $('#distResult').innerHTML = list.map((c, idx) => (
      '<div class="dist-item">' +
      '<div class="script-head"><span class="script-title">' + esc(c.platform) + ' · ' + esc(c.name) + '</span>' +
      '<span class="tag">' + esc(c.shortUrl) + '</span></div>' +
      '<div class="copy-line"><div class="txt" style="white-space:pre-wrap">' + esc(c.copyText || '') + '</div>' +
      '<div class="dist-ops"><button class="btn mini" data-distcopy="' + idx + '">复制文案</button> ' +
      '<button class="btn mini" data-distlink="' + idx + '">复制短链</button> ' +
      '<a class="btn mini" href="' + esc(c.qrPath) + '" download="qr-' + esc(c.code) + '.png" target="_blank">下载二维码</a> ' +
      '<a class="btn mini" href="' + esc(c.landingPath) + '" target="_blank">落地页</a></div></div>' +
      '</div>'
    )).join('');
  }
  $('#distResult').addEventListener('click', (e) => {
    const t = e.target;
    if (t.dataset.distcopy != null) { const c = state.distResult[Number(t.dataset.distcopy)]; if (c) copyText(c.copyText || ''); }
    if (t.dataset.distlink != null) { const c = state.distResult[Number(t.dataset.distlink)]; if (c) copyText(c.shortUrl || ''); }
  });

  // ---------- 渠道管理 ----------
  function shortLink(c) { return c.shortUrl || (location.origin + c.shortPath); }

  function loadChannels() {
    api('/api/admin/promo/channels?days=30').then((list) => {
      state.channels = list;
      const tb = $('#chTable tbody');
      if (!list.length) { tb.innerHTML = '<tr><td colspan="8" style="color:var(--muted)">暂无渠道</td></tr>'; return; }
      tb.innerHTML = list.map((c) => (
        '<tr><td>' + esc(c.name) + (c.campaignName ? '<div style="color:var(--muted);font-size:12px">计划：' + esc(c.campaignName) + '</div>' : '') + '</td>' +
        '<td><code>' + esc(shortLink(c)) + '</code><div style="margin-top:4px">' +
          '<button class="btn mini" data-copy="' + esc(shortLink(c)) + '">复制短链</button> ' +
          '<a class="btn mini" href="' + esc(c.qrPath) + '" download="qr-' + esc(c.code) + '.png" target="_blank">下载二维码</a> ' +
          '<button class="btn mini" data-open="' + esc(c.landingPath) + '">落地页</button>' +
          (c.copyText ? ' <button class="btn mini" data-copytext="' + c.id + '">复制文案</button>' : '') +
        '</div></td>' +
        '<td>' + esc(c.platform) + '</td><td class="num">' + c.visit + '</td><td class="num">' + c.lead + '</td><td class="num">' + c.convert + '</td>' +
        '<td class="num">¥' + c.spend + '</td>' +
        '<td><button class="btn mini" data-spend="' + c.id + '" data-val="' + c.spend + '">改花费</button> ' +
        '<button class="btn mini danger" data-del="' + c.id + '">删除</button></td></tr>'
      )).join('');
    }).catch((e) => toast(e.message, true));
  }
  $('#chForm').addEventListener('submit', (e) => {
    e.preventDefault();
    api('/api/admin/promo/channels', {
      method: 'POST',
      body: {
        name: $('#chName').value.trim(), platform: $('#chPlatform').value,
        note: $('#chNote').value.trim(), spend: Number($('#chSpend').value || 0),
        targetUrl: $('#chTarget').value.trim(),
      },
    }).then(() => {
      $('#chName').value = ''; $('#chNote').value = ''; $('#chSpend').value = ''; $('#chTarget').value = '';
      toast('渠道已创建'); loadChannels(); loadBoard();
    }).catch((err) => toast(err.message, true));
  });
  $('#chTable').addEventListener('click', (e) => {
    const t = e.target;
    if (t.dataset.copy) return copyText(t.dataset.copy);
    if (t.dataset.copytext) {
      const c = state.channels.find((x) => String(x.id) === t.dataset.copytext);
      if (c) copyText(c.copyText || '');
      return;
    }
    if (t.dataset.open) { window.open(t.dataset.open, '_blank'); return; }
    if (t.dataset.del) {
      if (!confirm('确定删除该渠道？已产生的统计数据不会删除。')) return;
      return api('/api/admin/promo/channels/' + t.dataset.del, { method: 'DELETE' }).then(() => { toast('已删除'); loadChannels(); loadBoard(); }).catch((err) => toast(err.message, true));
    }
    if (t.dataset.spend) {
      const v = prompt('输入该渠道累计花费（元）', t.dataset.val);
      if (v == null) return;
      return api('/api/admin/promo/channels/' + t.dataset.spend, { method: 'PUT', body: { spend: Number(v) } })
        .then(() => { toast('已更新'); loadChannels(); loadBoard(); }).catch((err) => toast(err.message, true));
    }
  });

  // ---------- 线索管理 ----------
  const STATUS_LABEL = { NEW: '新线索', FOLLOWING: '跟进中', CONVERTED: '已转化' };
  function loadLeads() {
    const st = $('#leadStatusSel').value;
    api('/api/admin/promo/leads?status=' + encodeURIComponent(st) + '&days=90').then((list) => {
      const tb = $('#leadTable tbody');
      if (!list.length) { tb.innerHTML = '<tr><td colspan="7" style="color:var(--muted)">暂无线索</td></tr>'; return; }
      tb.innerHTML = list.map((l) => (
        '<tr><td>' + esc(l.createdAt) + '</td><td>' + esc(l.channelName) + '</td>' +
        '<td>' + esc(l.name) + '</td><td>' + esc(l.contact) + '</td><td style="white-space:normal;max-width:220px">' + esc(l.note || '') + '</td>' +
        '<td><span class="lead-st ' + esc(l.status) + '">' + esc(STATUS_LABEL[l.status] || l.status) + '</span></td>' +
        '<td>' + (l.status !== 'CONVERTED'
          ? '<button class="btn mini" data-lead="' + l.id + '" data-status="CONVERTED">标记已转化</button> '
          : '') +
        (l.status === 'NEW'
          ? '<button class="btn mini" data-lead="' + l.id + '" data-status="FOLLOWING">标记跟进</button> '
          : '') +
        '<button class="btn mini danger" data-leaddel="' + l.id + '">删除</button></td></tr>'
      )).join('');
    }).catch((e) => toast(e.message, true));
  }
  $('#leadStatusSel').addEventListener('change', loadLeads);
  $('#leadTable').addEventListener('click', (e) => {
    const t = e.target;
    if (t.dataset.lead) {
      return api('/api/admin/promo/leads/' + t.dataset.lead, { method: 'PUT', body: { status: t.dataset.status } })
        .then(() => { toast('已更新'); loadLeads(); loadBoard(); }).catch((err) => toast(err.message, true));
    }
    if (t.dataset.leaddel) {
      if (!confirm('确定删除该线索？')) return;
      return api('/api/admin/promo/leads/' + t.dataset.leaddel, { method: 'DELETE' })
        .then(() => { toast('已删除'); loadLeads(); }).catch((err) => toast(err.message, true));
    }
  });

  // ---------- 内容工坊 ----------
  function genScripts(city, act, spot) {
    const place = spot ? city + '·' + spot : city;
    const scripts = [];

    scripts.push({
      tag: '模板 A · 痛点反转',
      title: '《一个人在' + city + act + '，我差点放弃》',
      dur: '12-15s',
      shots: [
        ['0-3s', '自拍或空镜：一个人坐在' + (spot || act + '店') + '里', '一个人' + act + '，真的有点尴尬', '一个人在' + place + '…'],
        ['3-8s', '手机屏幕：翻看评论区 / 私信', '后来我发了个视频说缺 1 个人，结果好多人来问', '发个视频，缺 1 人'],
        ['8-12s', '几个人碰面/合影/上菜画面', '结果来了两个同城的人，聊得比我还嗨', '来了 2 个同城的人'],
        ['12-15s', '结尾定格：引导手势 + 字幕', '评论区留「城市+' + act + '」，我拉你进群', '评论区留城市+活动'],
      ],
      covers: ['一个人' + act + '有多尴尬', place + '缺个搭子'],
      hashtags: ['#' + city + '同城', '#' + city + act, '#周末去哪儿', '#同城活动'],
    });

    scripts.push({
      tag: '模板 B · 同城清单',
      title: '《' + city + '周末' + act + '好去处，5 个地方不踩雷》',
      dur: '15-25s',
      shots: [
        ['0-3s', '口播 + 大字标题', city + '周末不知道去哪' + act + '？这 5 个地方亲测不踩雷', city + '周末' + act + '清单'],
        ['3-15s', '地点实景快切（每处 2 秒，带地名贴纸）', '第 1 个' + (spot || '…') + '，人少好拍；第 2 个适合多人；第 3 个性价比高', '逐个地点字幕'],
        ['15-20s', '手机录屏：私信/评论区互动', '想要完整清单的，评论区扣「' + act + '」，我私信发你', '评论区扣「' + act + '」'],
        ['20-25s', '结尾引导', '也可以直接点主页链接登记，我拉你进同城群', '点主页链接登记'],
      ],
      covers: [city + '周末' + act + '清单', '5 个' + act + '好去处'],
      hashtags: ['#' + city + '周末去哪儿', '#' + city + act + '推荐', '#同城探店', '#' + city + '同城'],
    });

    scripts.push({
      tag: '模板 C · 招募式',
      title: '《' + place + '这周末' + act + '，还缺 2 人》',
      dur: '10-15s',
      shots: [
        ['0-3s', '地点实景 + 大字「缺 2 人」', '这周末' + place + act + '，还缺 2 个人', place + ' · 缺 2 人'],
        ['3-7s', '口播说明时间地点人数', '时间周六下午，地点' + place + '，人多热闹，费用 AA', '周六下午 · AA'],
        ['7-11s', '手机录屏：私信报名 / 落地页登记', '私信我或者点主页链接登记，满了就关', '私信 / 主页链接报名'],
        ['11-15s', '结尾定格', '名额有限，先到先得', '名额有限'],
      ],
      covers: ['缺 2 人！', place + act + '招募'],
      hashtags: ['#' + city + '同城', '#' + city + '同城活动', '#' + act + '搭子', '#组队'],
    });

    return scripts;
  }

  $('#genForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const city = $('#genCity').value.trim() || '北京';
    const act = $('#genAct').value;
    const spot = $('#genSpot').value.trim();
    const list = genScripts(city, act, spot);
    $('#genOut').innerHTML = list.map((s, idx) => {
      const shots = s.shots.map((r) => '<tr><td>' + esc(r[0]) + '</td><td>' + esc(r[1]) + '</td><td>' + esc(r[2]) + '</td><td>' + esc(r[3]) + '</td></tr>').join('');
      return '<div class="script">' +
        '<div class="script-head"><span class="script-title">' + esc(s.title) + '</span><span class="tag">' + esc(s.tag) + ' · ' + s.dur + '</span></div>' +
        '<table><thead><tr><th>时间</th><th>画面</th><th>口播</th><th>字幕</th></tr></thead><tbody>' + shots + '</tbody></table>' +
        '<div class="copy-line"><div class="txt"><b>标题：</b>' + esc(s.title) + '</div><button class="btn mini" data-copy-text="' + esc(s.title) + '">复制标题</button></div>' +
        '<div class="copy-line"><div class="txt"><b>封面：</b>' + esc(s.covers.join(' / ')) + '</div><button class="btn mini" data-copy-text="' + esc(s.covers.join(' / ')) + '">复制封面</button></div>' +
        '<div class="copy-line"><div class="txt"><b>话题：</b>' + esc(s.hashtags.join(' ')) + '</div><button class="btn mini" data-copy-text="' + esc(s.hashtags.join(' ')) + '">复制话题</button></div>' +
        '<div class="script-head" style="margin-top:10px"><span class="meta">脚本生成于 ' + esc(city) + ' · ' + esc(act) + '</span>' +
        '<button class="btn primary mini" data-save="' + idx + '">存入内容日历</button></div></div>';
    }).join('');
    window.__lastScripts = list;
    $('#genOut').scrollIntoView({ behavior: 'smooth', block: 'start' });
  });
  $('#genOut').addEventListener('click', (e) => {
    const t = e.target;
    if (t.dataset.copyText) return copyText(t.dataset.copyText);
    if (t.dataset.save) {
      const s = (window.__lastScripts || [])[Number(t.dataset.save)];
      if (!s) return;
      addCal({ date: today(), title: s.title, status: '待拍' });
      toast('已存入内容日历');
    }
  });

  // ---------- 内容日历（localStorage） ----------
  const CAL_KEY = 'promo_sys_calendar';
  function today() { const d = new Date(); return d.getFullYear() + '-' + ('0' + (d.getMonth() + 1)).slice(-2) + '-' + ('0' + d.getDate()).slice(-2); }
  function getCal() { try { return JSON.parse(localStorage.getItem(CAL_KEY) || '[]'); } catch (e) { return []; } }
  function setCal(list) { localStorage.setItem(CAL_KEY, JSON.stringify(list)); }
  function addCal(item) { const l = getCal(); l.unshift(Object.assign({ id: Date.now(), date: today(), title: '', status: '待拍' }, item)); setCal(l); renderCalendar(); }
  function renderCalendar() {
    const list = getCal().sort((a, b) => String(b.date).localeCompare(String(a.date)));
    $('#calList').innerHTML = list.length ? list.map((it) => (
      '<div class="cal-item' + (it.status === '已发' ? ' done' : '') + '">' +
      '<span class="cal-date">' + esc(it.date) + '</span>' +
      '<span class="cal-title">' + esc(it.title) + '</span>' +
      '<span class="st ' + esc(it.status) + '">' + esc(it.status) + '</span>' +
      '<button class="btn mini" data-cal="' + it.id + '">切换状态</button>' +
      '<button class="btn mini danger" data-caldel="' + it.id + '">删除</button></div>'
    )).join('') : '<div class="box" style="color:var(--muted)">还没有排期，去「内容工坊」生成脚本后存入，或在上方手动添加</div>';
  }
  $('#calForm').addEventListener('submit', (e) => {
    e.preventDefault();
    addCal({ date: $('#calDate').value || today(), title: $('#calTitle').value.trim(), status: $('#calStatus').value });
    $('#calTitle').value = '';
  });
  $('#calList').addEventListener('click', (e) => {
    const t = e.target;
    if (t.dataset.caldel) { setCal(getCal().filter((x) => String(x.id) !== t.dataset.caldel)); return renderCalendar(); }
    if (t.dataset.cal) {
      const l = getCal(); const it = l.find((x) => String(x.id) === t.dataset.cal); if (!it) return;
      const order = ['待拍', '待发', '已发'];
      it.status = order[(order.indexOf(it.status) + 1) % order.length];
      setCal(l); renderCalendar();
    }
  });
  $('#clearDone').addEventListener('click', () => { setCal(getCal().filter((x) => x.status !== '已发')); renderCalendar(); });

  // ---------- 初始化 ----------
  $('#calDate').value = today();
  if (!state.auth) {
    showLogin();
  } else {
    api('/api/admin/promo/overview?days=30').then((d) => { renderBoard(d); loadCampaigns(); loadChannels(); loadLeads(); }).catch(() => showLogin());
  }
})();
