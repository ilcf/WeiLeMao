/*
 * 喂了猫 · 电脑管理
 * 这个文件：和手机通信、小工具、客户/地址/猫咪（第一批）。上门单在 visits.js（第二批）。
 *
 * 纯 JavaScript，没有任何框架和外部文件：整个页面由手机上的「喂了猫」提供，不需要联网。
 * 所有数据都在手机上，这里只是通过 /api/... 读写。
 */
'use strict';

const state = {
  meta: null,          // 下拉选项：钥匙状态、性别、性格标签、检查清单模板
  clients: [],         // 左边列表
  selectedId: null,    // 当前选中的客户
  detail: null,        // 当前客户的详情（客户 + 地址 + 猫）
  creating: false,     // 正在新建客户
};

const $ = (selector) => document.querySelector(selector);

// ———————————————— 和手机通信 ————————————————

async function api(method, path, body, raw) {
  const options = { method, headers: { 'X-WeiLeMao': '1' } };
  if (body !== undefined) {
    if (raw) {
      options.body = body;
      options.headers['Content-Type'] = body.type || 'application/octet-stream';
    } else {
      options.body = JSON.stringify(body);
      options.headers['Content-Type'] = 'application/json; charset=utf-8';
    }
  }
  let response;
  try {
    response = await fetch(path, options);
  } catch (e) {
    throw new Error('连不上手机。看看手机上的「电脑管理」是不是关了，或者手机屏幕熄了。');
  }
  const text = await response.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { /* 不是 JSON */ }
  if (!response.ok) {
    throw new Error((data && data.error) || text || ('出错了（' + response.status + '）'));
  }
  return data;
}

/** 执行一个操作，出错时弹红色提示 */
async function run(action) {
  try {
    return await action();
  } catch (e) {
    toast(e.message, true);
    return undefined;
  }
}

// ———————————————— 小工具 ————————————————

/** 创建元素：el('div', {class: 'x', onclick: fn}, '文字', 子元素…) */
function el(tag, props, ...children) {
  const node = document.createElement(tag);
  for (const child of children.flat()) {
    if (child === null || child === undefined || child === false) continue;
    node.append(child instanceof Node ? child : String(child));
  }
  // 属性放在子元素之后设置：select 的 value 要等选项都加进去才设得上
  for (const [key, value] of Object.entries(props || {})) {
    if (value === undefined || value === null || value === false) continue;
    if (key === 'class') node.className = value;
    else if (key.startsWith('on')) node.addEventListener(key.slice(2), value);
    else if (key === 'value') node.value = value;
    else if (key === 'checked') node.checked = value;
    else if (value === true) node.setAttribute(key, '');
    else node.setAttribute(key, value);
  }
  return node;
}

let toastTimer = null;
function toast(message, isError) {
  const box = $('#toast');
  box.textContent = message;
  box.className = 'toast' + (isError ? ' error' : '');
  box.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { box.hidden = true; }, isError ? 6000 : 2500);
}

function labelOf(options, value) {
  const found = (options || []).find((o) => o.value === value);
  return found ? found.label : value;
}

// 表单字段
function field(label, input, opts = {}) {
  return el('div', { class: 'field' + (opts.full ? ' full' : '') },
    el('label', null, label, opts.required ? el('span', { class: 'req' }, ' *') : null),
    input,
    opts.hint ? el('div', { class: 'hint' }, opts.hint) : null);
}
function textInput(name, value, placeholder) {
  return el('input', { type: 'text', name, value: value || '', placeholder: placeholder || null });
}
function textArea(name, value, placeholder) {
  const area = el('textarea', { name, placeholder: placeholder || null });
  area.value = value || '';
  return area;
}
function selectInput(name, options, value) {
  return el('select', { name, value: value === null || value === undefined ? '' : String(value) },
    options.map((o) => el('option', { value: String(o.value) }, o.label)));
}
function formValue(form, name) {
  const input = form.elements[name];
  return input ? input.value.trim() : '';
}

// ———————————————— 客户列表 ————————————————

async function loadClients() {
  const keyword = $('#search').value.trim();
  const archived = $('#showArchived').checked ? '1' : '0';
  const list = await run(() => api('GET', '/api/clients?q=' + encodeURIComponent(keyword) + '&archived=' + archived));
  if (list) {
    state.clients = list;
    renderList();
  }
}

