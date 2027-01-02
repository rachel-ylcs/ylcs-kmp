'use strict';

// =====================================================================
// MODULES VIEW
// =====================================================================
function moduleClosureCount(m) {
  if (m.inferred && !Object.keys(m.platforms || {}).length) return (m.inferred.libs || []).length;
  const s = new Set();
  for (const p of Object.values(m.platforms || {})) for (const l of p.libs) s.add(l);
  return s.size;
}
function moduleMatchesQuery(m) {
  const q = (state.moduleQuery || '').trim().toLowerCase();
  if (q && !m.path.toLowerCase().includes(q)) return false;
  if (state.moduleGroup === 'tooling') return !!m.tooling;
  if (state.moduleGroup === 'base') return !m.tooling && m.path.startsWith(':ylcs-module');
  if (state.moduleGroup === 'app') return !m.tooling && m.path.startsWith(':ylcs-app');
  return true;
}
function renderModulesView() {
  const view = $('#view');
  view.innerHTML = `<div class="split">
    <aside class="panel list-panel">
      <div class="list-head">
        <input id="mod-search" class="search-input" placeholder="搜索模块路径，如 core / compose:ui" value="${esc(state.moduleQuery)}" autocomplete="off">
        <div class="list-tabs" id="mod-groups">
          ${[['all', '全部'], ['base', '基础库'], ['app', '应用'], ['tooling', '工具']].map(([g, label]) => `<button class="mini-tab ${state.moduleGroup === g ? 'active' : ''}" data-mgroup="${g}">${label}</button>`).join('')}
        </div>
      </div>
      <div class="list-body" id="module-list"></div>
    </aside>
    <section class="detail-panel" id="module-detail"></section>
  </div>`;
  $('#mod-search').addEventListener('input', e => {
    state.moduleQuery = e.target.value;
    renderModuleList();
  });
  $('#mod-groups').addEventListener('click', e => {
    const b = e.target.closest('[data-mgroup]');
    if (!b) return;
    state.moduleGroup = b.dataset.mgroup;
    $$('#mod-groups .mini-tab').forEach(x => x.classList.toggle('active', x.dataset.mgroup === state.moduleGroup));
    renderModuleList();
  });
  renderModuleList();
  renderModuleDetail();
}

function renderModuleList() {
  const list = $('#module-list');
  if (!list) return;
  const mods = Object.values(MODULES).filter(moduleMatchesQuery);
  const sections = [
    ['基础库 · ylcs-module', mods.filter(m => !m.tooling && m.path.startsWith(':ylcs-module'))],
    ['应用 · ylcs-app', mods.filter(m => !m.tooling && m.path.startsWith(':ylcs-app'))],
    ['工具模块', mods.filter(m => m.tooling)]
  ];
  let html = '';
  for (const [title, arr] of sections) {
    if (!arr.length) continue;
    arr.sort((a, b) => a.path.localeCompare(b.path));
    html += `<div class="list-sec"><span>${title}</span><span>${arr.length}</span></div>`;
    for (const m of arr) {
      const glyph = m.hasCompose ? 'C' : (m.path.startsWith(':ylcs-app') ? 'A' : (m.tooling ? 'T' : 'L'));
      const noPlat = !Object.keys(m.platforms || {}).length;
      const sub = m.path.replace(/^:/, '');
      html += `<button class="row-item ${m.path === state.modulePath ? 'active' : ''}" data-module="${esc(m.path)}">
        <span class="glyph">${glyph}</span>
        <span class="row-main">
          <span class="row-title">${esc(m.name)}${noPlat && (m.declared || []).length ? ' <span class="badge warn" style="padding:0 4px;font-size:9px">推导</span>' : ''}</span>
          <span class="row-sub">${esc(sub)}</span>
        </span>
        <span class="row-meta"><span class="row-count">${moduleClosureCount(m)} 库</span></span>
      </button>`;
    }
  }
  if (!html) html = '<div class="muted small" style="padding:16px">没有匹配的模块</div>';
  list.innerHTML = html;
}

