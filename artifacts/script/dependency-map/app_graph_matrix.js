'use strict';

// =====================================================================
// SELECTION / GLOBAL CLICK ROUTING
// =====================================================================
function selectModule(path, plat) {
  if (!MODULES[path]) return;
  if (state.view !== 'modules') { openModule(path, plat || 'all'); return; }
  state.modulePath = path;
  state.modulePlat = plat || 'auto';
  syncHash();
  renderChrome();
  const list = $('#module-list');
  if (list) {
    $$('.row-item', list).forEach(x => x.classList.toggle('active', x.dataset.module === path));
    const act = $('.row-item.active', list);
    if (act) act.scrollIntoView({ block: 'nearest' });
  }
  renderModuleDetail();
  window.scrollTo({ top: 0, behavior: 'auto' });
}
function selectLibrary(lid) {
  if (!LIBS[lid]) return;
  if (state.view !== 'libraries') { openLibrary(lid); return; }
  state.libraryId = lid;
  syncHash();
  renderChrome();
  const list = $('#lib-list');
  if (list) {
    $$('.row-item', list).forEach(x => x.classList.toggle('active', x.dataset.lib === lid));
    const act = $('.row-item.active', list);
    if (act) act.scrollIntoView({ block: 'nearest' });
  }
  renderLibDetail();
  window.scrollTo({ top: 0, behavior: 'auto' });
}

function handleViewClick(e) {
  const el = e.target;
  if (!el || !el.closest) return;

  const nav = el.closest('[data-nav]');
  if (nav) { go(nav.dataset.nav); return; }

  const mplat = el.closest('[data-mplat]');
  if (mplat) { state.modulePlat = mplat.dataset.mplat; renderModuleDetail(); return; }

  const gbtn = el.closest('[data-graph-lib]');
  if (gbtn) {
    state.graph.type = 'library'; state.graph.focal = gbtn.dataset.graphLib; state.graph.selected = null;
    state.view = 'graph'; syncHash(); renderView(); window.scrollTo(0, 0); return;
  }
  const gm = el.closest('[data-graph-module]');
  if (gm) {
    state.graph.type = 'module'; state.graph.focal = gm.dataset.graphModule; state.graph.selected = null;
    state.view = 'graph'; syncHash(); renderView(); window.scrollTo(0, 0); return;
  }
  const presetLib = el.closest('[data-gpreset-lib]');
  if (presetLib) {
    state.graph.type = 'library'; state.graph.focal = presetLib.dataset.gpresetLib; state.graph.selected = null;
    renderGraphView(); return;
  }
  const presetMod = el.closest('[data-gpreset-module]');
  if (presetMod) {
    state.graph.type = 'module'; state.graph.focal = presetMod.dataset.gpresetModule; state.graph.selected = null;
    renderGraphView(); return;
  }
  const infoLib = el.closest('[data-info-lib]');
  if (infoLib) { openLibrary(infoLib.dataset.infoLib); return; }
  const infoMod = el.closest('[data-info-module]');
  if (infoMod) { openModule(infoMod.dataset.infoModule, 'all'); return; }

  const lib = el.closest('[data-lib]');
  if (lib) { selectLibrary(lib.dataset.lib); return; }
  const gtype = el.closest('[data-gtype]');
  if (gtype) {
    state.graph.type = gtype.dataset.gtype;
    state.graph.selected = null;
    if (state.graph.type === 'library' && !LIBS[state.graph.focal]) {
      const first = Object.values(LIBS).sort((a, b) => catIdx(a.category) - catIdx(b.category) || a.name.localeCompare(b.name))[0];
      state.graph.focal = first ? first.id : null;
    }
    if (state.graph.type === 'module' && !MODULES[state.graph.focal]) state.graph.focal = ':ylcs-module:core';
    renderGraphView(); return;
  }
  const mod = el.closest('[data-module]');
  if (mod) { selectModule(mod.dataset.module, mod.dataset.modulePlat || 'auto'); return; }
}