function renderList() {
  const ul = $('#clientList');
  ul.replaceChildren();
  if (state.clients.length === 0) {
    ul.append(el('li', { class: 'empty-list' }, $('#search').value.trim() ? '没有找到' : '还没有客户'));
    return;
  }
  for (const c of state.clients) {
    const sub = [c.phone, c.catNames ? '🐱 ' + c.catNames : ''].filter(Boolean).join('　');
    ul.append(el('li', {
      class: (c.id === state.selectedId ? 'active ' : '') + (c.isArchived ? 'archived' : ''),
      onclick: () => selectClient(c.id),
    },
    el('div', { class: 'name' }, c.name, c.isArchived ? el('span', { class: 'badge' }, '已归档') : null),
    sub ? el('div', { class: 'sub' }, sub) : null));
  }
}

async function selectClient(id) {
  const detail = await run(() => api('GET', '/api/clients/' + id));
  if (!detail) return;
  state.selectedId = id;
  state.creating = false;
  state.detail = detail;
  renderList();
  renderMain();
}

/** 改完东西后刷新：列表 + 当前客户 */
async function refresh() {
  await loadClients();
  if (state.selectedId) {
    const detail = await run(() => api('GET', '/api/clients/' + state.selectedId));
    if (detail) state.detail = detail;
  }
  renderMain();
}

// ———————————————— 右边：客户详情 ————————————————

function renderMain() {
  const main = $('#main');
  main.replaceChildren();
  if (state.creating) {
    main.append(clientSection(null));
    return;
  }
  if (!state.detail) {
    main.append(el('div', { class: 'empty' }, '左边选一个客户，或者点「新建客户」'));
    return;
  }
  main.append(clientSection(state.detail.client), addressSection(state.detail), catSection(state.detail));
}

function clientSection(client) {
  const isNew = !client;
  const c = client || {};
  const templates = [{ value: '', label: '不设置' }].concat(
    (state.meta.templates || []).map((t) => ({ value: String(t.id), label: t.name })));

  const form = el('form', { class: 'panel', onsubmit: (e) => { e.preventDefault(); saveClient(form, client); } },
    el('div', { class: 'form-grid' },
      field('称呼', textInput('name', c.name, '比如：张姐'), { required: true }),
      field('手机号', textInput('phone', c.phone)),
      field('微信昵称', textInput('wechatNickname', c.wechatNickname)),
      field('默认检查清单', selectInput('defaultTemplateId', templates, c.defaultTemplateId), {
        hint: '给这个客户新建上门单时，默认用哪个清单',
      }),
      field('紧急联系人', textInput('emergencyContactName', c.emergencyContactName)),
      field('紧急联系人电话', textInput('emergencyContactPhone', c.emergencyContactPhone)),
      field('备注', textArea('note', c.note), { full: true })),
    el('div', { class: 'actions' },
      el('button', { class: 'btn primary', type: 'submit' }, isNew ? '保存新客户' : '保存修改'),
      isNew ? el('button', { class: 'btn', type: 'button', onclick: () => { state.creating = false; renderMain(); } }, '取消') : null,
      el('span', { class: 'spacer' }),
      isNew ? null : el('button', { class: 'btn', type: 'button', onclick: () => toggleArchive(client) },
        client.isArchived ? '取消归档' : '归档'),
      isNew ? null : el('button', { class: 'btn danger', type: 'button', onclick: () => deleteClient(client) }, '删除客户')));

  return el('section', { class: 'section' },
    el('div', { class: 'section-head' },
      el('h2', null, isNew ? '新建客户' : client.name,
        !isNew && client.isArchived ? el('span', { class: 'badge' }, '已归档') : null),
      // 直接给这个客户排单（上门单页的新建弹窗，客户已选好）
      !isNew && !client.isArchived ? el('div', { class: 'head-actions' },
        el('button', { class: 'btn small', type: 'button', onclick: () => openVisitFromClient(client.id, false) }, '＋ 排一单'),
        el('button', { class: 'btn small', type: 'button', onclick: () => openVisitFromClient(client.id, true) }, '批量排期')) : null),
    form);
}

async function saveClient(form, client) {
  const template = formValue(form, 'defaultTemplateId');
  const body = {
    id: client ? client.id : 0,
    name: formValue(form, 'name'),
    phone: formValue(form, 'phone'),
    wechatNickname: formValue(form, 'wechatNickname'),
    note: formValue(form, 'note'),
    emergencyContactName: formValue(form, 'emergencyContactName'),
    emergencyContactPhone: formValue(form, 'emergencyContactPhone'),
    defaultTemplateId: template ? Number(template) : null,
    isArchived: client ? client.isArchived : false,
  };
  const result = await run(() => api('POST', '/api/clients', body));
  if (!result) return;
  toast(client ? '已保存' : '已新建客户，接着添加地址和猫咪吧');
  state.creating = false;
  state.selectedId = result.id;
  await refresh();
}