function getModuleDep(path, plat) {
  const m = MODULES[path];
  if (m.inferred && !Object.keys(m.platforms || {}).length) {
    return {
      inferred: true,
      usedPlat: 'all',
      avail: [],
      libs: new Set(m.inferred.libs || []),
      directLibs: new Set(m.inferred.directLibs || []),
      directProjects: new Set((m.inferred.directProjects || []).map(x => x.replace(/^project:/, ''))),
      projects: new Set((m.inferred.projects || []).map(x => x.replace(/^project:/, ''))),
      implicitDirect: new Set()
    };
  }
  const avail = PLAT_ORDER.filter(p => m.platforms && m.platforms[p]);
  let usedPlat = 'all';
  if (plat && plat !== 'all' && m.platforms && m.platforms[plat]) usedPlat = plat;
  const plats = usedPlat === 'all' ? avail : [usedPlat];
  const libs = new Set(), directLibs = new Set(), directProjects = new Set(), projects = new Set(), implicitDirect = new Set();
  for (const p of plats) {
    const d = m.platforms[p];
    if (!d) continue;
    d.libs.forEach(x => libs.add(x));
    d.directLibs.forEach(x => directLibs.add(x));
    d.directProjects.forEach(x => directProjects.add(x.replace(/^project:/, '')));
    d.projects.forEach(x => projects.add(x.replace(/^project:/, '')));
    d.implicitDirect.forEach(x => implicitDirect.add(x));
  }
  return { inferred: false, usedPlat, avail, libs, directLibs, directProjects, projects, implicitDirect };
}

