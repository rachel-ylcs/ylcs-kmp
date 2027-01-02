'use strict';

const DATA = window.__DEP_DATA__;
const MODULES = DATA.modules;
const LIBS = DATA.libs;
const PLATFORMS = DATA.meta.platforms;
const PLAT_ORDER = PLATFORMS.map(p => p.id);
const PLAT_LABEL = { android: 'Android', jvm: 'Desktop JVM', js: 'Web JS', wasmJs: 'Web Wasm', win: 'Native Compose · Windows', linux: 'Native Compose · Linux', macos: 'Native Compose · macOS', ios: 'iOS', harmony: 'HarmonyOS' };
const PLAT_SHORT = { android: 'Android', jvm: 'JVM', js: 'JS', wasmJs: 'Wasm', win: 'Win', linux: 'Linux', macos: 'macOS', ios: 'iOS', harmony: 'Harmony' };

const CAT_LABEL = {
  kotlinx: 'KotlinX',
  kotlin: 'Kotlin 标准库',
  androidx: 'AndroidX',
  compose: 'Compose (JB)',
  ktor: 'Ktor',
  'jetbrains-other': 'JetBrains 其他',
  'native-compose': 'Native Compose',
  thirdparty: '第三方'
};
const CAT_CSS = {
  kotlinx: 'var(--cat-kotlinx)',
  kotlin: 'var(--cat-kotlin)',
  androidx: 'var(--cat-androidx)',
  compose: 'var(--cat-compose)',
  ktor: 'var(--cat-ktor)',
  'jetbrains-other': 'var(--cat-jetbrains-other)',
  'native-compose': 'var(--cat-native-compose)',
  thirdparty: 'var(--cat-thirdparty)'
};
const CAT_HEX_DARK = {
  kotlinx: '#f59e0b', kotlin: '#c084fc', androidx: '#34d399', compose: '#38bdf8',
  ktor: '#818cf8', 'jetbrains-other': '#f472b6', 'native-compose': '#2dd4bf', thirdparty: '#94a3b8'
};
const CAT_HEX_LIGHT = {
  kotlinx: '#d97706', kotlin: '#7c3aed', androidx: '#059669', compose: '#0284c7',
  ktor: '#4f46e5', 'jetbrains-other': '#db2777', 'native-compose': '#0d9488', thirdparty: '#64748b'
};
const CAT_ORDER = ['kotlinx', 'kotlin', 'androidx', 'compose', 'ktor', 'jetbrains-other', 'native-compose', 'thirdparty'];

function isLight() { return document.body.classList.contains('light'); }
function catHex(cat) { return (isLight() ? CAT_HEX_LIGHT : CAT_HEX_DARK)[cat] || (isLight() ? '#64748b' : '#94a3b8'); }
function catIdx(cat) { const i = CAT_ORDER.indexOf(cat); return i < 0 ? 99 : i; }