// =====================================================================
// GRAPH VIEW
// =====================================================================
function graphNodeColor(node) {
  if (node.kind === 'module') return 'var(--accent-2)';
  const l = node.data;
  return CAT_CSS[l.category] || 'var(--cat-thirdparty)';
}
function graphNodeLabel(node, focal) {
  if (node.kind === 'module') return focal ? moduleShort(node.id) : moduleLeaf(node.id);
  return node.data.name;
}
function buildGraphModel() {
  const type = state.graph.type;
  const focal = state.graph.focal;
  const depth = Number(state.graph.depth) || 1;
  const nodes = new Map();
  const edges = new Map();
  const MAX = 170;
  let truncated = false;
  function addNode(id) {
    if (nodes.has(id)) return nodes.get(id);
    const data = LIBS[id] || MODULES[id];
    if (!data) return null;
    const nd = { id, kind: LIBS[id] ? 'lib' : 'module', data, degree: 0 };
    nodes.set(id, nd);
    return nd;
  }
  function addEdge(a, b) {
    if (!a || !b || a === b) return false;
    if (!nodes.has(a) && nodes.size >= MAX) { truncated = true; return false; }
    if (!nodes.has(b) && nodes.size >= MAX) { truncated = true; return false; }
    if (!addNode(a) || !addNode(b)) return false;
    const k = a + '|' + b;
    if (!edges.has(k)) edges.set(k, { a, b });
    return true;
  }
  if (type === 'library') {
    const l = LIBS[focal];
    if (!l) return { nodes, edges, focal, truncated, invalid: true };
    addNode(focal);
    const children = libChildren(focal).filter(x => LIBS[x]).sort((a, b) => libDisplay(a).localeCompare(libDisplay(b)));
    for (const c of children) addEdge(focal, c);
    const carriers = (l.carriers || []).filter(c => c.count > 0).map(c => c.parent).filter(p => LIBS[p]);
    for (const p of carriers) addEdge(p, focal);
    const decl = Array.from(new Set((l.declaredBy || []).map(x => x.module))).filter(m => MODULES[m]);
    for (const m of decl) addEdge(m, focal);
    if (depth >= 2) {
      const baseParents = carriers.slice(0, 14);
      for (const p of baseParents) {
        for (const gp of libParents(p).filter(x => LIBS[x]).sort()) {
          if (nodes.size >= MAX) { truncated = true; break; }
          if (gp === focal) continue;
          addEdge(gp, p);
        }
      }
      const baseChildren = children.slice(0, 14);
      for (const c of baseChildren) {
        for (const gc of libChildren(c).filter(x => LIBS[x]).sort()) {
          if (nodes.size >= MAX) { truncated = true; break; }
          if (gc === focal) continue;
          addEdge(c, gc);
        }
      }
    }
  } else {
    const m = MODULES[focal];
    if (!m) return { nodes, edges, focal, truncated, invalid: true };
    addNode(focal);
    const avail = PLAT_ORDER.filter(p => m.platforms && m.platforms[p]);
    const plat = state.platform !== 'all' && avail.includes(state.platform) ? state.platform : 'all';
    const dep = getModuleDep(focal, plat);
    for (const lid of Array.from(dep.directLibs).sort()) addEdge(focal, lid);
    for (const p of Array.from(dep.directProjects).sort()) if (MODULES[p]) addEdge(focal, p);
    if (depth >= 2) {
      const dl = Array.from(dep.directLibs).sort();
      for (const lid of dl) {
        for (const c of libChildren(lid, plat).filter(x => LIBS[x]).sort()) {
          if (nodes.size >= MAX) { truncated = true; break; }
          addEdge(lid, c);
        }
      }
      for (const p of Array.from(dep.directProjects).sort()) {
        const pm = MODULES[p];
        if (!pm) continue;
        for (const pl of Object.values(pm.platforms || {})) { /* noop */ }
        const pdep = getModuleDep(p, plat);
        for (const lid of Array.from(pdep.directLibs).sort()) {
          if (nodes.size >= MAX) { truncated = true; break; }
          addEdge(p, lid);
        }
      }
    }
  }
  for (const e of edges.values()) {
    const na = nodes.get(e.a), nb = nodes.get(e.b);
    if (na) na.degree++;
    if (nb) nb.degree++;
  }
  return { nodes, edges, focal, truncated, invalid: false };
}