async function toggleArchive(client) {
  const ok = await run(() => api('POST', '/api/clients/' + client.id + '/archive', { archived: !client.isArchived }));
  if (ok === undefined) return;
  toast(client.isArchived ? '已取消归档' : '已归档：列表里默认不显示，记录都还在');
  await refresh();
}

async function deleteClient(client) {
  if (!confirm('删除「' + client.name + '」？\n会连带删除他的地址、猫和猫咪照片，不能恢复。\n（有上门记录的客户删不掉，可以改为归档）')) return;
  const ok = await run(() => api('DELETE', '/api/clients/' + client.id));
  if (ok === undefined) return;
  toast('已删除');
  state.selectedId = null;
  state.detail = null;
  await refresh();
}

// ———————————————— 地址 ————————————————

function addressSection(detail) {
  const list = detail.addresses.length === 0
    ? el('div', { class: 'none-yet' }, '还没有地址。先添加地址，才能添加猫咪。')
    : el('div', { class: 'cards' }, detail.addresses.map((a) => addressCard(a)));
  return el('section', { class: 'section' },
    el('div', { class: 'section-head' },
      el('h2', null, '地址', el('span', { class: 'badge' }, detail.addresses.length)),
      el('button', { class: 'btn', onclick: () => openAddressDialog(null) }, '＋ 添加地址')),
    list);
}

function addressCard(a) {
  const key = labelOf(state.meta.keyStatuses, a.keyStatus) + (a.hasDoorCode ? ' · 有门锁密码' : '');
  return el('div', { class: 'card' },
    el('div', { class: 'title' }, a.label || '地址', a.hasCoordinates ? el('span', { class: 'badge' }, '已校准坐标') : null),
    el('div', { class: 'line' }, a.fullAddress + (a.unitDetail ? '　' + a.unitDetail : '')),
    el('div', { class: 'line' }, '钥匙：' + key + (a.keyStorageNote ? '（' + a.keyStorageNote + '）' : '')),
    a.entryNotes ? el('div', { class: 'line' }, '入户：' + a.entryNotes) : null,
    el('div', { class: 'card-actions' },
      el('button', { class: 'btn small', onclick: () => openAddressDialog(a) }, '编辑'),
      el('button', { class: 'btn small danger', onclick: () => deleteAddress(a) }, '删除')));
}

function openAddressDialog(address) {
  const isNew = !address;
  const a = address || { keyStatus: 'NOT_HANDED_OVER' };
  const doorInput = el('input', {
    type: 'text', name: 'doorCode', autocomplete: 'off',
    placeholder: a.hasDoorCode ? '已设置（为保护隐私不显示）。不改就留空' : '没有就留空',
  });
  const clearDoor = a.hasDoorCode
    ? el('label', { class: 'check' }, el('input', { type: 'checkbox', name: 'clearDoorCode' }), '清除门锁密码')
    : null;

  const form = el('form', { onsubmit: (e) => { e.preventDefault(); saveAddress(form, address); } },
    el('div', { class: 'dialog-head' }, isNew ? '添加地址' : '编辑地址'),
    el('div', { class: 'dialog-body' },
      el('div', { class: 'form-grid' },
        field('标签', textInput('label', a.label, '比如：自己家、爸妈家')),
        field('楼栋 / 门牌补充', textInput('unitDetail', a.unitDetail, '比如：3 号楼 2 单元 1201')),
        field('完整地址', textInput('fullAddress', a.fullAddress, '导航和报告用，比如：上海市浦东新区××路 123 弄'), { required: true, full: true }),
        field('钥匙交接', selectInput('keyStatus', state.meta.keyStatuses, a.keyStatus)),
        field('钥匙存放说明', textInput('keyStorageNote', a.keyStorageNote)),
        field('门锁密码', el('div', null, doorInput, clearDoor), {
          full: true,
          hint: '电脑上只能设置、不能查看。要看密码请在手机上看。',
        }),
        field('入户须知', textArea('entryNotes', a.entryNotes, '小区门禁、停车、电梯、楼层…'), { full: true }),
        field('家中须知', textArea('homeNotes', a.homeNotes, '猫粮猫砂放哪、哪些房间不能进、要不要关窗…'), { full: true }))),
    el('div', { class: 'dialog-foot' },
      el('button', { class: 'btn', type: 'button', onclick: closeDialog }, '取消'),
      el('button', { class: 'btn primary', type: 'submit' }, '保存')));
  showDialog(form);
}

