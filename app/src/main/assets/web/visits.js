/*
 * 喂了猫 · 电脑管理 —— 上门单（第二批）
 *
 * 左边月历（周一开头），右边选中那天的清单。
 * 能做：新建、编辑、复制、取消、恢复、删除、批量排期、整批改时间、整批取消。
 * 所有规则（能不能改、冲突怎么算、批量排期怎么生成日期）都在手机上，和手机 App 是同一套代码；
 * 这里只负责显示和收集输入。
 *
 * 用到 app.js 里的：$、api、run、el、toast、field、textArea、showDialog、closeDialog、state、ready、loadClients。
 */
'use strict';

// ———————————————— 日期小工具（都用电脑本地时间，和手机一样是北京时间） ————————————————

const WEEKDAYS = ['一', '二', '三', '四', '五', '六', '日'];
const pad2 = (n) => String(n).padStart(2, '0');
const ymd = (d) => d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate());
const parseYmd = (s) => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
const addDays = (d, n) => new Date(d.getFullYear(), d.getMonth(), d.getDate() + n);
const mondayOf = (d) => addDays(d, -((d.getDay() + 6) % 7));
const todayYmd = () => ymd(new Date());
const weekdayOf = (s) => '周' + WEEKDAYS[(parseYmd(s).getDay() + 6) % 7];
const monthDay = (s) => { const d = parseYmd(s); return (d.getMonth() + 1) + '月' + d.getDate() + '日'; };

// ———————————————— 农历和节日（浏览器自带中国历法，不用联网） ————————————————

let lunarFormat = null;
try { lunarFormat = new Intl.DateTimeFormat('zh-CN-u-ca-chinese', { month: 'long', day: 'numeric' }); } catch (e) { /* 老浏览器不支持就不显示 */ }
const LUNAR_DAY_NAMES = ['初一', '初二', '初三', '初四', '初五', '初六', '初七', '初八', '初九', '初十',
  '十一', '十二', '十三', '十四', '十五', '十六', '十七', '十八', '十九', '二十',
  '廿一', '廿二', '廿三', '廿四', '廿五', '廿六', '廿七', '廿八', '廿九', '三十'];
const SOLAR_FESTIVALS = { '1-1': '元旦', '2-14': '情人节', '3-8': '妇女节', '5-1': '劳动节', '6-1': '儿童节', '10-1': '国庆节', '12-25': '圣诞节' };
const LUNAR_FESTIVALS = { '正月1': '春节', '正月15': '元宵节', '二月2': '龙抬头', '五月5': '端午节', '七月7': '七夕', '八月15': '中秋节', '九月9': '重阳节', '腊月8': '腊八', '腊月23': '小年' };
const lunarCache = new Map();

/*
 * 浏览器自带的农历偶尔和官方差一天（新月正好落在半夜前后时，算法有误差）。核对过的更正放这里。
 * 2027 年：官方春节是 2 月 6 日（腊月只有 29 天，2 月 5 日廿九就是除夕），浏览器算成了 2 月 7 日；
 * 正月 30 天，到 3 月 7 日，3 月 8 日二月初一起又对上了。
 */
const LUNAR_FIXES = [
  { from: '2027-02-06', to: '2027-03-07', month: '正月' },
];

function lunarRaw(d) {
  const key = ymd(d);
  for (const fix of LUNAR_FIXES) {
    if (key >= fix.from && key <= fix.to) {
      const day = Math.round((d - parseYmd(fix.from)) / 864e5) + 1;
      return { text: day === 1 ? fix.month : LUNAR_DAY_NAMES[day - 1], month: fix.month, day, full: fix.month + LUNAR_DAY_NAMES[day - 1] };
    }
  }
  if (!lunarFormat) return { text: '', month: '', day: 0, full: '' };
  try {
    const parts = lunarFormat.formatToParts(d);
    const month = (parts.find((p) => p.type === 'month') || {}).value || '';
    const day = parseInt((parts.find((p) => p.type === 'day') || {}).value, 10);
    if (!day) return { text: '', month: '', day: 0, full: '' };
    return { text: day === 1 ? month : LUNAR_DAY_NAMES[day - 1], month, day, full: month + LUNAR_DAY_NAMES[day - 1] };
  } catch (e) {
    return { text: '', month: '', day: 0, full: '' };
  }
}