function layoutGraph(model) {
  const W = 1000, H = 640;
  const nodes = Array.from(model.nodes.values());
  const edges = Array.from(model.edges.values());
  const focalNode = model.nodes.get(model.focal);
  nodes.forEach((nd, i) => {
    if (nd.id === model.focal) { nd.x = W / 2; nd.y = H / 2; nd.fixed = true; nd.r = 17; }
    else {
      const angle = i * 2.399963229728653 + 0.6;
      const radius = 75 + 23 * Math.sqrt(i);
      nd.x = W / 2 + Math.cos(angle) * radius;
      nd.y = H / 2 + Math.sin(angle) * radius;
      nd.r = nd.kind === 'module' ? 9.5 : 8.5 + Math.min(3.5, Math.log2(1 + nd.degree) * 1.15);
    }
    nd.vx = 0; nd.vy = 0;
  });
  const n = nodes.length;
  const ITER = n > 110 ? 240 : 340;
  for (let it = 0; it < ITER; it++) {
    // repulsion
    for (let i = 0; i < n; i++) {
      const a = nodes[i];
      for (let j = i + 1; j < n; j++) {
        const b = nodes[j];
        let dx = a.x - b.x, dy = a.y - b.y;
        let d2 = dx * dx + dy * dy;
        if (d2 < 1) { dx = (Math.random() - .5) * 2; dy = (Math.random() - .5) * 2; d2 = 2; }
        if (d2 > 90000) continue;
        const d = Math.sqrt(d2);
        const f = 3800 / d2;
        const fx = dx / d * f, fy = dy / d * f;
        a.vx += fx; a.vy += fy; b.vx -= fx; b.vy -= fy;
      }
    }
    // springs
    for (const e of edges) {
      const a = model.nodes.get(e.a), b = model.nodes.get(e.b);
      if (!a || !b) continue;
      const dx = b.x - a.x, dy = b.y - a.y;
      const d = Math.max(1, Math.sqrt(dx * dx + dy * dy));
      const touchesFocal = e.a === model.focal || e.b === model.focal;
      const desired = touchesFocal ? 108 : 76;
      const f = (d - desired) * (touchesFocal ? 0.045 : 0.032);
      const fx = dx / d * f, fy = dy / d * f;
      a.vx += fx; a.vy += fy; b.vx -= fx; b.vy -= fy;
    }
    // gravity to center
    for (const nd of nodes) {
      nd.vx += (W / 2 - nd.x) * 0.004; nd.vy += (H / 2 - nd.y) * 0.004;
    }
    // integrate
    for (const nd of nodes) {
      if (nd.fixed) { nd.x = W / 2; nd.y = H / 2; nd.vx = 0; nd.vy = 0; continue; }
      nd.vx *= 0.82; nd.vy *= 0.82;
      const sp = Math.sqrt(nd.vx * nd.vx + nd.vy * nd.vy);
      if (sp > 28) { nd.vx = nd.vx / sp * 28; nd.vy = nd.vy / sp * 28; }
      nd.x += nd.vx; nd.y += nd.vy;
    }
  }
  // bbox
  let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
  for (const nd of nodes) {
    const label = graphNodeLabel(nd, nd.id === model.focal);
    const halfW = Math.max(nd.r + 8, label.length * 5.6 / 2 + 6);
    minX = Math.min(minX, nd.x - halfW);
    maxX = Math.max(maxX, nd.x + halfW);
    minY = Math.min(minY, nd.y - nd.r - 8);
    maxY = Math.max(maxY, nd.y + nd.r + 18);
  }
  if (!isFinite(minX)) { minX = 0; maxX = W; minY = 0; maxY = H; }
  const pad = 34;
  return { x: minX - pad, y: minY - pad, w: Math.max(300, maxX - minX + pad * 2), h: Math.max(220, maxY - minY + pad * 2) };
}

function renderGraphView() {
  const view = $('#view');
  const isLib = state.graph.type === 'library';
  const libsSorted = Object.values(LIBS).sort((a, b) => catIdx(a.category) - catIdx(b.category) || a.group.localeCompare(b.group) || a.name.localeCompare(b.name));
  const modsSorted = Object.values(MODULES).sort((a, b) => a.path.localeCompare(b.path));
  let focal = state.graph.focal;
  if (isLib && !LIBS[focal]) focal = libsSorted[0] ? libsSorted[0].id : null;
  if (!isLib && !MODULES[focal]) focal = modsSorted[0] ? modsSorted[0].path : null;
  state.graph.focal = focal;
  if (!focal) { view.innerHTML = '<div class="panel panel-pad muted">没有可显示的图谱数据</div>'; return; }
  const options = isLib
    ? libsSorted.map(l => `<option value="${esc(l.id)}" ${l.id === focal ? 'selected' : ''}>${esc(catLabelShort(l.category))} · ${esc(coordOf(l))}</option>`).join('')
    : modsSorted.map(m => `<option value="${esc(m.path)}" ${m.path === focal ? 'selected' : ''}>${esc(m.path)}</option>`).join('');

  const presetLibs = ['lib:org.jetbrains.kotlinx:kotlinx-browser', 'lib:org.jetbrains.kotlinx:kotlinx-io-core', 'lib:org.jetbrains.kotlinx:kotlinx-datetime', 'lib:org.jetbrains.kotlinx:kotlinx-coroutines-core'].filter(id => LIBS[id]);
  const presetMods = [':ylcs-module:core', ':ylcs-module:compose:ui', ':ylcs-module:foundation:network', ':ylcs-module:compose:components:media'].filter(id => MODULES[id]);

  view.innerHTML = `
    <div class="graph-toolbar panel">
      <div class="pill-tabs">
        <button class="pill-tab ${isLib ? 'active' : ''}" data-gtype="library">以库为中心</button>
        <button class="pill-tab ${!isLib ? 'active' : ''}" data-gtype="module">以模块为中心</button>
      </div>
      <div class="field"><span>焦点</span><select id="graph-focal" class="select">${options}</select></div>
      <div class="field"><span>深度</span><select id="graph-depth" class="select">
        <option value="1" ${Number(state.graph.depth) === 1 ? 'selected' : ''}>1 层</option>
        <option value="2" ${Number(state.graph.depth) === 2 ? 'selected' : ''}>2 层</option>
      </select></div>
      <div style="flex:1"></div>
      <div class="field" style="gap:4px;flex-wrap:wrap">
        <span>预设</span>
        ${presetLibs.map(id => `<button class="btn tiny" data-gpreset-lib="${esc(id)}" title="${esc(libFullDisplay(id))}">${esc(libDisplay(id))}</button>`).join('')}
        ${presetMods.map(id => `<button class="btn tiny" data-gpreset-module="${esc(id)}" title="${esc(id)}">${esc(moduleLeaf(id))}</button>`).join('')}
      </div>
    </div>
    <div class="graph-layout">
      <div class="graph-stage">
        <svg id="graph-svg" role="img" aria-label="依赖关系图"></svg>
        <div class="graph-hint">边方向：依赖方 → 被依赖方 · 滚轮缩放 · 拖拽平移 · 点击节点查看摘要</div>
      </div>
      <div class="graph-side">
        <div class="graph-info" id="graph-info"></div>
        <div class="graph-legend" id="graph-legend"></div>
      </div>
    </div>`;

  $('#graph-focal').addEventListener('change', e => {
    state.graph.focal = e.target.value; state.graph.selected = null; syncHash(); renderChrome(); renderGraphCanvas();
  });
  $('#graph-depth').addEventListener('change', e => {
    state.graph.depth = Number(e.target.value); state.graph.selected = null; renderGraphCanvas();
  });
  renderGraphCanvas();
}
function catLabelShort(c) {
  return CAT_LABEL[c] || c;
}