async function saveAddress(form, address) {
  const typed = formValue(form, 'doorCode');
  const clear = form.elements.clearDoorCode && form.elements.clearDoorCode.checked;
  const body = {
    id: address ? address.id : 0,
    clientId: state.selectedId,
    label: formValue(form, 'label'),
    fullAddress: formValue(form, 'fullAddress'),
    unitDetail: formValue(form, 'unitDetail'),
    entryNotes: formValue(form, 'entryNotes'),
    keyStatus: formValue(form, 'keyStatus'),
    keyStorageNote: formValue(form, 'keyStorageNote'),
    // null = 不改；'' = 清除；其他 = 新密码
    doorCode: clear ? '' : (typed ? typed : null),
    homeNotes: formValue(form, 'homeNotes'),
  };
  const result = await run(() => api('POST', '/api/addresses', body));
  if (!result) return;
  closeDialog();
  toast('地址已保存');
  await refresh();
}

async function deleteAddress(a) {
  if (!confirm('删除地址「' + (a.label || a.fullAddress) + '」？')) return;
  const ok = await run(() => api('DELETE', '/api/addresses/' + a.id));
  if (ok === undefined) return;
  toast('已删除');
  await refresh();
}

// ———————————————— 猫咪 ————————————————

function catSection(detail) {
  const list = detail.cats.length === 0
    ? el('div', { class: 'none-yet' }, '还没有猫咪')
    : el('div', { class: 'cards' }, detail.cats.map((c) => catCard(c, detail)));
  return el('section', { class: 'section' },
    el('div', { class: 'section-head' },
      el('h2', null, '猫咪', el('span', { class: 'badge' }, detail.cats.length)),
      el('button', {
        class: 'btn',
        onclick: () => {
          if (detail.addresses.length === 0) { toast('先添加地址，再添加猫咪', true); return; }
          openCatDialog(null);
        },
      }, '＋ 添加猫咪')),
    list);
}

function catCard(cat, detail) {
  const address = detail.addresses.find((a) => a.id === cat.addressId);
  const avatar = cat.photoIds.length > 0
    ? el('img', { class: 'avatar', src: '/api/cat-photos/' + cat.photoIds[0], alt: cat.name })
    : el('div', { class: 'avatar' }, '🐱');
  const tags = cat.personalityTags.map((t) => labelOf(state.meta.personalityTags, t)).join('、');
  const facts = [cat.breed, labelOf(state.meta.genders, cat.gender), cat.ageText,
    cat.isNeutered === true ? '已绝育' : cat.isNeutered === false ? '未绝育' : ''].filter((x) => x && x !== '未知').join(' · ');
  return el('div', { class: 'card' + (cat.isActive ? '' : ' inactive') },
    el('div', { class: 'cat-head' }, avatar,
      el('div', null,
        el('div', { class: 'title' }, cat.name, cat.isActive ? null : el('span', { class: 'badge' }, '已停用'),
          cat.medicineName ? el('span', { class: 'badge warn' }, '要喂药') : null),
        el('div', { class: 'line' }, facts || ' '),
        el('div', { class: 'line' }, '住在：' + (address ? (address.label || address.fullAddress) : '?')))),
    tags || cat.personalityNote ? el('div', { class: 'line' }, '性格：' + [tags, cat.personalityNote].filter(Boolean).join('；')) : null,
    cat.foodType || cat.foodAmount ? el('div', { class: 'line' }, '喂食：' + [cat.foodType, cat.foodAmount, cat.mealsPerDay].filter(Boolean).join('，')) : null,
    el('div', { class: 'card-actions' },
      el('button', { class: 'btn small', onclick: () => openCatDialog(cat) }, '编辑 / 照片'),
      el('button', { class: 'btn small danger', onclick: () => deleteCat(cat) }, '删除')));
}