const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));
function esc(s) {
  return String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
function stripScope(s) { return String(s || '').replace(/\(c\)/g, ''); }
function coordOf(l) { return l.group + ':' + l.name; }
function moduleShort(p) { return p.replace(/^:/, '').replace(/^ylcs-module:/, '').replace(/^ylcs-app:/, 'app:'); }
function moduleLeaf(p) { return p.split(':').pop(); }
function libDisplay(lid) { const l = LIBS[lid]; return l ? l.name : lid; }
function libFullDisplay(lid) { const l = LIBS[lid]; return l ? coordOf(l) : lid; }
function pct(a, b) { return b ? Math.round(a / b * 100) : 0; }
function dot(l) { return `<span class="dot" style="background:${CAT_CSS[l.category] || 'var(--cat-thirdparty)'}"></span>`; }
function dotHex(cat, cls = 'dot') { return `<span class="${cls}" style="background:${CAT_HEX_DARK[cat] || '#94a3b8'}"></span>`; }

// ---- state ----
const state = {
  view: 'overview',
  platform: 'all',
  modulePath: ':ylcs-module:core',
  modulePlat: 'auto',
  moduleGroup: 'all',
  moduleQuery: '',
  libraryId: 'lib:org.jetbrains.kotlinx:kotlinx-browser',
  libCategory: 'all',
  libSort: 'used',
  libQuery: '',
  graph: { type: 'library', focal: 'lib:org.jetbrains.kotlinx:kotlinx-browser', depth: 2, selected: null },
  matrix: { category: 'all', query: '', hideNativeCompose: true },
  theme: localStorage.getItem('depmap-theme') || 'dark'
};
if (!MODULES[state.modulePath]) state.modulePath = Object.keys(MODULES)[0];
if (!LIBS[state.libraryId]) state.libraryId = Object.keys(LIBS)[0];

// ---- indexes ----
const libUsedIndex = {};
const libDirectIndex = {};
const libImplicitIndex = {};
const moduleDeclaredLibs = {};
const moduleDeclaredProjects = {};

function addIndex(index, lid, path, plat) {
  const byPath = index[lid] || (index[lid] = {});
  (byPath[path] || (byPath[path] = [])).push(plat);
}
for (const [path, m] of Object.entries(MODULES)) {
  const dLibs = new Set();
  const dProjs = new Set();
  for (const e of m.declared || []) {
    if (e.kind === 'lib') dLibs.add(e.id);
    else if (e.kind === 'project') dProjs.add(e.id.replace(/^project:/, ''));
  }
  moduleDeclaredLibs[path] = dLibs;
  moduleDeclaredProjects[path] = dProjs;
  for (const [plat, p] of Object.entries(m.platforms || {})) {
    for (const lid of p.libs) addIndex(libUsedIndex, lid, path, plat);
    for (const lid of p.directLibs) addIndex(libDirectIndex, lid, path, plat);
    for (const lid of p.implicitDirect) addIndex(libImplicitIndex, lid, path, plat);
  }
}

// residual pairs parsed
for (const l of Object.values(LIBS)) {
  l._residual = (l.residual || []).map(s => {
    const i = s.lastIndexOf('|');
    return { module: s.slice(0, i), plat: s.slice(i + 1) };
  });
}

// platform lib graph indexes
const libChildrenByPlat = {};
const libParentsByPlat = {};
for (const plat of PLAT_ORDER) {
  libChildrenByPlat[plat] = {};
  libParentsByPlat[plat] = {};
  for (const [a, b] of DATA.platformLibEdges[plat] || []) {
    (libChildrenByPlat[plat][a] || (libChildrenByPlat[plat][a] = [])).push(b);
    (libParentsByPlat[plat][b] || (libParentsByPlat[plat][b] = [])).push(a);
  }
}
function libChildren(lid, plat = state.platform) {
  if (plat !== 'all') return (libChildrenByPlat[plat] && libChildrenByPlat[plat][lid]) || [];
  const s = new Set();
  for (const p of PLAT_ORDER) for (const c of (libChildrenByPlat[p] && libChildrenByPlat[p][lid]) || []) s.add(c);
  return Array.from(s);
}
function libParents(lid, plat = state.platform) {
  if (plat !== 'all') return (libParentsByPlat[plat] && libParentsByPlat[plat][lid]) || [];
  const s = new Set();
  for (const p of PLAT_ORDER) for (const c of (libParentsByPlat[p] && libParentsByPlat[p][lid]) || []) s.add(c);
  return Array.from(s);
}

function platMatches(plats) {
  return state.platform === 'all' || plats.includes(state.platform);
}
function libUsedFiltered(lid) {
  const idx = libUsedIndex[lid] || {};
  const out = [];
  for (const [path, plats] of Object.entries(idx)) if (platMatches(plats)) out.push({ module: path, plats });
  return out;
}
function libDirectFiltered(lid) {
  const idx = libDirectIndex[lid] || {};
  const out = [];
  for (const [path, plats] of Object.entries(idx)) if (platMatches(plats)) out.push({ module: path, plats });
  return out;
}
function libImplicitFiltered(lid) {
  const idx = libImplicitIndex[lid] || {};
  const out = [];
  for (const [path, plats] of Object.entries(idx)) if (platMatches(plats)) out.push({ module: path, plats });
  return out;
}
function libResidualFiltered(lid) {
  const map = {};
  for (const r of LIBS[lid]._residual) {
    if (state.platform === 'all' || r.plat === state.platform) (map[r.module] || (map[r.module] = [])).push(r.plat);
  }
  return Object.entries(map).map(([module, plats]) => ({ module, plats }));
}
function declaredModuleCount(lid) {
  const l = typeof lid === 'string' ? LIBS[lid] : lid;
  return new Set(((l && l.declaredBy) || []).map(x => x.module)).size;
}

// ---- routing / chrome ----
const NAV_ITEMS = [
  { id: 'overview', label: '概览与洞察', icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="3" y="3" width="7" height="7" rx="1.6"/><rect x="14" y="3" width="7" height="7" rx="1.6"/><rect x="3" y="14" width="7" height="7" rx="1.6"/><rect x="14" y="14" width="7" height="7" rx="1.6"/></svg>' },
  { id: 'modules', label: '模块依赖', icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M12 2.8 20.5 7v10L12 21.2 3.5 17V7L12 2.8Z"/><path d="M3.5 7 12 11.4 20.5 7M12 11.4v9.8"/></svg>' },
  { id: 'libraries', label: '库与移除影响', icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="m12 3 9 4.8-9 4.8-9-4.8L12 3Z"/><path d="m3 12 9 4.8 9-4.8M3 16.2 12 21l9-4.8"/></svg>' },
  { id: 'graph', label: '依赖图', icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="6" cy="6" r="2.4"/><circle cx="18" cy="8" r="2.4"/><circle cx="12" cy="18" r="2.4"/><path d="m8.2 6.8 7.6 1M7.2 8.1l3.6 7.8M16.8 10.2l-3.6 5.7"/></svg>' },
  { id: 'matrix', label: '依赖矩阵', icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="3" y="3" width="18" height="18" rx="2.5"/><path d="M3 9h18M3 15h18M9 3v18M15 3v18"/></svg>' }
];

function renderChrome() {
  const nav = $('#nav');
  nav.innerHTML = NAV_ITEMS.map(it => `<button class="nav-item ${state.view === it.id ? 'active' : ''}" data-nav="${it.id}">${it.icon}<span>${it.label}</span></button>`).join('');
  const realModules = Object.values(MODULES).filter(m => !m.tooling).length;
  $('#side-foot').innerHTML = `<b>${realModules}</b> 个模块 · <b>${Object.keys(LIBS).length}</b> 个逻辑库<br>宿主可解析 ${Object.values(MODULES).filter(m => Object.keys(m.platforms || {}).length).length} / ${Object.keys(MODULES).length} 个模块<br>Gradle 离线解析 + 构建脚本静态解析`;
  const pf = $('#platform-filter');
  const allBtn = `<button class="plat-btn ${state.platform === 'all' ? 'active' : ''}" data-platform="all"><span class="dot"></span><span>全部平台</span><span class="plat-short">ALL</span></button>`;
  pf.innerHTML = allBtn + PLATFORMS.map(p => `<button class="plat-btn ${state.platform === p.id ? 'active' : ''}" data-platform="${p.id}" title="${esc(p.note || p.label)}"><span class="dot"></span><span>${esc(p.label)}</span><span class="plat-short">${esc(p.short || p.id.toUpperCase())}</span></button>`).join('');
  const cur = PLATFORMS.find(p => p.id === state.platform);
  $('#platform-note').textContent = cur ? `${cur.note}。切换筛选会同步作用于模块、库、图谱和矩阵。` : `合并展示全部 ${PLATFORMS.length} 个已解析平台：Android / Desktop JVM / Web JS / Web Wasm / Native Compose（Win·Linux·macOS）/ iOS / HarmonyOS。`;
  $('#top-meta').textContent = state.platform === 'all' ? '视点：全部平台' : '视点：' + (cur ? cur.label : state.platform);
  // crumbs
  const crumbs = $('#crumbs');
  const map = { overview: '概览与洞察', modules: '模块依赖', libraries: '库与移除影响', graph: '依赖图', matrix: '依赖矩阵' };
  let inner = `<span class="crumb-strong">${map[state.view]}</span>`;
  if (state.view === 'modules') inner += `<span class="sep">/</span><span class="mono">${esc(state.modulePath)}</span>`;
  if (state.view === 'libraries') { const l = LIBS[state.libraryId]; if (l) inner += `<span class="sep">/</span><span class="mono">${esc(coordOf(l))}</span>`; }
  if (state.view === 'graph') inner += `<span class="sep">/</span><span class="mono">${esc(state.graph.focal)}</span>`;
  crumbs.innerHTML = inner;
}
function syncHash() {
  let h = '#/' + state.view;
  if (state.view === 'modules') h += '/' + encodeURIComponent(state.modulePath);
  else if (state.view === 'libraries') h += '/' + encodeURIComponent(state.libraryId);
  else if (state.view === 'graph') h += '/' + encodeURIComponent(state.graph.type) + '/' + encodeURIComponent(state.graph.focal);
  try { history.replaceState(null, '', h); } catch (e) { /* ignore */ }
}

function applyTheme() {
  document.body.classList.toggle('light', state.theme === 'light');
  document.getElementById('theme-btn').textContent = state.theme === 'light' ? '☾' : '◐';
}

function go(view) {
  state.view = view;
  hideTip();
  syncHash();
  renderView();
  window.scrollTo({ top: 0, behavior: 'instant' in window ? 'instant' : 'auto' });
}
function openLibrary(lid) {
  if (!LIBS[lid]) return;
  state.libraryId = lid;
  state.view = 'libraries';
  hideTip(); syncHash(); renderView(); window.scrollTo(0, 0);
}
function openModule(path, plat) {
  if (!MODULES[path]) return;
  state.modulePath = path;
  state.modulePlat = plat || 'auto';
  state.view = 'modules';
  hideTip(); syncHash(); renderView(); window.scrollTo(0, 0);
}

// ---- tooltip ----
let tipEl;
function showTip(html, x, y) {
  if (!tipEl) tipEl = $('#tooltip');
  tipEl.innerHTML = html;
  tipEl.style.display = 'block';
  const r = tipEl.getBoundingClientRect();
  let left = x + 14, top = y + 14;
  if (left + r.width > window.innerWidth - 8) left = Math.max(8, x - r.width - 12);
  if (top + r.height > window.innerHeight - 8) top = Math.max(8, y - r.height - 12);
  tipEl.style.left = left + 'px';
  tipEl.style.top = top + 'px';
}
function hideTip() { if (tipEl) tipEl.style.display = 'none'; }

// ---- shared chip builders ----
function libChip(lid, opts = {}) {
  const l = LIBS[lid];
  if (!l) return '';
  const cls = ['chip'];
  if (opts.direct) cls.push('direct-chip');
  if (opts.implicit || (l.implicit && l.usedCount > 0 && !opts.direct)) cls.push('implicit-chip');
  const title = coordOf(l) + (l.version ? ':' + l.version : '') + (opts.titleSuffix ? ' · ' + opts.titleSuffix : '');
  return `<button class="${cls.join(' ')}" data-lib="${esc(lid)}" title="${esc(title)}">${dot(l)}<span>${esc(l.name)}</span>${opts.implicit ? '<span class="badge implicit" style="padding:0 4px;font-size:9px">注入</span>' : ''}${opts.version && l.version ? `<span class="ver">${esc(l.version)}</span>` : ''}</button>`;
}
function moduleChip(path, opts = {}) {
  const plats = opts.plats || [];
  const title = path + (plats.length ? ' · ' + plats.map(p => PLAT_SHORT[p] || p).join('/') : '');
  let platLabel = '';
  if (plats.length && state.platform === 'all') {
    platLabel = plats.length <= 2 ? plats.map(p => PLAT_SHORT[p] || p).join('/') : plats.length + ' 平台';
  }
  return `<button class="chip" data-module="${esc(path)}" data-module-plat="${esc(opts.plat || 'auto')}" title="${esc(title)}">${esc(moduleShort(path))}${platLabel ? `<span class="ver">${esc(platLabel)}</span>` : ''}</button>`;
}
function catStackHtml(counts, total) {
  if (!total) return '';
  const segs = CAT_ORDER.filter(c => counts[c]).map(c => `<div class="stack-seg" style="width:${counts[c] / total * 100}%;background:${CAT_CSS[c]};opacity:.85" title="${CAT_LABEL[c]}: ${counts[c]}"></div>`).join('');
  return `<div class="stack-bar">${segs}</div>`;
}

// =====================================================================
// OVERVIEW
// =====================================================================
function renderOverview() {
  const allLibs = Object.values(LIBS);
  const mavenLibs = allLibs.filter(l => l.category !== 'native-compose');
  const usedMaven = mavenLibs.filter(l => l.usedCount > 0);
  const implicitMaven = usedMaven.filter(l => l.implicit);
  const hiddenOnly = usedMaven.filter(l => l.directCount === 0);
  const blocking = usedMaven.filter(l => l.residualCount > 0);
  const allModules = Object.values(MODULES);
  const realModules = allModules.filter(m => !m.tooling);
  const resolvedModules = allModules.filter(m => Object.keys(m.platforms).length > 0);
  const unresolvedDeclared = allModules.filter(m => !Object.keys(m.platforms).length && (m.declared || []).length);
  const catCounts = {};
  const catUsage = {};
  for (const l of allLibs) {
    catCounts[l.category] = (catCounts[l.category] || 0) + 1;
    catUsage[l.category] = (catUsage[l.category] || 0) + l.usedCount;
  }
  const maxUsage = Math.max(1, ...Object.values(catUsage));
  const totalUsage = Object.values(catUsage).reduce((a, b) => a + b, 0);

  const findLib = name => Object.values(LIBS).find(l => l.name === name && l.category !== 'native-compose');
  const browser = findLib('kotlinx-browser');
  const ioCore = findLib('kotlinx-io-core');
  const datetime = findLib('kotlinx-datetime');

  function carrierNames(l, max = 2) {
    return (l.carriers || []).slice(0, max).map(c => {
      const p = LIBS[c.parent]; return p ? coordOf(p) : c.parent;
    }).join('、');
  }
  function insight(l, cls, tag) {
    if (!l) return '';
    const decl = declaredModuleCount(l);
    const alias = (l.aliases || [])[0] || '—';
    return `<div class="insight ${cls}">
      <div class="i-top">${dot(l)} <span class="mono">${esc(l.name)}</span> <span class="badge info">v${esc(l.version || '?')}</span><span class="badge gray">${tag}</span></div>
      <div class="i-body">${l.usedCount} 个模块依赖它${decl <= 1 ? `，但只有 <b>${decl}</b> 个模块直接声明（<span class="mono">${esc(alias)}</span>）` : `，<b>${decl}</b> 个模块直接声明`}；即使删除所有构建脚本中的直接声明，仍有 <b>${l.residualCount}</b> 个模块会通过 <span class="mono">${esc(carrierNames(l))}</span> 继续间接引入它。</div>
      <div class="i-metric"><span>使用 <b>${l.usedCount}</b></span><span>直接根 <b>${l.directCount}</b></span><span>移除后残留 <b>${l.residualCount}</b></span></div>
    </div>`;
  }

  const kotlinxLibs = mavenLibs.filter(l => l.category === 'kotlinx').sort((a, b) => b.usedCount - a.usedCount || a.name.localeCompare(b.name));
  const kotlinxRows = kotlinxLibs.map(l => {
    const carriers = (l.carriers || []).slice(0, 2).map(c => {
      const p = LIBS[c.parent];
      return `<button class="chip" data-lib="${esc(c.parent)}" title="${esc(libFullDisplay(c.parent))}">${p ? esc(p.name) : esc(c.parent)}<span class="ver">${c.count}</span></button>`;
    }).join(' ');
    return `<tr>
      <td class="lib-cell" data-lib="${esc(l.id)}"><span class="lib-name">${esc(l.name)}</span> <span class="faint mono">${esc(l.version || '')}</span>${l.implicit ? ' <span class="badge implicit">隐式</span>' : ''}</td>
      <td class="num">${declaredModuleCount(l)}</td>
      <td class="num">${l.directCount}</td>
      <td class="num"><b>${l.usedCount}</b></td>
      <td class="num">${l.residualCount > 0 ? `<span class="badge ${l.residualCount >= 50 ? 'bad' : 'warn'}">${l.residualCount}</span>` : '<span class="faint">0</span>'}</td>
      <td>${carriers || '<span class="faint small">—</span>'}</td>
    </tr>`;
  }).join('');

  const catRows = CAT_ORDER.filter(c => catCounts[c]).map(c => {
    const w = Math.round(catUsage[c] / maxUsage * 100);
    return `<div class="bar-row">
      <div class="bar-label"><span class="dot" style="background:${CAT_CSS[c]}"></span>${CAT_LABEL[c]}</div>
      <div class="bar-track"><div class="bar-fill" style="width:${w}%;background:${CAT_CSS[c]};opacity:.85"></div></div>
      <div class="bar-val">${catCounts[c]} 库 · ${catUsage[c]} 使用</div>
    </div>`;
  }).join('');

  const hiddenTop = usedMaven.filter(l => l.implicit && l.directCount === 0).sort((a, b) => b.usedCount - a.usedCount || a.name.localeCompare(b.name)).slice(0, 10);
  const hiddenMax = Math.max(1, ...hiddenTop.map(l => l.usedCount));
  const hiddenRows = hiddenTop.map(l => `<div class="bar-row" style="grid-template-columns:150px minmax(0,1fr) 78px;cursor:pointer" data-lib="${esc(l.id)}">
    <div class="bar-label" style="font-family:var(--mono);font-size:11px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis" title="${esc(coordOf(l))}">${dot(l)}${esc(l.name)}</div>
    <div class="bar-track"><div class="bar-fill" style="width:${Math.round(l.usedCount / hiddenMax * 100)}%;background:linear-gradient(90deg, #8b7cf6, #4cc9f0)"></div></div>
    <div class="bar-val">${l.usedCount} 模块</div>
  </div>`).join('');

  const unresolvedChips = unresolvedDeclared.map(m => `<button class="chip" data-module="${esc(m.path)}" title="${esc(m.path)}">${esc(moduleShort(m.path))}</button>`).join('');
  const unresolvedMeta = DATA.meta.notResolved.map(n => `<div style="display:flex;gap:8px;align-items:flex-start;margin-bottom:6px"><span class="badge warn">${esc(n.label)}</span><span class="small muted">${esc(n.note)}</span></div>`).join('');

  const unusedAliases = Object.values(DATA.catalog).filter(c => !c.used.length && !c.usedTest.length);
  const unusedList = unusedAliases.map(c => `<span class="chip static" title="${esc(c.module)}${c.version ? ' · ' + esc(c.version) : ''}"><span class="mono">${esc(c.alias)}</span><span class="ver">${esc(c.module.split(':')[1])}</span></span>`).join('');
  const usedAliases = Object.values(DATA.catalog).filter(c => c.used.length > 0).length;

  const platformCounts = PLAT_ORDER.map(p => ({ p, n: Object.values(MODULES).filter(m => m.platforms[p]).length }));
  const maxPlatCount = Math.max(1, ...platformCounts.map(x => x.n));
  const platformBars = platformCounts.map(({ p, n }) => `<div class="bar-row" style="grid-template-columns:168px minmax(0,1fr) 62px;padding:3px 0">
    <div class="bar-label" style="font-size:11px">${esc(PLAT_LABEL[p])}</div>
    <div class="bar-track"><div class="bar-fill" style="width:${Math.round(n / maxPlatCount * 100)}%;background:${p === 'harmony' ? 'linear-gradient(90deg, #8b7cf6, #f472b6)' : (p === 'win' || p === 'linux' || p === 'macos' ? 'linear-gradient(90deg, #2dd4bf, #38bdf8)' : 'linear-gradient(90deg, #38bdf8, #8b7cf6)')}"></div></div>
    <div class="bar-val">${n} 模块</div>
  </div>`).join('');

  return `
  <section class="hero">
    <div class="hero-eyebrow">RACHEL · YLCS-KMP · DEPENDENCY MAP</div>
    <h1>依赖图谱与<span class="grad">剔除决策台</span></h1>
    <p>为 Native Compose 与 HarmonyOS 移植清点依赖边界：基于 Gradle 实际解析结果与 <span class="mono">build.gradle.kts</span> 声明合并，覆盖显式声明、插件/工具链隐式注入以及跨平台传递依赖。当前 ${realModules.length} 个业务与基础模块（含工具模块共 ${allModules.length} 个）在 9 个平台（Android / Desktop JVM / Web JS / Web Wasm / Native Compose Win·Linux·macOS / iOS / HarmonyOS）上，共使用 <b>${mavenLibs.length}</b> 个 Maven 逻辑库（另含 ${allLibs.length - mavenLibs.length} 个 Native Compose 本地上游模块）。</p>
    <div class="hero-actions">
      <button class="btn primary" data-lib="${esc(browser ? browser.id : '')}">查看 kotlinx-browser 的移除影响</button>
      <button class="btn" data-lib="${esc(ioCore ? ioCore.id : '')}">kotlinx-io-core</button>
      <button class="btn" data-module=":ylcs-module:core">浏览核心模块</button>
      <button class="btn" data-nav="graph">打开依赖图</button>
      <button class="btn" data-nav="matrix">打开依赖矩阵</button>
    </div>
  </section>

  <div class="kpi-grid">
    <div class="kpi" style="--accent:#a78bfa">
      <div class="k-label">模块总数</div>
      <div class="k-value">${realModules.length}<small>+ ${allModules.length - realModules.length} 工具</small></div>
      <div class="k-sub">${resolvedModules.length} / ${allModules.length} 个模块解析到依赖配置</div>
    </div>
    <div class="kpi" style="--accent:#4cc9f0">
      <div class="k-label">Maven 逻辑库</div>
      <div class="k-value">${mavenLibs.length}<small>+ ${allLibs.length - mavenLibs.length} 上游</small></div>
      <div class="k-sub">平台制品已折叠；BOM 约束已剔除</div>
    </div>
    <div class="kpi" style="--accent:#8b7cf6">
      <div class="k-label">未被任何构建脚本声明</div>
      <div class="k-value">${implicitMaven.length}<small>/ ${mavenLibs.length}</small></div>
      <div class="k-sub">其中 ${hiddenOnly.length} 个仅以传递形式出现（直接声明为 0）</div>
    </div>
    <div class="kpi" style="--accent:#fbbf24">
      <div class="k-label">仅传递引入的库</div>
      <div class="k-value">${hiddenOnly.length}</div>
      <div class="k-sub">无法通过删单个声明移除，需追到引入方</div>
    </div>
    <div class="kpi" style="--accent:#fb7185">
      <div class="k-label">移除声明后仍被间接引入</div>
      <div class="k-value">${blocking.length}</div>
      <div class="k-sub">被其它外部库硬依赖，需要替换/重写上游</div>
    </div>
  </div>

  <div class="section">
    <div class="section-head">
      <div class="section-title">KotlinX 官方库盘点</div>
      <div class="section-desc">你已显式声明的 KotlinX 依赖，在移除直接声明后仍会被谁、多少模块间接引入</div>
      <div class="spacer"></div>
      <span class="badge gray">按使用模块数排序</span>
    </div>
    <div class="card" style="overflow:auto">
      <table class="table">
        <thead><tr><th>逻辑库</th><th class="num">构建脚本声明模块</th><th class="num">直接根模块</th><th class="num">使用模块</th><th class="num">移除后残留</th><th>主要引入方（外部库 · 模块数）</th></tr></thead>
        <tbody>${kotlinxRows}</tbody>
      </table>
    </div>
  </div>

  <div class="insight-grid" style="margin-top:14px">
    ${insight(browser, 'k1', 'Web 特例')}
    ${insight(ioCore, 'k2', '被 Ktor 牵连')}
    ${insight(datetime, 'k3', 'Native 被牵连')}
  </div>

  <div class="two-col">
    <div class="card card-pad">
      <div class="card-title">类别分布 <span class="num">${allLibs.length} 个逻辑库 · ${totalUsage} 次模块使用</span></div>
      ${catRows}
      <div class="cat-legend">${CAT_ORDER.map(c => `<span class="cl"><span class="dot" style="background:${CAT_CSS[c]}"></span>${CAT_LABEL[c]}</span>`).join('')}</div>
    </div>
    <div class="card card-pad">
      <div class="card-title">最深的隐式传递库 <span class="num">Top 10 · 从未被构建脚本声明</span></div>
      ${hiddenRows || '<div class="muted small">无</div>'}
      <div class="note-box info" style="margin-top:10px">这些库只由其它库或 Compose / 生命周期等框架组件带入。<b>要自研替代它们，只删自己的声明没有用</b>——必须同时替换或裁剪引入它们的上游库。</div>
    </div>
  </div>

  <div class="two-col">
    <div class="card card-pad">
      <div class="card-title">平台覆盖与解析口径</div>
      <div class="note-box info">
        <div class="nb-title">9 个平台全部解析成功（${resolvedModules.length} / ${allModules.length} 个模块）</div>
        ${platformBars}
        <div style="margin-top:8px">根工程解析 Android / Desktop JVM / Web JS / Web Wasm / Native Compose（Win·Linux·macOS，含 <span class="mono">*CompileKlibraries</span>）/ iOS；HarmonyOS 通过 <span class="mono">gradle/harmony</span> 独立工作区实际解析 <span class="mono">ohosArm64CompileKlibraries</span>。</div>
      </div>
      <div class="note-box" style="margin-top:10px">
        <div class="nb-title">本地适配工程如何归类</div>
        <div>· <b>Harmony</b>：上游库以本地适配工程参与解析（如 <span class="mono">:kotlinx-io-core</span>、<span class="mono">:ui</span>、<span class="mono">:lifecycle-common</span>），已归并到对应上游逻辑库；库详情会标记「Harmony 适配工程」。</div>
        <div style="margin-top:4px">· <b>Native Compose</b>：<span class="mono">:ui</span>、<span class="mono">:foundation</span>、<span class="mono">:animation*</span> 等本地源码模块保留为「Native Compose」类别的独立上游库，出现在 Native Compose 桌面平台。</div>
        ${unresolvedDeclared.length ? `<div style="margin-top:6px">未有解析配置、仅按声明推导的模块：<div class="chip-row" style="margin-top:4px">${unresolvedChips}</div></div>` : `<div style="margin-top:6px">全部有外部依赖声明的模块均获得实际解析配置；仅 <span class="mono">build-tool</span> / <span class="mono">dokka</span> 等无依赖模块除外。</div>`}
      </div>
    </div>
    <div class="card card-pad">
      <div class="card-title">如何使用这张图做剔除决策</div>
      <div class="small" style="color:var(--text-2);line-height:1.9">
        <div><b style="color:var(--accent)">1 · 模块依赖</b>：选一个模块，看它的构建脚本声明、解析后的直接依赖（区分显式与插件注入）以及完整传递闭包。</div>
        <div><b style="color:var(--accent)">2 · 库与移除影响</b>：选一个想重写的库（如 <span class="mono">kotlinx-browser</span>），模拟“删除所有直接声明”，页面会拆出<b>仍会被间接引入的模块</b>与可随之解耦的模块，并列出仍依赖它的外部库。</div>
        <div><b style="color:var(--accent)">3 · 依赖图</b>：以某个库或模块为中心，查看它周围的依赖网络、引入链与声明方。</div>
        <div><b style="color:var(--accent)">4 · 依赖矩阵</b>：按类别筛选，一眼看出哪些模块被哪片库覆盖；点击单元格直接跳到库详情。</div>
      </div>
      <div class="note-box" style="margin-top:10px"><div class="nb-title">判定口径</div>「直接根」= 解析配置的根依赖（包含构建脚本声明与插件/工具链注入，如 kotlin-stdlib）；「移除后残留」= 删除所有项目 → 该库的边后，仍能从其它根依赖经外部库边到达该库的模块。因此 Compose / Ktor 等上游库的硬依赖会被完整保留。</div>
    </div>
  </div>

  <div class="section">
    <details class="collapse">
      <summary>版本目录中未在构建脚本出现的别名（${unusedAliases.length} 个，已使用 ${usedAliases} / ${Object.keys(DATA.catalog).length}）</summary>
      <div class="collapse-body">
        <div class="small muted" style="margin-bottom:8px">这些目录别名没有出现在任何 <span class="mono">build.gradle.kts</span> 的 <span class="mono">lib()</span> 中；其中个别由 build-logic 插件自动注入（如 <span class="mono">compose-ui-test</span>）或仅用于特殊构建目标。重构依赖时可同步评估清理。</div>
        <div class="chip-row">${unusedList || '<span class="muted small">无</span>'}</div>
      </div>
    </details>
  </div>`;
}