function renderGraphCanvas() {
  const svg = $('#graph-svg');
  if (!svg) return;
  const model = buildGraphModel();
  if (model.invalid) {
    svg.innerHTML = '';
    $('#graph-info').innerHTML = '<div class="muted small">无效的焦点</div>';
    return;
  }
  const nodes = Array.from(model.nodes.values());
  const edges = Array.from(model.edges.values());
  const vb = layoutGraph(model);
  const rt = { model, nodes, edges, vb, selected: null, dragMoved: false };
  svg._rt = rt;

  const edgeHtml = edges.map(e => {
    const a = model.nodes.get(e.a), b = model.nodes.get(e.b);
    return `<line class="edge" x1="${a.x.toFixed(1)}" y1="${a.y.toFixed(1)}" x2="${b.x.toFixed(1)}" y2="${b.y.toFixed(1)}"/>`;
  }).join('');
  const nodeHtml = nodes.map(nd => {
    const focal = nd.id === model.focal;
    const color = graphNodeColor(nd);
    const label = graphNodeLabel(nd, focal);
    const shortLabel = label.length > 26 ? label.slice(0, 25) + '…' : label;
    const full = nd.kind === 'module' ? `模块 ${nd.id}` : `${coordOf(nd.data)}${nd.data.version ? ':' + nd.data.version : ''}`;
    return `<g class="gnode ${focal ? 'focal' : ''}" data-node="${esc(nd.id)}" transform="translate(${nd.x.toFixed(1)},${nd.y.toFixed(1)})" style="color:${color}">
      <title>${esc(full)}</title>
      <circle r="${nd.r.toFixed(1)}" style="fill:${color}"/>
      <text y="${(nd.r + 13).toFixed(1)}" text-anchor="middle">${esc(shortLabel)}</text>
    </g>`;
  }).join('');
  svg.innerHTML = `<g id="graph-root"><g id="g-edges">${edgeHtml}</g><g id="g-nodes">${nodeHtml}</g></g>`;

  svg.onwheel = e => {
    e.preventDefault();
    const r = svg.getBoundingClientRect();
    if (!r.width || !r.height) return;
    const mx = vb.x + (e.clientX - r.left) / r.width * vb.w;
    const my = vb.y + (e.clientY - r.top) / r.height * vb.h;
    const f = e.deltaY > 0 ? 1.12 : 0.89;
    const nw = vb.w * f, nh = vb.h * f;
    vb.x = mx - (mx - vb.x) * f;
    vb.y = my - (my - vb.y) * f;
    vb.w = nw; vb.h = nh;
    svg.setAttribute('viewBox', `${vb.x} ${vb.y} ${vb.w} ${vb.h}`);
  };
  let drag = null;
  svg.onpointerdown = e => {
    if (e.button !== 0) return;
    drag = { x: e.clientX, y: e.clientY, vb: { ...vb }, id: e.pointerId };
    rt.dragMoved = false;
    svg.classList.add('dragging');
    try { svg.setPointerCapture(e.pointerId); } catch (err) { /* ignore */ }
  };
  svg.onpointermove = e => {
    if (!drag) return;
    const r = svg.getBoundingClientRect();
    const dx = e.clientX - drag.x, dy = e.clientY - drag.y;
    if (Math.abs(dx) + Math.abs(dy) > 4) rt.dragMoved = true;
    vb.x = drag.vb.x - dx / r.width * drag.vb.w;
    vb.y = drag.vb.y - dy / r.height * drag.vb.h;
    svg.setAttribute('viewBox', `${vb.x} ${vb.y} ${vb.w} ${vb.h}`);
  };
  svg.onpointerup = e => {
    drag = null;
    svg.classList.remove('dragging');
  };
  svg.onclick = e => {
    if (rt.dragMoved) { rt.dragMoved = false; return; }
    const g = e.target.closest('.gnode');
    if (!g) return;
    rt.selected = g.dataset.node;
    $$('.gnode', svg).forEach(x => x.classList.toggle('selected', x.dataset.node === rt.selected));
    updateGraphInfo(rt, rt.selected);
  };
  svg.setAttribute('viewBox', `${vb.x} ${vb.y} ${vb.w} ${vb.h}`);
  updateGraphInfo(rt, null);
  renderGraphLegend(rt);
}