function openCatDialog(cat) {
  const isNew = !cat;
  const detail = state.detail;
  const c = cat || { gender: 'UNKNOWN', isActive: true, personalityTags: [], isNeutered: null, addressId: detail.addresses[0].id, photoIds: [] };
  const addresses = detail.addresses.map((a) => ({ value: String(a.id), label: (a.label || '地址') + '：' + a.fullAddress }));
  const neutered = [{ value: '', label: '不知道' }, { value: 'true', label: '已绝育' }, { value: 'false', label: '未绝育' }];
  const neuteredValue = c.isNeutered === true ? 'true' : c.isNeutered === false ? 'false' : '';
  const tags = el('div', { class: 'chips' }, state.meta.personalityTags.map((t) =>
    el('label', { class: 'check' }, el('input', { type: 'checkbox', name: 'tag', value: t.value, checked: c.personalityTags.includes(t.value) }), t.label)));

  const photoArea = el('div', { class: 'full' });
  if (!isNew) renderPhotoArea(photoArea, cat.id, c.photoIds);

  const form = el('form', { onsubmit: (e) => { e.preventDefault(); saveCat(form, cat); } },
    el('div', { class: 'dialog-head' }, isNew ? '添加猫咪' : '编辑猫咪：' + cat.name),
    el('div', { class: 'dialog-body' },
      el('div', { class: 'form-grid' },
        field('名字', textInput('name', c.name), { required: true }),
        field('住在哪个地址', selectInput('addressId', addresses, c.addressId), { required: true }),
        field('品种', textInput('breed', c.breed, '比如：英短、橘猫')),
        field('年龄', textInput('ageText', c.ageText, '比如：3 岁')),
        field('性别', selectInput('gender', state.meta.genders, c.gender)),
        field('绝育', selectInput('isNeutered', neutered, neuteredValue)),
        field('花色与认猫特征', textInput('coatAndMarks', c.coatAndMarks, '多只猫长得像时，靠这个分清'), { full: true }),
        field('性格', tags, { full: true }),
        field('性格补充', textInput('personalityNote', c.personalityNote), { full: true }),

        el('div', { class: 'form-subtitle' }, '喂食'),
        field('粮的种类', textInput('foodType', c.foodType)),
        field('每次份量', textInput('foodAmount', c.foodAmount)),
        field('每天几次', textInput('mealsPerDay', c.mealsPerDay)),
        field('罐头 / 冻干', textInput('wetFoodNote', c.wetFoodNote)),

        el('div', { class: 'form-subtitle' }, '喂药（没有就空着）'),
        field('药名', textInput('medicineName', c.medicineName)),
        field('剂量', textInput('medicineDose', c.medicineDose)),
        field('喂法', textInput('medicineMethod', c.medicineMethod)),
        field('时间', textInput('medicineTime', c.medicineTime)),

        el('div', { class: 'form-subtitle' }, '其他'),
        field('常去宠物医院', textInput('vetName', c.vetName)),
        field('医院电话', textInput('vetPhone', c.vetPhone)),
        field('备注', textArea('note', c.note), { full: true }),
        el('div', { class: 'field full' },
          el('label', { class: 'check' }, el('input', { type: 'checkbox', name: 'isActive', checked: c.isActive !== false }),
            '在册（不再服务的猫取消勾选，新建上门单时就不会带出它）')),

        el('div', { class: 'form-subtitle' }, '照片（第一张是头像）'),
        isNew ? el('div', { class: 'full hint' }, '先点「保存」，保存后就能上传照片。') : photoArea)),
    el('div', { class: 'dialog-foot' },
      el('button', { class: 'btn', type: 'button', onclick: closeDialog }, isNew ? '取消' : '关闭'),
      el('button', { class: 'btn primary', type: 'submit' }, '保存')));
  showDialog(form);
}

async function saveCat(form, cat) {
  const neutered = formValue(form, 'isNeutered');
  const tags = Array.from(form.querySelectorAll('input[name=tag]:checked')).map((i) => i.value);
  const body = {
    id: cat ? cat.id : 0,
    clientId: state.selectedId,
    addressId: Number(formValue(form, 'addressId')),
    name: formValue(form, 'name'),
    breed: formValue(form, 'breed'),
    coatAndMarks: formValue(form, 'coatAndMarks'),
    gender: formValue(form, 'gender'),
    ageText: formValue(form, 'ageText'),
    isNeutered: neutered === '' ? null : neutered === 'true',
    personalityTags: tags,
    personalityNote: formValue(form, 'personalityNote'),
    foodType: formValue(form, 'foodType'),
    foodAmount: formValue(form, 'foodAmount'),
    mealsPerDay: formValue(form, 'mealsPerDay'),
    wetFoodNote: formValue(form, 'wetFoodNote'),
    medicineName: formValue(form, 'medicineName'),
    medicineDose: formValue(form, 'medicineDose'),
    medicineMethod: formValue(form, 'medicineMethod'),
    medicineTime: formValue(form, 'medicineTime'),
    vetName: formValue(form, 'vetName'),
    vetPhone: formValue(form, 'vetPhone'),
    note: formValue(form, 'note'),
    isActive: form.elements.isActive.checked,
  };
  const result = await run(() => api('POST', '/api/cats', body));
  if (!result) return;
  await refresh();
  if (cat) {
    closeDialog();
    toast('已保存');
  } else {
    // 新猫：保存后直接打开它的编辑框，方便接着传照片
    const saved = state.detail && state.detail.cats.find((c) => c.id === result.id);
    if (saved) openCatDialog(saved); else closeDialog();
    toast('已添加，现在可以上传照片了');
  }
}