/** 某天的农历：text 是格子里显示的（节日优先），full 是右边大日期下面的 */
function lunarOf(d) {
  const key = ymd(d);
  if (lunarCache.has(key)) return lunarCache.get(key);
  const r = lunarRaw(d);
  let festival = SOLAR_FESTIVALS[(d.getMonth() + 1) + '-' + d.getDate()] || LUNAR_FESTIVALS[r.month + r.day] || '';
  if (!festival && r.month === '腊月' && lunarRaw(addDays(d, 1)).day === 1) festival = '除夕';
  const result = {
    text: festival || r.text,
    festival: !!festival,
    firstDay: r.day === 1,
    month: r.month,
    full: r.full ? '农历' + r.full + (festival ? ' · ' + festival : '') : festival,
  };
  lunarCache.set(key, result);
  return result;
}

// ———————————————— 状态 ————————————————

const vs = {
  month: new Date(new Date().getFullYear(), new Date().getMonth(), 1), // 正在看的月份（1 号）
  sel: todayYmd(),     // 选中的那天
  byDate: {},          // '2027-01-28' → 那天的单（手机已按时间排好）
  loadToken: 0,        // 快速翻月时，只认最后一次请求
};

// ———————————————— 月历 ————————————————

function gridStart() { return mondayOf(vs.month); }

async function loadMonth() {
  const token = ++vs.loadToken;
  const from = gridStart();
  const to = addDays(from, 41);
  const list = await run(() => api('GET', '/api/visits?from=' + ymd(from) + '&to=' + ymd(to)));
  if (token !== vs.loadToken || !list) return;
  vs.byDate = {};
  for (const v of list) (vs.byDate[v.date] = vs.byDate[v.date] || []).push(v);
  renderGrid();
  renderSide();
}

function renderGrid() {
  const y = vs.month.getFullYear();
  const m = vs.month.getMonth();
  const first = lunarOf(new Date(y, m, 1)).month;
  const last = lunarOf(new Date(y, m + 1, 0)).month;
  $('#vTitle').firstChild.textContent = y + '年' + (m + 1) + '月 ';
  $('#vSub').textContent = first ? '农历' + (first === last ? first : first + '–' + last) : '';

  const start = gridStart();
  const today = todayYmd();
  const cells = [];
  for (let i = 0; i < 42; i++) {
    const d = addDays(start, i);
    const s = ymd(d);
    const L = lunarOf(d);
    const list = vs.byDate[s] || [];
    const weekend = d.getDay() === 0 || d.getDay() === 6;
    const shown = list.slice(0, 4).map((v) => el('span', {
      class: 'chip st-' + v.status + (v.conflict ? ' conflict' : ''),
      'data-id': v.id,
      title: v.time + '–' + v.endTime + ' ' + v.clientName + ' · ' + v.addressLabel + ' · ' + v.statusLabel + (v.conflict ? ' · 时间冲突' : ''),
    }, v.conflict ? '⚠' : null, el('i', null, v.time), ' ' + v.clientName));
    const active = list.filter((v) => v.status !== 'CANCELLED').length;
    cells.push(el('div', {
      class: 'cell' + (d.getMonth() !== m ? ' out' : '') + (s === today ? ' today' : '') +
        (s === vs.sel ? ' sel' : '') + (weekend ? ' weekend' : ''),
      'data-d': s,
    },
    el('div', { class: 'hd' },
      el('span', { class: 'n' }, d.getDate()),
      el('span', { class: 'lu' + (L.festival ? ' fest' : L.firstDay ? ' m1' : '') }, L.text),
      active > 0 ? el('span', { class: 'count', title: '不算已取消的' }, active + ' 单') : null),
    shown,
    list.length > 4 ? el('span', { class: 'more' }, '还有 ' + (list.length - 4) + ' 张') : null));
  }
  $('#vGrid').replaceChildren(...cells);
}

/** 只换选中样式，不重画格子（不然双击时第二下点到的是新格子，双击就不灵了） */
function selectDay(s) {
  vs.sel = s;
  for (const cell of $('#vGrid').children) cell.classList.toggle('sel', cell.dataset.d === s);
  renderSide();
}

function jumpTo(dateStr) {
  const d = parseYmd(dateStr);
  vs.sel = dateStr;
  vs.month = new Date(d.getFullYear(), d.getMonth(), 1);
  return loadMonth();
}

function stepMonth(n) {
  vs.month = new Date(vs.month.getFullYear(), vs.month.getMonth() + n, 1);
  const first = ymd(vs.month);
  // 翻到本月就选今天，翻到别的月选 1 号
  vs.sel = todayYmd().slice(0, 7) === first.slice(0, 7) ? todayYmd() : first;
  loadMonth();
}

// ———————————————— 右边：当天清单 ————————————————