function updateGraphInfo(rt, id) {
  const box = $('#graph-info');
  if (!box) return;
  const target = id || rt.model.focal;
  if (!target) { box.innerHTML = '<div class="muted small">点击节点查看摘要</div>'; return; }
  const l = LIBS[target];
  if (l) {
    const sel = id ? '<span class="badge info" style="margin-left:4px">已选中</span>' : '<span class="badge gray" style="margin-left:4px">焦点</span>';
    box.innerHTML = `<div class="card-title" style="margin-bottom:8px"><span class="dot" style="background:${CAT_CSS[l.category]}"></span>库节点 ${sel}</div>
      <div class="mono" style="font-size:11.5px;word-break:break-all;margin-bottom:8px">${esc(coordOf(l))}${l.version ? ' : ' + esc(l.version) : ''}</div>
      <div class="badge-row" style="margin-top:0">
        <span class="badge">${esc(CAT_LABEL[l.category] || l.category)}</span>
        ${l.implicit ? '<span class="badge implicit">无构建脚本声明</span>' : `<span class="badge good">${declaredModuleCount(l)} 模块声明</span>`}
        ${l.residualCount > 0 ? `<span class="badge bad">残留 ${l.residualCount}</span>` : '<span class="badge good">可解耦</span>'}
      </div>
      <div class="small muted" style="margin:9px 0 4px">使用模块 <b class="mono" style="color:var(--text)">${l.usedCount}</b> · 移除后仍被间接引入 <b class="mono" style="color:var(--warn)">${l.residualCount}</b></div>
      <button class="btn primary" data-info-lib="${esc(l.id)}" style="margin-top:6px">打开库详情</button>`;
    return;
  }
  const m = MODULES[target];
  if (m) {
    const avail = PLAT_ORDER.filter(p => m.platforms && m.platforms[p]);
    const sel = id ? '<span class="badge info" style="margin-left:4px">已选中</span>' : '<span class="badge gray" style="margin-left:4px">焦点</span>';
    box.innerHTML = `<div class="card-title" style="margin-bottom:8px"><span class="dot" style="background:var(--accent-2)"></span>模块节点 ${sel}</div>
      <div class="mono" style="font-size:11.5px;word-break:break-all;margin-bottom:8px">${esc(m.path)}</div>
      <div class="badge-row" style="margin-top:0">
        ${m.hasCompose ? '<span class="badge info">Compose</span>' : ''}
        ${avail.length ? avail.map(p => `<span class="badge">${PLAT_LABEL[p]}</span>`).join('') : '<span class="badge warn">宿主未解析 · 推导</span>'}
      </div>
      <div class="small muted" style="margin:9px 0 4px">构建脚本声明 <b class="mono" style="color:var(--text)">${(m.declared || []).length}</b> 项 · 闭包 <b class="mono" style="color:var(--text)">${moduleClosureCount(m)}</b> 个库</div>
      <button class="btn primary" data-info-module="${esc(m.path)}" style="margin-top:6px">打开模块详情</button>`;
    return;
  }
  box.innerHTML = '<div class="muted small">点击节点查看摘要</div>';
}

function renderGraphLegend(rt) {
  const box = $('#graph-legend');
  if (!box) return;
  const counts = {};
  let modCount = 0;
  for (const nd of rt.nodes) {
    if (nd.kind === 'module') modCount++;
    else counts[nd.data.category] = (counts[nd.data.category] || 0) + 1;
  }
  box.innerHTML = `<div class="card-title" style="margin-bottom:8px">图例 <span class="num">${rt.nodes.length} 节点 · ${rt.edges.length} 边</span></div>
    <div class="legend-item"><span class="sq" style="background:var(--accent-2)"></span>项目模块（${modCount}）</div>
    ${CAT_ORDER.filter(c => counts[c]).map(c => `<div class="legend-item"><span class="sq" style="background:${CAT_CSS[c]}"></span>${CAT_LABEL[c]}（${counts[c]}）</div>`).join('')}
    ${rt.model.truncated ? '<div class="note-box warn" style="margin-top:8px;font-size:10.5px">节点数量达到上限，已截断部分外围节点；可以降低深度或切换到更聚焦的焦点。</div>' : ''}
    <div class="small muted" style="margin-top:10px;line-height:1.6">${state.platform === 'all' ? '当前显示全部平台合并边。可切换左侧平台筛选查看单平台依赖图。' : '当前仅显示 ' + PLAT_LABEL[state.platform] + ' 的依赖边。'}</div>`;
}

// =====================================================================
// MATRIX VIEW
// =====================================================================
let matrixRuntime = null;