async function deleteCat(cat) {
  if (!confirm('删除猫咪「' + cat.name + '」？照片会一起删除，不能恢复。\n（有上门记录的猫删不掉，可以取消「在册」）')) return;
  const ok = await run(() => api('DELETE', '/api/cats/' + cat.id));
  if (ok === undefined) return;
  toast('已删除');
  await refresh();
}

// —— 猫咪照片 ——

function renderPhotoArea(container, catId, photoIds) {
  const status = el('span', { class: 'hint' });
  const fileInput = el('input', {
    type: 'file', accept: 'image/*', multiple: true, hidden: true,
    onchange: async () => {
      const files = Array.from(fileInput.files);
      fileInput.value = '';
      for (let i = 0; i < files.length; i++) {
        status.textContent = '正在上传 ' + (i + 1) + ' / ' + files.length + '…';
        await run(() => api('POST', '/api/cats/' + catId + '/photos', files[i], true));
      }
      status.textContent = '';
      await reloadPhotos(container, catId);
    },
  });

  const photos = el('div', { class: 'photos' }, photoIds.map((id, index) =>
    el('div', { class: 'photo' },
      el('img', { src: '/api/cat-photos/' + id, alt: '' }),
      index === 0 ? el('span', { class: 'tag' }, '头像') : null,
      el('div', { class: 'photo-actions' },
        index === 0 ? null : el('button', {
          class: 'btn', type: 'button',
          onclick: async () => {
            const ok = await run(() => api('POST', '/api/cat-photos/' + id + '/primary'));
            if (ok !== undefined) await reloadPhotos(container, catId);
          },
        }, '设为头像'),
        el('button', {
          class: 'btn danger', type: 'button',
          onclick: async () => {
            if (!confirm('删除这张照片？')) return;
            const ok = await run(() => api('DELETE', '/api/cat-photos/' + id));
            if (ok !== undefined) await reloadPhotos(container, catId);
          },
        }, '删除')))));

  container.replaceChildren(
    photoIds.length === 0 ? el('div', { class: 'hint' }, '还没有照片') : photos,
    el('div', { class: 'actions' },
      el('button', { class: 'btn', type: 'button', onclick: () => fileInput.click() }, '＋ 上传照片（可多选）'),
      status, fileInput));
}

/** 照片变了：只刷新照片区（弹窗里正在填的其他内容不受影响），背后的卡片也刷新 */
async function reloadPhotos(container, catId) {
  await refresh();
  const cat = state.detail && state.detail.cats.find((c) => c.id === catId);
  renderPhotoArea(container, catId, cat ? cat.photoIds : []);
}

// ———————————————— 弹窗 ————————————————

function showDialog(content) {
  const dialog = $('#dialog');
  dialog.replaceChildren(content);
  if (!dialog.open) dialog.showModal();
}

function closeDialog() {
  const dialog = $('#dialog');
  if (dialog.open) dialog.close();
}

// ———————————————— 启动 ————————————————

async function start() {
  const meta = await run(() => api('GET', '/api/meta'));
  if (!meta) {
    $('#main').replaceChildren(el('div', { class: 'empty' }, '连不上手机。请确认手机上「电脑管理」已开启，然后刷新这个页面。'));
    return false;
  }
  state.meta = meta;

  let searchTimer = null;
  $('#search').addEventListener('input', () => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(loadClients, 300);
  });
  $('#showArchived').addEventListener('change', loadClients);
  $('#newClient').addEventListener('click', () => {
    state.creating = true;
    state.selectedId = null;
    state.detail = null;
    renderList();
    renderMain();
  });

  await loadClients();
  return true;
}

/** visits.js 等它：手机连上、选项拿到了再画月历 */
const ready = start();