function renderSide() {
  const d = parseYmd(vs.sel);
  const L = lunarOf(d);
  const list = vs.byDate[vs.sel] || [];
  const diff = Math.round((d - parseYmd(todayYmd())) / 864e5);
  const relative = diff === 0 ? '今天' : diff === 1 ? '明天' : diff === -1 ? '昨天' : diff > 0 ? diff + ' 天后' : (-diff) + ' 天前';
  const weekend = d.getDay() === 0 || d.getDay() === 6;

  $('#vBig').className = 'big' + (weekend ? ' weekend' : '');
  $('#vBig').replaceChildren(
    el('b', null, d.getDate()),
    el('div', null, d.getFullYear() + '年' + (d.getMonth() + 1) + '月 ' + weekdayOf(vs.sel),
      el('br'), [L.full, relative].filter(Boolean).join(' · ')));

  const active = list.filter((v) => v.status !== 'CANCELLED');
  const pending = list.filter((v) => v.status === 'PENDING').length;
  const conflicts = list.filter((v) => v.conflict).length;
  $('#vDayInfo').replaceChildren(...[
    list.length === 0 ? '' : active.length + ' 张单' + (pending ? '，待上门 ' + pending : ''),
    conflicts ? el('div', { class: 'warn-line' }, '⚠ 有 ' + conflicts + ' 张时间重叠，点开看看要不要调') : null,
  ].filter(Boolean));

  $('#vItems').replaceChildren(...(list.length === 0
    ? [el('li', { class: 'none-yet' }, '这天没有上门单')]
    : list.map((v) => el('li', {
      class: 'vitem st-' + v.status + (v.conflict ? ' conflict' : ''),
      onclick: () => openVisitDetail(v.id),
    },
    el('div', { class: 'l1' },
      el('span', { class: 'vt' }, v.time + '–' + v.endTime),
      el('b', null, v.clientName),
      el('span', { class: 'sbadge st-' + v.status }, v.statusLabel)),
    el('div', { class: 'l2' }, '📍 ' + v.addressLabel),
    v.catNames ? el('div', { class: 'l2' }, '🐱 ' + v.catNames) : null,
    v.note ? el('div', { class: 'l2 note' }, v.note.length > 50 ? v.note.slice(0, 50) + '…' : v.note) : null,
    v.conflict ? el('div', { class: 'warn-line' }, '⚠ 和别的单时间重叠') : null))));
}

// ———————————————— 一张单的详情和操作 ————————————————

async function openVisitDetail(visitId) {
  const d = await run(() => api('GET', '/api/visits/' + visitId));
  if (!d) return;
  const v = d.visit;
  const rows = [
    ['状态', el('span', { class: 'sbadge st-' + v.status }, v.statusLabel)],
    ['时间', monthDay(v.date) + ' ' + weekdayOf(v.date) + '　' + v.time + '–' + v.endTime + '（' + v.durationMinutes + ' 分钟）'],
    ['客户', v.clientName],
    ['地址', v.addressLabel],
    ['猫', v.catNames || '（没选猫）'],
    ['检查清单', d.templateName || (d.templateId ? '（模板已删除，检查项还在）' : '不用模板')],
    v.note ? ['备注', v.note] : null,
    d.arrivedAt ? ['到达', d.arrivedAt] : null,
    d.departedAt ? ['离开', d.departedAt] : null,
    v.seriesId ? ['批量排期', d.seriesPendingCount > 0 ? '这一批还有 ' + d.seriesPendingCount + ' 张待上门' : '这一批已经没有待上门的了'] : null,
  ].filter(Boolean);

  const notes = [];
  if (v.conflict) notes.push(el('div', { class: 'warn-line' }, '⚠ 这张单和别的单时间重叠'));
  if (v.status === 'IN_PROGRESS') notes.push(el('div', { class: 'hint-line' }, '正在手机上进行中，电脑上不能改，只能取消或删除。'));
  if (v.status === 'COMPLETED') notes.push(el('div', { class: 'hint-line' }, '上门记录、照片和报告下一批才搬到电脑上，现在请在手机上看。'));

  const btn = (text, onclick, cls) => el('button', { class: 'btn' + (cls ? ' ' + cls : ''), type: 'button', onclick }, text);
  const left = [btn('删除', () => deleteVisit(v), 'danger')];
  const right = [];
  if (v.status === 'PENDING' && d.seriesPendingCount > 0) {
    left.push(btn('整批改时间', () => openSeriesTime(d)), btn('整批取消', () => cancelSeries(d)));
  }
  if (v.status === 'PENDING' || v.status === 'IN_PROGRESS') right.push(btn('取消这张', () => cancelVisit(v)));
  if (v.status === 'CANCELLED') right.push(btn('恢复', () => restoreVisit(v), 'primary'));
  right.push(btn('复制', () => openVisitForm({ copyFromId: v.id })));
  if (v.status === 'PENDING') right.push(btn('编辑', () => openVisitForm({ visitId: v.id }), 'primary'));

  showDialog(el('div', null,
    el('div', { class: 'dialog-head' }, monthDay(v.date) + ' ' + v.time + ' · ' + v.clientName),
    el('div', { class: 'dialog-body' },
      notes,
      el('dl', { class: 'kv' }, rows.flatMap(([k, val]) => [el('dt', null, k), el('dd', null, val)]))),
    el('div', { class: 'dialog-foot' }, left, el('span', { class: 'spacer' }), right,
      btn('关闭', closeDialog))));
}