function renderMatrixView() {
  const view = $('#view');
  const cats = CAT_ORDER.map(c => `<option value="${c}">${CAT_LABEL[c]}</option>`).join('');
  view.innerHTML = `
    <div class="matrix-toolbar panel">
      <input id="matrix-search" class="search-input" placeholder="筛选模块路径…" value="${esc(state.matrix.query)}" autocomplete="off">
      <div class="field"><span>库类别</span><select id="matrix-cat" class="select">
        <option value="all">全部类别</option>${cats}
      </select></div>
      <label class="field" style="cursor:pointer"><input type="checkbox" id="matrix-hide-nc" ${state.matrix.hideNativeCompose ? 'checked' : ''}> 隐藏 native-compose 上游模块</label>
      <div class="legend-chips">
        <span class="legend-chip"><i style="background:var(--accent)"></i>直接声明</span>
        <span class="legend-chip"><i style="background:var(--accent-2)"></i>隐式直接（插件注入）</span>
        <span class="legend-chip"><i style="background:var(--panel-3);border:1px solid var(--border)"></i>仅传递</span>
        <span class="legend-chip">空白 = 不在闭包</span>
      </div>
    </div>
    <div class="matrix-wrap" id="matrix-wrap">
      <canvas id="matrix-canvas" aria-label="模块与库依赖矩阵"></canvas>
    </div>`;
  const sel = $('#matrix-cat');
  if (state.matrix.category !== 'all' && cats.includes(`value="${state.matrix.category}"`)) sel.value = state.matrix.category;
  $('#matrix-search').addEventListener('input', e => { state.matrix.query = e.target.value; drawMatrix(); });
  $('#matrix-cat').addEventListener('change', e => { state.matrix.category = e.target.value; drawMatrix(); });
  $('#matrix-hide-nc').addEventListener('change', e => { state.matrix.hideNativeCompose = e.target.checked; drawMatrix(); });
  const cv = $('#matrix-canvas');
  cv.addEventListener('mousemove', onMatrixMove);
  cv.addEventListener('mouseleave', hideTip);
  cv.addEventListener('click', onMatrixClick);
  drawMatrix();
}