function renderModuleDetail() {
  const box = $('#module-detail');
  if (!box) return;
  const path = state.modulePath;
  const m = MODULES[path];
  if (!m) { box.innerHTML = '<div class="panel panel-pad muted">请选择左侧模块</div>'; return; }
  const avail = PLAT_ORDER.filter(p => m.platforms && m.platforms[p]);
  let cur;
  if (state.modulePlat === 'auto') cur = (state.platform !== 'all' && avail.includes(state.platform)) ? state.platform : 'all';
  else cur = state.modulePlat;
  if (cur !== 'all' && !avail.includes(cur)) cur = 'all';
  const dep = getModuleDep(path, cur);
  if (dep.inferred) cur = 'all';

  const libsArr = Array.from(dep.libs);
  const directArr = Array.from(dep.directLibs);
  const transitiveArr = libsArr.filter(x => !dep.directLibs.has(x));
  const directProjArr = Array.from(dep.directProjects).filter(x => MODULES[x]);
  const allProjArr = Array.from(dep.projects).filter(x => x !== path && MODULES[x] !== undefined).sort();
  const transProjArr = allProjArr.filter(x => !dep.directProjects.has(x));

  const catCounts = {};
  for (const lid of libsArr) { const c = LIBS[lid] ? LIBS[lid].category : 'thirdparty'; catCounts[c] = (catCounts[c] || 0) + 1; }
  const implicitTrans = transitiveArr.filter(lid => LIBS[lid] && LIBS[lid].implicit && LIBS[lid].usedCount > 0).length;

  // declared grouped by source set
  const ssOrder = ['commonMain', 'androidMain', 'desktopMain', 'jvmMain', 'webMain', 'skikoMain', 'nativeDesktopMain', 'windowsMain', 'harmonyMain', 'iosMain', 'appleMain', 'main'];
  const bySs = {};
  for (const e of m.declared || []) (bySs[e.sourceSet] || (bySs[e.sourceSet] = [])).push(e);
  const ssNames = Object.keys(bySs).sort((a, b) => {
    const ia = ssOrder.indexOf(a), ib = ssOrder.indexOf(b);
    return (ia < 0 ? 99 : ia) - (ib < 0 ? 99 : ib) || a.localeCompare(b);
  });
  const declaredHtml = ssNames.length ? ssNames.map(ss => {
    const entries = bySs[ss];
    const isHostUnresolved = !avail.length && ['harmonyMain', 'iosMain', 'appleMain'].includes(ss);
    const items = entries.map(e => {
      if (e.kind === 'lib') {
        const l = LIBS[e.id];
        return `<div class="decl-item">
          <span class="decl-kind">库</span>
          <button class="decl-alias" data-lib="${esc(e.id)}">${esc(e.alias)}</button>
          <button class="decl-coord" data-lib="${esc(e.id)}">${esc(e.coord || (l ? coordOf(l) : e.id))}</button>
          <span class="badge ${e.scope}">${esc(e.scope)}</span>
          ${l && !l.resolved ? '<span class="badge warn">宿主未解析</span>' : ''}
        </div>`;
      }
      if (e.kind === 'project') {
        const p = e.id.replace(/^project:/, '');
        return `<div class="decl-item">
          <span class="decl-kind proj">项目</span>
          <button class="decl-coord" data-module="${esc(p)}" data-module-plat="auto">${esc(p)}</button>
          <span class="badge ${e.scope}">${esc(e.scope)}</span>
        </div>`;
      }
      return `<div class="decl-item"><span class="decl-kind">npm</span><span class="decl-coord">${esc(e.raw || '')}</span><span class="badge ${e.scope}">${esc(e.scope)}</span></div>`;
    }).join('');
    return `<div class="ss-block">
      <div class="ss-head"><span class="ss-name">${esc(ss)}</span><span class="ss-note">${entries.length} 项${isHostUnresolved ? ' · 宿主未解析' : ''}${eScopeNote(entries)}</span></div>
      ${items}
    </div>`;
  }).join('') : `<div class="note-box">该模块没有任何构建脚本声明（依赖可能完全来自插件/工具链注入，或本身无外部依赖）。</div>`;

  const platformTabs = avail.length ? `<div class="pill-tabs" id="module-plat-tabs">
    <button class="pill-tab ${cur === 'all' ? 'active' : ''}" data-mplat="all">全部平台${state.platform !== 'all' && avail.includes(state.platform) ? '（跟随筛选）' : ''}</button>
    ${avail.map(p => `<button class="pill-tab ${cur === p ? 'active' : ''}" data-mplat="${p}">${PLAT_LABEL[p]}</button>`).join('')}
  </div>` : '';

  const configNote = dep.inferred ? '' : (() => {
    const plats = cur === 'all' ? avail : [cur];
    const cfgs = [];
    for (const p of plats) cfgs.push(...(m.platforms[p].configs || []));
    return `<span class="tiny faint mono">configs: ${esc([...new Set(cfgs)].join(', '))}</span>`;
  })();

  const directLibsHtml = directArr.length ? directArr.sort((a, b) => catIdx(LIBS[a].category) - catIdx(LIBS[b].category) || LIBS[a].name.localeCompare(LIBS[b].name)).map(lid => libChip(lid, { direct: true, implicit: dep.implicitDirect.has(lid), titleSuffix: dep.implicitDirect.has(lid) ? '插件/工具链注入' : '构建脚本声明' })).join('') : '<span class="muted small">无直接外部库依赖</span>';

  const directProjHtml = directProjArr.length ? directProjArr.sort().map(p => moduleChip(p)).join('') : '<span class="muted small">无直接项目依赖</span>';

  // transitive grouped
  const groups = {};
  for (const lid of transitiveArr) { const c = (LIBS[lid] || { category: 'thirdparty' }).category; (groups[c] || (groups[c] = [])).push(lid); }
  const transHtml = CAT_ORDER.filter(c => groups[c] && groups[c].length).map(c => {
    const arr = groups[c].sort((a, b) => LIBS[a].name.localeCompare(LIBS[b].name));
    return `<div class="cat-group">
      <div class="cat-group-head"><span class="dot" style="background:${CAT_CSS[c]}"></span><span>${CAT_LABEL[c]}</span><span class="cnt">${arr.length}</span><span class="line"></span></div>
      <div class="chip-row">${arr.map(lid => libChip(lid, { titleSuffix: '传递依赖' })).join('')}</div>
    </div>`;
  }).join('') || '<span class="muted small">没有传递外部库依赖</span>';

  const transProjHtml = transProjArr.length ? transProjArr.map(p => moduleChip(p, { plat: 'all' })).join('') : '<span class="muted small">没有传递项目依赖</span>';

  const inferredBanner = dep.inferred ? `<div class="note-box warn">
    <div class="nb-title">宿主未解析：以下为推导结果</div>
    该模块在当前构建没有可解析的编译配置（未启用对应平台目标或属于纯工具脚本）。依赖来自其构建脚本声明，并合并所依赖模块的全部已解析平台闭包，仅供定位参考，不代表对应平台的精确依赖集合。
  </div>` : '';

  const globalMismatch = (!dep.inferred && state.platform !== 'all' && !avail.includes(state.platform)) ? `<div class="note-box warn" style="margin-top:10px">当前全局平台筛选为 <b>${PLAT_LABEL[state.platform]}</b>，但该模块未解析该平台，下面显示其已解析平台的结果。</div>` : '';

  box.innerHTML = `
    <div class="detail-head">
      <div class="detail-title-row">
        <div style="min-width:0;flex:1">
          <div class="detail-title mono">${esc(m.path)}</div>
          <div class="detail-sub">
            <span>${esc(m.segments.slice(0, -1).join(' / '))}</span>
            ${m.hasCompose ? '<span class="badge info">Compose</span>' : ''}
            ${m.tooling ? '<span class="badge gray">工具模块</span>' : ''}
            ${avail.length ? avail.map(p => `<span class="badge">${PLAT_LABEL[p]}</span>`).join('') : ''}
          </div>
        </div>
        <button class="btn" data-graph-module="${esc(path)}">在图谱中查看</button>
      </div>
      <div class="badge-row">${(m.plugins || []).map(p => `<span class="badge gray">${esc(p)}</span>`).join('')}</div>
      ${inferredBanner ? `<div style="margin-top:12px">${inferredBanner}</div>` : ''}
      ${globalMismatch}
    </div>

    <div class="kpi-row">
      <div class="mini-kpi"><div class="mk-label">构建脚本声明</div><div class="mk-value">${(m.declared || []).length}<small>项</small></div></div>
      <div class="mini-kpi info"><div class="mk-label">直接外部库</div><div class="mk-value">${directArr.length}<small>个</small></div></div>
      <div class="mini-kpi"><div class="mk-label">${dep.inferred ? '推导闭包' : '传递外部库'}</div><div class="mk-value">${dep.inferred ? libsArr.length : transitiveArr.length}<small>个</small></div></div>
      <div class="mini-kpi"><div class="mk-label">直接项目依赖</div><div class="mk-value">${directProjArr.length}<small>个</small></div></div>
      <div class="mini-kpi warn"><div class="mk-label">插件/工具链注入</div><div class="mk-value">${dep.implicitDirect.size}<small>个</small></div></div>
    </div>

    <div class="card card-pad">
      <div class="card-title">依赖构成 <span class="num">${libsArr.length} 个外部库 · ${allProjArr.length} 个项目模块</span></div>
      ${catStackHtml(catCounts, libsArr.length)}
      ${libsArr.length ? `<div class="cat-legend">${CAT_ORDER.filter(c => catCounts[c]).map(c => `<span class="cl"><span class="dot" style="background:${CAT_CSS[c]}"></span>${CAT_LABEL[c]} ${catCounts[c]}</span>`).join('')}</div>` : ''}
    </div>

    <div class="section">
      <div class="section-head">
        <div class="section-title"><span class="idx">1</span>构建脚本声明</div>
        <div class="section-desc">sourceSet 维度 · api / implementation · 不含 test 源集</div>
      </div>
      <div class="card card-pad">${declaredHtml}</div>
    </div>

    <div class="section">
      <div class="section-head">
        <div class="section-title"><span class="idx">2</span>${dep.inferred ? '推导的直接依赖' : '解析后的直接依赖'}</div>
        ${platformTabs}
        <div class="spacer"></div>
        ${configNote}
      </div>
      <div class="card card-pad">
        ${dep.inferred ? `<div class="note-box info" style="margin-bottom:10px">以下直接依赖来自构建脚本声明（宿主未解析，故不区分平台配置）。</div>` : ''}
        <div class="small muted" style="margin-bottom:6px">直接外部库 <span class="badge info">${directArr.length}</span>${dep.implicitDirect.size ? ` · 其中 <b>${dep.implicitDirect.size}</b> 个由插件/工具链注入（虚线边框，构建脚本未声明）` : ''}</div>
        <div class="chip-row">${directLibsHtml}</div>
        <div class="small muted" style="margin:12px 0 6px">直接项目模块 <span class="badge info">${directProjArr.length}</span></div>
        <div class="chip-row">${directProjHtml}</div>
      </div>
    </div>

    <div class="section">
      <div class="section-head">
        <div class="section-title"><span class="idx">3</span>${dep.inferred ? '推导的传递依赖' : '传递依赖（间接引入）'}</div>
        <div class="section-desc">共 ${transitiveArr.length} 个外部库${!dep.inferred && implicitTrans ? ` · ${implicitTrans} 个从未被任何构建脚本声明` : ''}</div>
      </div>
      <div class="card card-pad">
        ${transHtml}
      </div>
    </div>

    <div class="section">
      <div class="section-head">
        <div class="section-title"><span class="idx">4</span>${dep.inferred ? '推导的项目依赖' : '传递项目模块'}</div>
        <div class="section-desc">共 ${transProjArr.length} 个（不含直接依赖）</div>
      </div>
      <div class="card card-pad">
        <div class="chip-row">${transProjHtml}</div>
      </div>
    </div>
  `;

}
function eScopeNote(entries) {
  const scopes = new Set(entries.map(e => e.scope));
  return scopes.size ? ' · ' + Array.from(scopes).join(' + ') : '';
}