async function afterChange(message, dateStr) {
  closeDialog();
  toast(message);
  if (dateStr) await jumpTo(dateStr); else await loadMonth();
}

async function cancelVisit(v) {
  const ok = await run(() => api('POST', '/api/visits/' + v.id + '/cancel'));
  if (ok !== undefined) await afterChange('已取消。点开这张单还能恢复');
}

async function restoreVisit(v) {
  const ok = await run(() => api('POST', '/api/visits/' + v.id + '/restore'));
  if (ok !== undefined) await afterChange('已恢复成待上门');
}

async function deleteVisit(v) {
  const extra = v.status === 'COMPLETED' || v.status === 'IN_PROGRESS'
    ? '\n这张单的打卡、勾选记录和 App 里的照片会一起删掉（已存到手机相册的照片不受影响）。'
    : '';
  if (!confirm('彻底删除 ' + monthDay(v.date) + ' ' + v.time + ' ' + v.clientName + ' 这张单？不能恢复。' + extra +
    (v.status === 'PENDING' ? '\n（只是不去了的话，用「取消这张」更好，之后还能恢复）' : ''))) return;
  const ok = await run(() => api('DELETE', '/api/visits/' + v.id));
  if (ok !== undefined) await afterChange('已删除');
}

async function cancelSeries(d) {
  if (!confirm('把这一批还没上门的 ' + d.seriesPendingCount + ' 张全部取消？\n已完成、进行中的不动；取消的单之后可以一张张恢复。')) return;
  const result = await run(() => api('POST', '/api/series/' + encodeURIComponent(d.visit.seriesId) + '/cancel'));
  if (result) await afterChange('取消了 ' + result.count + ' 张');
}

function openSeriesTime(d) {
  const fromSelect = el('select', { name: 'fromTime' },
    el('option', { value: '' }, '这一批全部'),
    d.seriesTimes.map((t) => el('option', { value: t }, '只改原来是 ' + t + ' 的')));
  const newTime = el('input', { type: 'time', name: 'newTime', value: d.visit.time, required: true });
  const form = el('form', {
    onsubmit: async (e) => {
      e.preventDefault();
      const body = { fromTime: fromSelect.value || null, newTime: newTime.value };
      if (!body.newTime) { toast('请填新的时间', true); return; }
      const result = await run(() => api('POST', '/api/series/' + encodeURIComponent(d.visit.seriesId) + '/time', body));
      if (result) await afterChange('改了 ' + result.count + ' 张，日期都不变');
    },
  },
  el('div', { class: 'dialog-head' }, '整批改时间'),
  el('div', { class: 'dialog-body' },
    el('p', { class: 'hint-line' }, '这一批里还没上门的单（共 ' + d.seriesPendingCount + ' 张），日期不变，只改钟点。'),
    el('div', { class: 'form-grid' },
      d.seriesTimes.length > 1 ? field('改哪些', fromSelect, { hint: '一天排了好几次时，可以只改其中一档' }) : null,
      field('改成几点', newTime, { required: true }))),
  el('div', { class: 'dialog-foot' },
    el('button', { class: 'btn', type: 'button', onclick: closeDialog }, '取消'),
    el('button', { class: 'btn primary', type: 'submit' }, '确定')));
  showDialog(form);
}

// ———————————————— 选客户、地址、猫、清单（新建和批量排期共用） ————————————————

const addressText = (a) => a.label ? a.label + '（' + a.fullAddress + '）' : a.fullAddress;

/**
 * 客户 → 地址 → 猫 → 检查清单 四个框。规则和手机一样：
 * 选客户：自动选第一个地址、勾上这个地址所有在册的猫、清单用客户的默认清单；
 * 换地址：重新勾上新地址的猫。都可以手动改。
 * initial 里有 addressId 时（编辑、复制）按原样显示，不套默认值。
 */