function drawMatrix() {
  const canvas = $('#matrix-canvas');
  if (!canvas) return;
  const wrap = $('#matrix-wrap');
  const q = (state.matrix.query || '').trim().toLowerCase();
  const rows = Object.values(MODULES).filter(m => Object.keys(m.platforms || {}).length > 0 && (!q || m.path.toLowerCase().includes(q) || moduleShort(m.path).toLowerCase().includes(q))).sort((a, b) => a.path.localeCompare(b.path));
  let cols = Object.values(LIBS).filter(l => {
    if (state.matrix.category !== 'all' && l.category !== state.matrix.category) return false;
    if (state.matrix.hideNativeCompose && l.category === 'native-compose') return false;
    return true;
  }).sort((a, b) => catIdx(a.category) - catIdx(b.category) || a.name.localeCompare(b.name) || a.group.localeCompare(b.group));

  const pal = isLight() ? {
    bg: '#ffffff', alt: '#f6f9fd', header: '#13203a', muted: '#65789b', rowText: '#364766', dimText: '#9aa9c3',
    trans: '#dbe7f5', impl: '#8b7cf6', expl: '#0284c7', grid: '#eef2f8', highlight: '#d97706'
  } : {
    bg: '#0e1626', alt: '#111b2e', header: '#e9f0ff', muted: '#7b8dae', rowText: '#b8c7e0', dimText: '#55678a',
    trans: '#1e2f4c', impl: '#7c6cf0', expl: '#38bdf8', grid: '#16233a', highlight: '#fbbf24'
  };

  const cellW = 14, cellH = 15, left = 236, top = 188, padR = 18, padB = 18;
  const W = Math.max(500, left + cols.length * cellW + padR);
  const H = Math.max(240, top + rows.length * cellH + padB);
  const dpr = window.devicePixelRatio || 1;
  canvas.width = Math.round(W * dpr);
  canvas.height = Math.round(H * dpr);
  canvas.style.width = W + 'px';
  canvas.style.height = H + 'px';
  const ctx = canvas.getContext('2d');
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  ctx.fillStyle = pal.bg;
  ctx.fillRect(0, 0, W, H);

  if (!rows.length || !cols.length) {
    ctx.fillStyle = pal.muted;
    ctx.font = '13px ' + getComputedStyle(document.body).fontFamily;
    ctx.fillText('没有符合筛选条件的模块或库', 32, 56);
    matrixRuntime = { rows, cols, rowsData: [], left, top, cellW, cellH, W, H, pal };
    return;
  }

  // row relations
  const rowsData = rows.map(m => {
    const decl = moduleDeclaredLibs[m.path] || new Set();
    const libs = new Set(), direct = new Set();
    const plats = state.platform === 'all' ? Object.keys(m.platforms) : (m.platforms[state.platform] ? [state.platform] : []);
    for (const p of plats) {
      const d = m.platforms[p];
      if (!d) continue;
      for (const l of d.libs) libs.add(l);
      for (const l of d.directLibs) direct.add(l);
    }
    const rel = new Map();
    for (const l of libs) rel.set(l, 1);
    for (const l of direct) rel.set(l, decl.has(l) ? 3 : 2);
    return { m, rel };
  });

  // row stripes
  for (let r = 0; r < rows.length; r++) {
    if (r % 2 === 1) { ctx.fillStyle = pal.alt; ctx.fillRect(left, top + r * cellH, cols.length * cellW, cellH); }
  }
  // header background area maybe
  // cells
  for (let r = 0; r < rows.length; r++) {
    const rel = rowsData[r].rel;
    for (let c = 0; c < cols.length; c++) {
      const v = rel.get(cols[c].id) || 0;
      if (!v) continue;
      ctx.fillStyle = v === 3 ? pal.expl : (v === 2 ? pal.impl : pal.trans);
      const x = left + c * cellW, y = top + r * cellH;
      ctx.fillRect(x + 0.5, y + 0.5, cellW - 2, cellH - 2);
    }
  }
  // selected column / row highlight
  const selCol = cols.findIndex(l => l.id === state.libraryId);
  if (selCol >= 0) {
    ctx.strokeStyle = pal.highlight;
    ctx.lineWidth = 1.4;
    ctx.strokeRect(left + selCol * cellW + 0.2, top - 1, cellW - 0.4, rows.length * cellH + 2);
  }
  const selRow = rows.findIndex(m => m.path === state.modulePath);
  if (selRow >= 0) {
    ctx.strokeStyle = pal.highlight;
    ctx.lineWidth = 1.2;
    ctx.strokeRect(left - 2, top + selRow * cellH + 0.2, cols.length * cellW + 4, cellH - 0.4);
  }

  // column labels (rotated)
  ctx.save();
  const mono = '"JetBrains Mono", Consolas, monospace';
  ctx.font = '10px ' + mono;
  ctx.textAlign = 'left';
  ctx.textBaseline = 'alphabetic';
  for (let c = 0; c < cols.length; c++) {
    const l = cols[c];
    const label = l.name.length > 30 ? l.name.slice(0, 29) + '…' : l.name;
    const x = left + c * cellW + cellW / 2;
    ctx.save();
    ctx.translate(x, top - 8);
    ctx.rotate(-Math.PI / 3);
    ctx.fillStyle = catHex(l.category);
    ctx.fillText(label, 0, 0);
    ctx.restore();
  }
  ctx.restore();

  // row labels
  ctx.font = '10.5px ' + getComputedStyle(document.body).fontFamily;
  ctx.textAlign = 'right';
  ctx.textBaseline = 'middle';
  function fitText(text, maxW) {
    if (ctx.measureText(text).width <= maxW) return text;
    let s = text;
    while (s.length > 3 && ctx.measureText(s + '…').width > maxW) s = s.slice(0, -1);
    return s + '…';
  }
  for (let r = 0; r < rows.length; r++) {
    const m = rows[r];
    ctx.fillStyle = m.tooling ? pal.dimText : pal.rowText;
    const label = fitText(moduleShort(m.path), left - 14);
    ctx.fillText(label, left - 8, top + r * cellH + cellH / 2 + 0.5);
  }
  // corner axis hint
  ctx.textAlign = 'left';
  ctx.textBaseline = 'alphabetic';
  ctx.font = '11px ' + getComputedStyle(document.body).fontFamily;
  ctx.fillStyle = pal.muted;
  ctx.fillText('模块 ↓', 10, 22);
  ctx.fillText('库 →', 10, 38);
  ctx.fillStyle = pal.dimText;
  ctx.font = '10px ' + mono;
  ctx.fillText(`${rows.length} 模块 × ${cols.length} 库 · 点击单元格查看库详情`, 10, 56);

  matrixRuntime = { rows, cols, rowsData, left, top, cellW, cellH, W, H, pal, canvas };
}

function matrixHit(e) {
  const rt = matrixRuntime;
  if (!rt) return null;
  const cvs = rt.canvas || $('#matrix-canvas');
  const rect = cvs.getBoundingClientRect();
  const scaleX = rt.W / rect.width, scaleY = rt.H / rect.height;
  const x = (e.clientX - rect.left) * scaleX;
  const y = (e.clientY - rect.top) * scaleY;
  if (x >= rt.left && y >= rt.top) {
    const c = Math.floor((x - rt.left) / rt.cellW);
    const r = Math.floor((y - rt.top) / rt.cellH);
    if (r >= 0 && r < rt.rows.length && c >= 0 && c < rt.cols.length) {
      const rel = rt.rowsData[r].rel.get(rt.cols[c].id) || 0;
      return { type: 'cell', r, c, rel };
    }
  } else if (x >= rt.left && y < rt.top && rt.cols.length) {
    const c = Math.floor((x - rt.left) / rt.cellW);
    if (c >= 0 && c < rt.cols.length) return { type: 'col', c };
  } else if (x < rt.left && y >= rt.top) {
    const r = Math.floor((y - rt.top) / rt.cellH);
    if (r >= 0 && r < rt.rows.length) return { type: 'row', r };
  }
  return null;
}