// =====================================================================
// LIBRARIES VIEW
// =====================================================================
function filteredLibs() {
  const q = (state.libQuery || '').trim().toLowerCase();
  let arr = Object.values(LIBS).filter(l => {
    if (state.libCategory !== 'all' && l.category !== state.libCategory) return false;
    if (q) {
      const hay = (coordOf(l) + ' ' + l.name + ' ' + l.group + ' ' + (l.aliases || []).join(' ')).toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });
  const catSort = (a, b) => catIdx(a.category) - catIdx(b.category) || a.group.localeCompare(b.group) || a.name.localeCompare(b.name);
  if (state.libSort === 'used') arr.sort((a, b) => b.usedCount - a.usedCount || (b.implicit ? 1 : 0) - (a.implicit ? 1 : 0) || a.name.localeCompare(b.name));
  else if (state.libSort === 'residual') arr.sort((a, b) => b.residualCount - a.residualCount || b.usedCount - a.usedCount || a.name.localeCompare(b.name));
  else if (state.libSort === 'implicit') arr.sort((a, b) => (b.implicit ? 1 : 0) - (a.implicit ? 1 : 0) || b.usedCount - a.usedCount || a.name.localeCompare(b.name));
  else arr.sort(catSort);
  return arr;
}

function renderLibrariesView() {
  const view = $('#view');
  const cats = CAT_ORDER.map(c => ({ id: c, n: Object.values(LIBS).filter(l => l.category === c).length }));
  view.innerHTML = `<div class="split">
    <aside class="panel list-panel">
      <div class="list-head">
        <input id="lib-search" class="search-input" placeholder="搜索库名 / group / 别名…" value="${esc(state.libQuery)}" autocomplete="off">
        <div class="list-tabs" id="lib-cats">
          <button class="mini-tab ${state.libCategory === 'all' ? 'active' : ''}" data-lcat="all">全部 ${Object.keys(LIBS).length}</button>
          ${cats.map(c => `<button class="mini-tab ${state.libCategory === c.id ? 'active' : ''}" data-lcat="${c.id}"><span class="dot" style="background:${CAT_CSS[c.id]};margin-right:4px"></span>${CAT_LABEL[c.id]} ${c.n}</button>`).join('')}
        </div>
        <div style="display:flex;align-items:center;gap:6px">
          <span class="tiny muted">排序</span>
          <select id="lib-sort" class="select" style="flex:1;padding:4px 7px;font-size:11px">
            <option value="used" ${state.libSort === 'used' ? 'selected' : ''}>使用模块数</option>
            <option value="residual" ${state.libSort === 'residual' ? 'selected' : ''}>移除后间接残留</option>
            <option value="implicit" ${state.libSort === 'implicit' ? 'selected' : ''}>隐式 / 未声明优先</option>
            <option value="name" ${state.libSort === 'name' ? 'selected' : ''}>类别 + 名称</option>
          </select>
        </div>
      </div>
      <div class="list-body" id="lib-list"></div>
    </aside>
    <section class="detail-panel" id="lib-detail"></section>
  </div>`;
  $('#lib-search').addEventListener('input', e => { state.libQuery = e.target.value; renderLibList(); });
  $('#lib-cats').addEventListener('click', e => {
    const b = e.target.closest('[data-lcat]');
    if (!b) return;
    state.libCategory = b.dataset.lcat;
    $$('#lib-cats .mini-tab').forEach(x => x.classList.toggle('active', x.dataset.lcat === state.libCategory));
    renderLibList();
  });
  $('#lib-sort').addEventListener('change', e => { state.libSort = e.target.value; renderLibList(); });
  renderLibList();
  renderLibDetail();
}

function libGlyph(l) {
  if (l.category === 'kotlinx') return 'Kx';
  if (l.category === 'kotlin') return 'St';
  if (l.category === 'androidx') return 'Ax';
  if (l.category === 'compose') return 'Cp';
  if (l.category === 'ktor') return 'Kt';
  if (l.category === 'native-compose') return 'NC';
  if (l.category === 'jetbrains-other') return 'JB';
  return '3P';
}

function renderLibList() {
  const list = $('#lib-list');
  if (!list) return;
  const arr = filteredLibs();
  list.innerHTML = arr.map(l => {
    const tags = [];
    if (l.implicit && l.usedCount > 0) tags.push('<span class="badge implicit" style="padding:0 4px;font-size:9px">隐式</span>');
    if (l.residualCount > 0) tags.push(`<span class="badge ${l.residualCount >= 50 ? 'bad' : 'warn'}" style="padding:0 4px;font-size:9px">残留 ${l.residualCount}</span>`);
    return `<button class="row-item ${l.id === state.libraryId ? 'active' : ''}" data-lib="${esc(l.id)}" title="${esc(coordOf(l))}">
      <span class="glyph" style="color:${CAT_CSS[l.category]};border-color:${CAT_CSS[l.category]}55">${libGlyph(l)}</span>
      <span class="row-main">
        <span class="row-title">${esc(l.name)}${l.version ? ` <span class="ver" style="font-family:var(--mono);font-size:9.5px;color:var(--faint)">${esc(l.version)}</span>` : ''}</span>
        <span class="row-sub">${esc(l.group)}</span>
      </span>
      <span class="row-meta"><span class="row-count">${l.usedCount} 模块</span><span style="display:flex;gap:3px">${tags.join('')}</span></span>
    </button>`;
  }).join('') || '<div class="muted small" style="padding:16px">没有匹配的库</div>';
}

function moduleChipList(list, emptyText) {
  if (!list || !list.length) return `<span class="muted small">${emptyText}</span>`;
  return list.map(u => moduleChip(u.module, { plats: u.plats || [] })).join('');
}

function renderLibDetail() {
  const box = $('#lib-detail');
  if (!box) return;
  const l = LIBS[state.libraryId];
  if (!l) { box.innerHTML = '<div class="panel panel-pad muted">请选择左侧库</div>'; return; }
  const lid = l.id;
  const used = libUsedFiltered(lid);
  const residualAll = libResidualFiltered(lid);
  const usedSet = new Set(used.map(x => x.module));
  const residual = residualAll.filter(x => usedSet.has(x.module));
  const residualSet = new Set(residual.map(x => x.module));
  const freed = used.filter(x => !residualSet.has(x.module));
  const directRoot = libDirectFiltered(lid);
  const implicitDirect = libImplicitFiltered(lid);
  const declaredMods = Array.from(new Set((l.declaredBy || []).map(x => x.module)));
  const declaredCount = declaredMods.length;

  const carriers = (l.carriers || []).map(c => {
    let count = c.count;
    if (state.platform !== 'all') {
      const idx = libUsedIndex[lid] || {};
      count = (c.modules || []).filter(m => (idx[m] || []).includes(state.platform)).length;
    }
    return { parent: c.parent, count };
  }).filter(c => c.count > 0).sort((a, b) => b.count - a.count);
  const maxCarrier = Math.max(1, ...carriers.map(c => c.count));

  const children = libChildren(lid).filter(x => x !== lid && LIBS[x]).sort((a, b) => catIdx(LIBS[a].category) - catIdx(LIBS[b].category) || LIBS[a].name.localeCompare(LIBS[b].name));

  const platBadges = PLAT_ORDER.filter(p => l.platforms && l.platforms.includes(p)).map(p => `<span class="badge">${PLAT_LABEL[p]}</span>`).join('');

  // verdict
  let verdict;
  if (used.length === 0) {
    verdict = `<div class="note-box"><div class="nb-title">当前筛选下无模块依赖</div>该库在所选平台/全部平台下没有解析到使用方${l.resolved ? '' : '；它只在构建脚本中被声明于宿主未解析的平台源集'}。</div>`;
  } else if (residual.length === 0) {
    verdict = `<div class="note-box good"><div class="nb-title">可控移除</div>当前筛选下，删除所有构建脚本中的直接声明后，<b>没有任何外部库会再把它带回来</b>；${used.length} 个使用模块将不再依赖它。</div>`;
  } else {
    const topC = carriers.slice(0, 3).map(c => `<span class="mono">${esc(libFullDisplay(c.parent))}</span>`).join('、');
    verdict = `<div class="note-box warn"><div class="nb-title">移除受阻：仍有库在间接引入它</div>即使从所有构建脚本中删除对它的直接声明，当前筛选下仍有 <b>${residual.length}</b> / ${used.length} 个模块会经由 ${carriers.length} 个外部库继续拿到它（${topC}）。要彻底去掉它，必须同时替换或裁剪这些上游库。</div>`;
  }

  const impactBar = used.length ? `<div class="impact-bar"><div class="seg-res" style="width:${pct(residual.length, used.length)}%"></div><div class="seg-free" style="width:${pct(freed.length, used.length)}%"></div></div>
    <div class="impact-legend">
      <span class="il"><i class="sq" style="background:var(--bad)"></i>仍被间接引入 <b class="mono">${residual.length}</b></span>
      <span class="il"><i class="sq" style="background:var(--good)"></i>可随之移除 <b class="mono">${freed.length}</b></span>
      <span class="il">使用该库的模块合计 <b class="mono">${used.length}</b>${state.platform === 'all' ? '（模块级去重，跨平台合并）' : '（' + PLAT_LABEL[state.platform] + '）'}</span>
    </div>` : '';

  const carrierRows = carriers.length ? carriers.map(c => {
    const p = LIBS[c.parent];
    return `<div class="carrier-row" data-lib="${esc(c.parent)}" title="${esc(libFullDisplay(c.parent))}">
      <div class="cr-main">
        <div class="cr-name">${esc(libFullDisplay(c.parent))}</div>
        <div class="cr-sub">${p ? CAT_LABEL[p.category] + ' · v' + esc(p.version || '?') : ''}</div>
      </div>
      <div class="carrier-bar"><i style="width:${Math.round(c.count / maxCarrier * 100)}%"></i></div>
      <div class="cr-count">${c.count} 模块</div>
    </div>`;
  }).join('') : `<div class="note-box good">当前筛选下没有外部库依赖它。</div>`;

  const declTable = (l.declaredBy || []).length ? `<div style="overflow:auto"><table class="table">
      <thead><tr><th>模块</th><th>sourceSet</th><th>范围</th><th>版本目录别名</th></tr></thead>
      <tbody>${l.declaredBy.map(e => `<tr>
        <td><button class="decl-coord" data-module="${esc(e.module)}" data-module-plat="auto">${esc(e.module)}</button></td>
        <td><span class="mono">${esc(e.sourceSet)}</span></td>
        <td><span class="badge ${e.scope}">${esc(e.scope)}</span></td>
        <td><span class="mono">${esc(e.alias)}</span></td>
      </tr>`).join('')}</tbody>
    </table></div>` : `<div class="note-box info"><div class="nb-title">没有任何构建脚本直接声明此库</div>它完全由其它外部库传递带入，或由构建插件/工具链注入。</div>`;

  const implicitDirectHtml = implicitDirect.length ? `<details class="collapse" ${implicitDirect.length <= 12 ? 'open' : ''}>
      <summary>由插件 / 工具链注入为直接根依赖的模块（${implicitDirect.length}）</summary>
      <div class="collapse-body"><div class="chip-cloud">${moduleChipList(implicitDirect, '无')}</div></div>
    </details>` : '';

  const hp = l.harmonyPorts || [];
  const harmonyNote = hp.length ? `<div class="note-box info" style="margin-top:8px"><b>Harmony 适配工程：</b>${hp.map(p => `<span class="mono">${esc(p)}</span>`).join('、')}（在 Harmony 独立工作区中以本地源码工程参与解析，替代同坐标的 Maven 依赖）</div>` : '';
  const artifactsHtml = l.category === 'native-compose'
    ? `<div class="note-box info">这是 Native Compose 工作区的本地源码模块在 Native 解析图中的 project 组件（如 <span class="mono">:${esc(l.name)}</span>），不是 Maven 坐标；仅在 Native Compose 桌面平台（Win / Linux / macOS）解析结果里出现。</div>`
    : (l.artifacts && l.artifacts.length ? `<div class="chip-row">${l.artifacts.map(a => `<span class="chip static mono">${esc(a)}</span>`).join('')}</div>${harmonyNote}`
      : (hp.length ? `<div class="note-box info">该逻辑库在 Harmony 端通过本地适配工程 ${hp.map(p => `<span class="mono">${esc(p)}</span>`).join('、')} 解析；其余已解析平台没有对应的 Maven 制品记录。</div>`
        : `<div class="muted small">${l.resolved ? '无制品信息' : '宿主未解析该库，没有落下平台制品。'}</div>`));

  const childrenHtml = children.length ? `<div class="chip-row">${children.map(c => libChip(c, { titleSuffix: '被本库依赖' })).join('')}</div>` : `<span class="muted small">没有解析到对其它逻辑库的依赖（叶子库，或仅含平台实现代码）。</span>`;

  const graphFocal = lid;

  box.innerHTML = `
    <div class="detail-head">
      <div class="detail-title-row">
        <div style="min-width:0;flex:1">
          <div class="detail-title mono">${esc(l.group)}:${esc(l.name)}</div>
          <div class="detail-sub">
            <span>${dot(l)} ${CAT_LABEL[l.category] || l.category}${l.sub && l.sub !== l.category ? ' / ' + esc(l.sub) : ''}</span>
            <span>·</span><span>${(l.aliases || []).length ? '目录别名 ' + (l.aliases || []).map(a => `<span class="mono">${esc(a)}</span>`).join(', ') : '未在构建脚本中直接引用'}</span>
          </div>
        </div>
        <div style="display:flex;gap:6px;flex-wrap:wrap">
          <button class="btn" data-graph-lib="${esc(graphFocal)}">在图谱中查看</button>
        </div>
      </div>
      <div class="badge-row">
        ${l.version ? `<span class="badge info">v${esc(l.version)}</span>` : ''}
        ${(l.versions || []).length > 1 ? `<span class="badge warn">多版本解析：${(l.versions || []).map(esc).join(' / ')}</span>` : ''}
        ${l.implicit ? '<span class="badge implicit">隐式（无构建脚本声明）</span>' : `<span class="badge good">已显式声明 · ${declaredCount} 模块</span>`}
        ${l.residualCount > 0 ? '<span class="badge bad">移除声明后仍被间接引入</span>' : '<span class="badge good">可直接解耦</span>'}
        ${l.resolved ? '' : '<span class="badge warn">宿主未解析</span>'}
        ${(l.harmonyPorts || []).length ? `<span class="badge info" title="Harmony 独立工作区中以本地适配工程解析">Harmony 适配 ${(l.harmonyPorts || []).map(esc).join(', ')}</span>` : ''}
        ${platBadges}
      </div>
    </div>

    <div class="kpi-row">
      <div class="mini-kpi info"><div class="mk-label">使用模块（当前筛选）</div><div class="mk-value">${used.length}<small>${state.platform === 'all' ? '全平台' : PLAT_SHORT[state.platform]}</small></div></div>
      <div class="mini-kpi"><div class="mk-label">构建脚本直接声明</div><div class="mk-value">${declaredCount}<small>模块</small></div></div>
      <div class="mini-kpi"><div class="mk-label">隐式直接根</div><div class="mk-value">${implicitDirect.length}<small>模块</small></div></div>
      <div class="mini-kpi ${residual.length ? 'danger' : 'good'}"><div class="mk-label">移除后仍被间接引入</div><div class="mk-value">${residual.length}<small>模块</small></div></div>
      <div class="mini-kpi warn"><div class="mk-label">仍依赖它的外部库</div><div class="mk-value">${carriers.length}<small>个</small></div></div>
    </div>

    <div class="section">
      <div class="section-head">
        <div class="section-title"><span class="idx">!</span>移除影响模拟</div>
        <div class="section-desc">假设：从所有构建脚本中删除对它的直接声明，其它声明与外部库保持不变</div>
      </div>
      <div class="card card-pad">
        ${verdict}
        ${impactBar ? `<div style="margin-top:12px">${impactBar}</div>` : ''}
        <div style="display:grid;grid-template-columns:1fr;gap:14px;margin-top:14px">
          <div>
            <div class="card-title" style="margin-bottom:8px">仍会把它拉进来的外部库 <span class="num">${carriers.length} 个 · 点击查看上游</span></div>
            ${carrierRows}
          </div>
          <div class="two-sub" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(280px,1fr));gap:14px">
            <div>
              <div class="card-title" style="margin-bottom:8px"><span style="color:var(--bad)">●</span> 仍被间接引入的模块 <span class="num">${residual.length}</span></div>
              <div class="chip-cloud tall">${moduleChipList(residual, '无 — 没有模块会继续被动引入它')}</div>
            </div>
            <div>
              <div class="card-title" style="margin-bottom:8px"><span style="color:var(--good)">●</span> 可随之解除依赖的模块 <span class="num">${freed.length}</span></div>
              <div class="chip-cloud tall">${moduleChipList(freed, '无 — 当前没有模块会因此解除依赖')}</div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="section-head">
        <div class="section-title"><span class="idx">1</span>谁在直接声明它</div>
        <div class="section-desc">构建脚本中的显式声明（含 api / implementation 范围）</div>
      </div>
      <div class="card card-pad">
        ${declTable}
        ${implicitDirectHtml ? `<div style="margin-top:10px">${implicitDirectHtml}</div>` : ''}
      </div>
    </div>

    <div class="section">
      <div class="section-head">
        <div class="section-title"><span class="idx">2</span>它依赖的库</div>
        <div class="section-desc">解析图中该库直接指向的外部库（${state.platform === 'all' ? '全部平台并集' : PLAT_LABEL[state.platform]}）</div>
      </div>
      <div class="card card-pad">${childrenHtml}</div>
    </div>

    <div class="section">
      <div class="section-head">
        <div class="section-title"><span class="idx">3</span>解析到的平台制品</div>
        <div class="section-desc">逻辑库由这些实际 Maven 制品 / Harmony 本地适配工程折叠而来</div>
      </div>
      <div class="card card-pad">${artifactsHtml}</div>
    </div>
  `;

}