function visitBasics(initial, opts) {
  const s = {
    clientId: initial.clientId || null,
    addressId: initial.addressId || null,
    catIds: (initial.catIds || []).slice(),
    keepCats: new Set(initial.catIds || []), // 原来勾过的猫，哪怕后来停用了也显示
    detail: null,
  };
  const clients = opts.clients.slice();
  if (s.clientId && !clients.some((c) => c.id === s.clientId)) {
    clients.push({ id: s.clientId, name: (opts.clientName || '客户') + '（已归档）' });
  }
  const clientSelect = el('select', { disabled: opts.lockClient || null, value: s.clientId ? String(s.clientId) : '' },
    el('option', { value: '' }, clients.length ? '请选择客户' : '还没有客户，先去「客户」页添加'),
    clients.map((c) => el('option', { value: String(c.id) }, c.name)));
  const addressSelect = el('select');
  const catBox = el('div', { class: 'chips' });
  const templateSelect = el('select', { value: initial.templateId ? String(initial.templateId) : '' },
    el('option', { value: '' }, '不用模板'),
    (state.meta.templates || []).map((t) => el('option', { value: String(t.id) }, t.name)));
  if (initial.templateId && templateSelect.value !== String(initial.templateId)) templateSelect.value = '';

  function renderAddresses() {
    const list = s.detail ? s.detail.addresses : [];
    addressSelect.replaceChildren(...(list.length
      ? list.map((a) => el('option', { value: String(a.id) }, addressText(a)))
      : [el('option', { value: '' }, s.clientId ? '这个客户还没有地址，先去「客户」页添加' : '先选客户')]));
    addressSelect.value = s.addressId ? String(s.addressId) : '';
  }

  function renderCats() {
    const cats = s.detail
      ? s.detail.cats.filter((c) => c.addressId === s.addressId && (c.isActive || s.keepCats.has(c.id)))
      : [];
    if (cats.length === 0) {
      catBox.replaceChildren(el('span', { class: 'muted' }, s.addressId ? '这个地址还没有登记在册的猫' : '先选地址'));
      return;
    }
    catBox.replaceChildren(...cats.map((c) => el('label', { class: 'check' },
      el('input', {
        type: 'checkbox',
        checked: s.catIds.includes(c.id),
        onchange: (e) => {
          s.catIds = e.target.checked ? s.catIds.concat(c.id) : s.catIds.filter((x) => x !== c.id);
        },
      }),
      c.name + (c.isActive ? '' : '（已停用）'))));
  }

  async function loadClient(applyDefaults) {
    s.detail = null;
    if (s.clientId) {
      s.detail = await run(() => api('GET', '/api/clients/' + s.clientId));
    }
    if (applyDefaults) {
      const address = s.detail && s.detail.addresses[0];
      s.addressId = address ? address.id : null;
      s.catIds = s.detail ? s.detail.cats.filter((c) => c.addressId === s.addressId && c.isActive).map((c) => c.id) : [];
      s.keepCats = new Set();
      const fallback = (state.meta.templates || [])[0];
      const templateId = (s.detail && s.detail.client.defaultTemplateId) || (fallback ? fallback.id : null);
      templateSelect.value = templateId ? String(templateId) : '';
    }
    renderAddresses();
    renderCats();
  }

  clientSelect.addEventListener('change', () => {
    s.clientId = clientSelect.value ? Number(clientSelect.value) : null;
    loadClient(true);
  });
  addressSelect.addEventListener('change', () => {
    s.addressId = addressSelect.value ? Number(addressSelect.value) : null;
    s.catIds = s.detail ? s.detail.cats.filter((c) => c.addressId === s.addressId && c.isActive).map((c) => c.id) : [];
    renderCats();
  });

  renderAddresses();
  renderCats();
  const loaded = s.clientId ? loadClient(!s.addressId) : Promise.resolve();

  return {
    nodes: [
      field('客户', clientSelect, { required: true, hint: opts.lockClient ? '改单不能换客户；要换请删掉重建' : null }),
      field('地址', addressSelect, { required: true }),
      field('这次照顾哪几只猫', catBox, { full: true }),
      field('检查清单', templateSelect, { hint: '默认用客户设置的清单' }),
    ],
    loaded,
    value() {
      return {
        clientId: s.clientId,
        addressId: s.addressId,
        catIds: s.catIds.slice(),
        templateId: templateSelect.value ? Number(templateSelect.value) : null,
      };
    },
    check() {
      if (!s.clientId) return '请先选择客户';
      if (!s.addressId) return '请选择地址';
      return null;
    },
  };
}

async function activeClients() {
  return (await run(() => api('GET', '/api/clients?q=&archived=0'))) || [];
}

function timeInput(value) { return el('input', { type: 'time', value, required: true }); }
function durationInput(value) { return el('input', { type: 'number', min: 5, max: 720, value: String(value), required: true }); }

/** 停止输入 300 毫秒后才执行（边打字边查冲突，不然每按一下键就问一次手机） */
function debounced(fn, ms) {
  let timer = null;
  return () => { clearTimeout(timer); timer = setTimeout(fn, ms || 300); };
}