function onMatrixMove(e) {
  const rt = matrixRuntime;
  const hit = matrixHit(e);
  if (!hit || !rt) { hideTip(); return; }
  let html = '';
  if (hit.type === 'cell') {
    const row = rt.rows[hit.r], lib = rt.cols[hit.c];
    const relText = hit.rel === 3 ? '<span style="color:var(--accent)">构建脚本直接声明（直接依赖）</span>'
      : hit.rel === 2 ? '<span style="color:var(--accent-2)">隐式直接根（插件/工具链注入）</span>'
        : hit.rel === 1 ? '仅传递依赖（不在直接根）' : '不在该模块的依赖闭包中';
    html = `<b>${esc(moduleShort(row.path))}</b><br><span style="opacity:.7">${esc(row.path)}</span><hr style="border:none;border-top:1px solid var(--border-soft);margin:5px 0"><b>${esc(lib.group + ':' + lib.name)}</b>${lib.version ? ' <span style="opacity:.7">v' + esc(lib.version) + '</span>' : ''}<br>${relText}`;
  } else if (hit.type === 'col') {
    const lib = rt.cols[hit.c];
    html = `<b>${esc(lib.group + ':' + lib.name)}</b><br>${esc(CAT_LABEL[lib.category] || lib.category)}${lib.version ? ' · v' + esc(lib.version) : ''}<br>${lib.usedCount} 个模块使用 · 移除后残留 ${lib.residualCount}<br><span style="opacity:.65">点击查看库详情</span>`;
  } else if (hit.type === 'row') {
    const row = rt.rows[hit.r];
    html = `<b>${esc(moduleShort(row.path))}</b><br><span style="opacity:.7">${esc(row.path)}</span><br>${moduleClosureCount(row)} 个库（全部平台合并）<br><span style="opacity:.65">点击查看模块详情</span>`;
  }
  showTip(html, e.clientX, e.clientY);
}

function onMatrixClick(e) {
  const hit = matrixHit(e);
  if (!hit) return;
  if (hit.type === 'cell' && hit.rel > 0) openLibrary(matrixRuntime.cols[hit.c].id);
  else if (hit.type === 'col') openLibrary(matrixRuntime.cols[hit.c].id);
  else if (hit.type === 'row') openModule(matrixRuntime.rows[hit.r].path, state.platform === 'all' ? 'all' : state.platform);
}

// =====================================================================
// BOOT
// =====================================================================
function renderView() {
  hideTip();
  renderChrome();
  const view = $('#view');
  if (state.view === 'overview') {
    view.innerHTML = renderOverview();
  } else if (state.view === 'modules') {
    renderModulesView();
  } else if (state.view === 'libraries') {
    renderLibrariesView();
  } else if (state.view === 'graph') {
    renderGraphView();
  } else if (state.view === 'matrix') {
    renderMatrixView();
  } else {
    state.view = 'overview';
    view.innerHTML = renderOverview();
  }
}

function parseHash() {
  let h = location.hash || '';
  if (!h.startsWith('#/')) return;
  try { h = decodeURIComponent(h.slice(2)); } catch (e) { return; }
  const parts = h.split('/');
  const v = parts[0];
  if (['overview', 'modules', 'libraries', 'graph', 'matrix'].includes(v)) state.view = v;
  if (v === 'modules' && parts[1] && MODULES[parts[1]]) state.modulePath = parts[1];
  if (v === 'libraries' && parts[1] && LIBS[parts[1]]) state.libraryId = parts[1];
  if (v === 'graph' && parts[1] && parts[2]) {
    if (parts[1] === 'library' && LIBS[parts[2]]) { state.graph.type = 'library'; state.graph.focal = parts[2]; }
    else if (parts[1] === 'module' && MODULES[parts[2]]) { state.graph.type = 'module'; state.graph.focal = parts[2]; }
  }
}

function initApp() {
  applyTheme();
  parseHash();
  renderChrome();
  $('#theme-btn').addEventListener('click', () => {
    state.theme = state.theme === 'light' ? 'dark' : 'light';
    localStorage.setItem('depmap-theme', state.theme);
    applyTheme();
    if (state.view === 'matrix') drawMatrix();
  });
  $('#nav').addEventListener('click', e => {
    const b = e.target.closest('[data-nav]');
    if (b) go(b.dataset.nav);
  });
  $('#platform-filter').addEventListener('click', e => {
    const b = e.target.closest('[data-platform]');
    if (!b) return;
    state.platform = b.dataset.platform;
    state.modulePlat = 'auto';
    hideTip();
    renderChrome();
    renderView();
  });
  $('#view').addEventListener('click', handleViewClick);
  renderView();
}

if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', initApp);
else initApp();