/** 直接调接口、不弹红色提示（预览、查冲突时用，填到一半出错很正常） */
async function quiet(method, path, body) {
  try { return { data: await api(method, path, body) }; } catch (e) { return { error: e.message }; }
}

// ———————————————— 新建 / 编辑 / 复制一张 ————————————————

async function openVisitForm({ visitId = 0, copyFromId = 0, date = null, clientId = null } = {}) {
  const sourceId = visitId || copyFromId;
  let source = null;
  if (sourceId) {
    source = await run(() => api('GET', '/api/visits/' + sourceId));
    if (!source) return;
    if (visitId && source.visit.status !== 'PENDING') { toast('这张单已经开始、完成或取消了，不能再改', true); return; }
  }
  const clients = await activeClients();
  const isEdit = !!visitId;
  const v = source ? source.visit : null;
  // 复制：内容都照搬，日期默认往后一天
  const startDate = v ? (copyFromId ? ymd(addDays(parseYmd(v.date), 1)) : v.date) : (date || vs.sel);

  const basics = visitBasics(v ? {
    clientId: v.clientId, addressId: v.addressId, catIds: source.catIds, templateId: source.templateId,
  } : { clientId }, { clients, lockClient: isEdit, clientName: v ? v.clientName : null });
  const dateInput = el('input', { type: 'date', value: startDate, required: true });
  const time = timeInput(v ? v.time : '09:00');
  const duration = durationInput(v ? v.durationMinutes : state.meta.defaultDurationMinutes);
  const note = textArea('note', v ? v.note : '', '这次特别要注意的事');
  const conflictBox = el('div', { class: 'conflict-box', hidden: true });

  const checkConflicts = debounced(async () => {
    if (!dateInput.value || !time.value || !duration.value) { conflictBox.hidden = true; return; }
    const r = await quiet('POST', '/api/visits/conflicts', {
      starts: [dateInput.value + 'T' + time.value],
      durationMinutes: Number(duration.value),
      excludeId: isEdit ? visitId : null,
    });
    const hits = r.data && r.data[0] ? r.data[0].with : [];
    conflictBox.hidden = hits.length === 0;
    conflictBox.replaceChildren('⚠ 和这天已有的单时间重叠：', el('br'), hits.join('；'), el('br'),
      el('span', { class: 'muted' }, '还是可以保存，确认一下来得及就行。'));
  });
  for (const input of [dateInput, time, duration]) input.addEventListener('input', checkConflicts);

  const form = el('form', {
    onsubmit: async (e) => {
      e.preventDefault();
      const problem = basics.check();
      if (problem) { toast(problem, true); return; }
      const body = Object.assign({ id: isEdit ? visitId : 0 }, basics.value(), {
        date: dateInput.value,
        time: time.value,
        durationMinutes: Number(duration.value),
        note: note.value.trim(),
      });
      const result = await run(() => api('POST', '/api/visits', body));
      if (result) await afterChange(isEdit ? '已保存' : '已新建，手机上会按时提醒', body.date);
    },
  },
  el('div', { class: 'dialog-head' }, isEdit ? '编辑上门单' : copyFromId ? '复制上门单' : '新建上门单'),
  el('div', { class: 'dialog-body' },
    copyFromId ? el('p', { class: 'hint-line' }, '内容照搬原来那张，日期默认往后一天，改好再保存。') : null,
    el('div', { class: 'form-grid' },
      basics.nodes,
      field('日期', dateInput, { required: true }),
      field('几点到', time, { required: true }),
      field('预计多久（分钟）', duration, { required: true }),
      el('div', null),
      el('div', { class: 'full' }, conflictBox),
      field('备注', note, { full: true }))),
  el('div', { class: 'dialog-foot' },
    el('button', { class: 'btn', type: 'button', onclick: closeDialog }, '取消'),
    el('button', { class: 'btn primary', type: 'submit' }, '保存')));
  showDialog(form);
  await basics.loaded;
  checkConflicts();
}

// ———————————————— 批量排期 ————————————————

async function openBatchForm({ clientId = null, date = null } = {}) {
  const clients = await activeClients();
  const basics = visitBasics({ clientId }, { clients });
  const from = date || (vs.sel < todayYmd() ? todayYmd() : vs.sel);
  const startInput = el('input', { type: 'date', value: from, required: true });
  const endInput = el('input', { type: 'date', value: ymd(addDays(parseYmd(from), 8)), required: true });
  const every = el('select', null,
    el('option', { value: '1' }, '每天'),
    el('option', { value: '2' }, '隔一天（每 2 天）'),
    [3, 4, 5, 6, 7].map((n) => el('option', { value: String(n) }, '每 ' + n + ' 天')));
  let times = ['09:00'];
  const timeChips = el('div', { class: 'chips' });
  const newTime = el('input', { type: 'time', value: '18:00' });
  const duration = durationInput(state.meta.defaultDurationMinutes);
  const note = textArea('note', '', '每张单都会带上这段备注');
  const preview = el('div', { class: 'preview' });
  const summary = el('span', { class: 'summary' });
  const submit = el('button', { class: 'btn primary', type: 'submit', disabled: true }, '生成');

  let starts = [];
  let excluded = new Set();
  let conflictsAt = {};
  let previewToken = 0;

  function renderTimes() {
    timeChips.replaceChildren(...times.map((t) => el('span', { class: 'time-chip' }, t,
      times.length > 1 ? el('button', {
        type: 'button', title: '去掉这个时间', onclick: () => { times = times.filter((x) => x !== t); renderTimes(); refreshPreview(); },
      }, '×') : null)));
  }

  function renderPreview(limited, max) {
    const groups = {};
    for (const s of starts) (groups[s.slice(0, 10)] = groups[s.slice(0, 10)] || []).push(s);
    preview.replaceChildren(...Object.entries(groups).map(([day, list]) => {
      const L = lunarOf(parseYmd(day));
      return el('div', { class: 'pv-row' },
        el('span', { class: 'pv-day' }, monthDay(day) + ' ' + weekdayOf(day), L.festival ? el('em', null, L.text) : null),
        list.map((s) => el('button', {
          type: 'button',
          class: 'pill' + (excluded.has(s) ? ' off' : '') + (conflictsAt[s] ? ' conflict' : ''),
          title: (conflictsAt[s] ? '时间重叠：' + conflictsAt[s].join('；') + '\n' : '') + (excluded.has(s) ? '点一下加回来' : '点一下去掉这次'),
          onclick: () => { excluded.has(s) ? excluded.delete(s) : excluded.add(s); renderPreview(limited, max); },
        }, (conflictsAt[s] ? '⚠ ' : '') + s.slice(11))));
    }));
    const count = starts.length - excluded.size;
    const conflictCount = starts.filter((s) => !excluded.has(s) && conflictsAt[s]).length;
    summary.replaceChildren(
      '将生成 ', el('b', null, count), ' 张',
      excluded.size ? '（去掉了 ' + excluded.size + ' 张）' : '',
      conflictCount ? el('span', { class: 'warn-text' }, '，其中 ' + conflictCount + ' 张和已有的单时间重叠') : '',
      limited ? el('span', { class: 'warn-text' }, '。一次最多 ' + max + ' 张，后面的没算进来') : '');
    submit.disabled = count === 0;
    submit.textContent = count ? '生成 ' + count + ' 张' : '生成';
  }

  const refreshPreview = debounced(async () => {
    const token = ++previewToken;
    if (!startInput.value || !endInput.value || !duration.value) return;
    const sched = await quiet('POST', '/api/visits/schedule', {
      startDate: startInput.value, endDate: endInput.value, everyNDays: Number(every.value), times,
    });
    if (token !== previewToken) return;
    if (sched.error) {
      starts = [];
      preview.replaceChildren(el('div', { class: 'muted' }, sched.error));
      summary.replaceChildren();
      submit.disabled = true;
      return;
    }
    const conflicts = await quiet('POST', '/api/visits/conflicts', {
      starts: sched.data.starts, durationMinutes: Number(duration.value),
    });
    if (token !== previewToken) return;
    starts = sched.data.starts;
    excluded = new Set([...excluded].filter((s) => starts.includes(s)));
    conflictsAt = {};
    for (const c of (conflicts.data || [])) conflictsAt[c.start] = c.with;
    renderPreview(sched.data.limited, sched.data.max);
  });

  for (const input of [startInput, endInput, duration]) input.addEventListener('input', refreshPreview);
  every.addEventListener('change', refreshPreview);
  startInput.addEventListener('change', () => {
    // 开始日期挪到结束日期后面了，结束日期跟着挪
    if (startInput.value && endInput.value && endInput.value < startInput.value) endInput.value = startInput.value;
  });
  const addTime = el('button', {
    type: 'button',
    class: 'btn small',
    onclick: () => {
      if (!newTime.value) return;
      if (!times.includes(newTime.value)) times = times.concat(newTime.value).sort();
      renderTimes();
      refreshPreview();
    },
  }, '＋ 添加');

  const form = el('form', {
    onsubmit: async (e) => {
      e.preventDefault();
      const problem = basics.check();
      if (problem) { toast(problem, true); return; }
      const chosen = starts.filter((s) => !excluded.has(s));
      if (chosen.length === 0) { toast('没有要生成的单', true); return; }
      const body = Object.assign(basics.value(), {
        durationMinutes: Number(duration.value),
        note: note.value.trim(),
        starts: chosen,
      });
      submit.disabled = true;
      const result = await run(() => api('POST', '/api/visits/batch', body));
      submit.disabled = false;
      if (result) await afterChange('已生成 ' + result.count + ' 张，手机上会按时提醒', chosen[0].slice(0, 10));
    },
  },
  el('div', { class: 'dialog-head' }, '批量排期'),
  el('div', { class: 'dialog-body' },
    el('div', { class: 'form-grid' },
      basics.nodes,
      field('从哪天', startInput, { required: true }),
      field('到哪天（含）', endInput, { required: true }),
      field('多久去一次', every),
      field('预计多久（分钟）', duration, { required: true }),
      field('每天几点到', el('div', null, timeChips, el('div', { class: 'add-time' }, newTime, addTime)), {
        full: true, hint: '一天去两次就加两个时间，比如 09:00 和 18:00',
      }),
      field('备注', note, { full: true }),
      el('div', { class: 'form-subtitle' }, '预览', el('span', { class: 'muted small' }, '　点某个时间可以去掉那一次，再点加回来')),
      el('div', { class: 'full' }, preview))),
  el('div', { class: 'dialog-foot' }, summary, el('span', { class: 'spacer' }),
    el('button', { class: 'btn', type: 'button', onclick: closeDialog }, '取消'),
    submit));
  renderTimes();
  showDialog(form);
  refreshPreview();
}

// ———————————————— 页面切换和启动 ————————————————

function showTab(name) {
  $('#visitsView').hidden = name !== 'visits';
  $('#clientsView').hidden = name !== 'clients';
  $('#tabVisits').classList.toggle('active', name === 'visits');
  $('#tabClients').classList.toggle('active', name === 'clients');
  try { history.replaceState(null, '', '#' + name); } catch (e) { /* 不影响使用 */ }
  if (name === 'visits') loadMonth(); else loadClients();
}

/** 客户页上的「排一单」「批量排期」按钮 */
function openVisitFromClient(clientId, batch) {
  showTab('visits');
  if (batch) openBatchForm({ clientId }); else openVisitForm({ clientId });
}

ready.then((ok) => {
  if (!ok) {
    // 连不上手机：客户页已经显示了提示
    $('#clientsView').hidden = false;
    return;
  }
  $('#vDow').replaceChildren(...WEEKDAYS.map((w, i) => el('div', { class: i > 4 ? 'weekend' : '' }, w)));
  $('#tabVisits').addEventListener('click', () => showTab('visits'));
  $('#tabClients').addEventListener('click', () => showTab('clients'));
  $('#vPrev').addEventListener('click', () => stepMonth(-1));
  $('#vNext').addEventListener('click', () => stepMonth(1));
  $('#vToday').addEventListener('click', () => jumpTo(todayYmd()));
  $('#vNew').addEventListener('click', () => openVisitForm({ date: vs.sel }));
  $('#vBatch').addEventListener('click', () => openBatchForm({}));
  $('#vAddDay').addEventListener('click', () => openVisitForm({ date: vs.sel }));

  // 单击格子选中那天，单击某张单打开它，双击格子在那天新建
  $('#vGrid').addEventListener('click', (e) => {
    const cell = e.target.closest('.cell');
    if (!cell) return;
    const chip = e.target.closest('.chip');
    selectDay(cell.dataset.d);
    if (chip) openVisitDetail(Number(chip.dataset.id));
  });
  $('#vGrid').addEventListener('dblclick', (e) => {
    const cell = e.target.closest('.cell');
    if (!cell || e.target.closest('.chip')) return;
    openVisitForm({ date: cell.dataset.d });
  });

  // 键盘：← → 翻月，T 回今天，N 新建（弹窗开着、正在输入时不管）
  document.addEventListener('keydown', (e) => {
    if ($('#visitsView').hidden || $('#dialog').open || e.ctrlKey || e.metaKey || e.altKey) return;
    if (e.target.closest('input, textarea, select')) return;
    if (e.key === 'ArrowLeft') stepMonth(-1);
    else if (e.key === 'ArrowRight') stepMonth(1);
    else if (e.key === 't' || e.key === 'T') jumpTo(todayYmd());
    else if (e.key === 'n' || e.key === 'N') { e.preventDefault(); openVisitForm({ date: vs.sel }); }
  });

  // 切回这个浏览器窗口时刷新一下（手机上可能刚改过）
  window.addEventListener('focus', () => {
    if (!$('#visitsView').hidden && !$('#dialog').open) loadMonth();
  });

  showTab(location.hash === '#clients' ? 'clients' : 'visits');
});
