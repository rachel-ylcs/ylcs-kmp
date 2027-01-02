import json, glob, os, collections

def find_root():
    env = os.environ.get('DEPMAP_ROOT')
    if env:
        return os.path.abspath(env)
    p = os.path.abspath(os.path.dirname(__file__))
    while True:
        if os.path.isfile(os.path.join(p, 'settings.gradle.kts')):
            return p
        parent = os.path.dirname(p)
        if parent == p:
            raise RuntimeError('Cannot locate repository root (settings.gradle.kts)')
        p = parent

ROOT = find_root()
CACHE = os.path.abspath(os.environ.get('DEPMAP_CACHE') or os.path.join(ROOT, 'outputs', 'dependency-map-cache'))
os.makedirs(CACHE, exist_ok=True)

declared_data = json.load(open(os.path.join(CACHE, 'declared.json'), encoding='utf-8'))
catalog = declared_data['catalog']
parsed = declared_data['parsed']
MAIN_PROJECTS = set(parsed.keys())

PLATFORM_BY_CONFIG = {
    'androidCompileClasspath': 'android',
    'debugCompileClasspath': 'android',
    'releaseCompileClasspath': 'android',
    'desktopCompileClasspath': 'jvm',
    'compileClasspath': 'jvm',
    'jsCompileClasspath': 'js',
    'wasmJsCompileClasspath': 'wasmJs',
    'windowsCompileKlibraries': 'win',
    'mingwX64CompileKlibraries': 'win',
    'linuxCompileKlibraries': 'linux',
    'macosCompileKlibraries': 'macos',
    'iosArm64CompileKlibraries': 'ios',
    'ohosArm64CompileKlibraries': 'harmony',
}
PLATFORMS = ['android', 'jvm', 'js', 'wasmJs', 'win', 'linux', 'macos', 'ios', 'harmony']
PLATFORM_LABEL = {
    'android': 'Android', 'jvm': 'Desktop JVM', 'js': 'Web JS', 'wasmJs': 'Web Wasm',
    'win': 'Native Compose · Windows', 'linux': 'Native Compose · Linux', 'macos': 'Native Compose · macOS',
    'ios': 'iOS', 'harmony': 'HarmonyOS',
}
NATIVE_DESKTOP_PLATS = {'win', 'linux', 'macos'}

raw = {}
for f in glob.glob(os.path.join(CACHE, 'raw', '*.json')):
    d = json.load(open(f, encoding='utf-8'))
    raw[d['path']] = d

# merge Harmony workspace ohosArm64 resolution into root project data
raw_h_dir = os.path.join(CACHE, 'raw_harmony')
if os.path.isdir(raw_h_dir):
    for f in glob.glob(os.path.join(raw_h_dir, '*.json')):
        hd = json.load(open(f, encoding='utf-8'))
        cfg = hd.get('configs', {}).get('ohosArm64CompileKlibraries')
        if cfg is None:
            continue
        path = hd['path']
        if path not in raw:
            raw[path] = {'path': path, 'name': hd.get('name', path), 'configs': {}, 'errors': [], 'allConfigurations': []}
        raw[path]['configs']['ohosArm64CompileKlibraries'] = cfg

# collect external artifact (group, module)
artifacts = set()
for d in raw.values():
    for cn, c in d['configs'].items():
        if PLATFORM_BY_CONFIG.get(cn) is None: continue
        for n in c['nodes'].values():
            if n['kind'] == 'external':
                artifacts.add((n['group'], n['module']))

platform_suffixes = ['-wasm-js', '-wasmJs', '-js', '-jvm', '-android', '-desktop', '-awt',
                     '-iosarm64', '-iosx64', '-iossimulatorarm64', '-linuxx64', '-linuxarm64',
                     '-macosarm64', '-macosx64', '-mingwx64', '-ohosarm64', '-androidnativearm64', '-androidnativex64']

def logical_module(group, module):
    if module.endswith('-bom'):
        return None
    for suf in platform_suffixes:
        if module.endswith(suf):
            base = module[:-len(suf)]
            if (group, base) in artifacts:
                return base
    return module

def classify(group, module):
    if group.startswith('org.jetbrains.kotlinx'):
        cat = 'kotlinx'
        if module.startswith('kotlinx-coroutines'): sub = 'coroutines'
        elif module.startswith('kotlinx-serialization'): sub = 'serialization'
        elif module.startswith('kotlinx-io'): sub = 'io'
        elif module.startswith('kotlinx-datetime'): sub = 'datetime'
        elif module.startswith('atomicfu'): sub = 'atomicfu'
        elif module.startswith('kotlinx-browser'): sub = 'browser'
        elif module.startswith('kotlinx-benchmark'): sub = 'benchmark'
        elif module.startswith('kotlinx-collections'): sub = 'collections'
        else: sub = 'other'
    elif group.startswith('org.jetbrains.kotlin'):
        cat = 'kotlin'
        if module.startswith('kotlin-stdlib'): sub = 'stdlib'
        elif module == 'kotlin-dom-api-compat': sub = 'dom'
        elif module == 'kotlin-test': sub = 'test'
        else: sub = 'other'
    elif group.startswith('androidx.'):
        cat = 'androidx'
        if '.compose' in group: sub = 'compose'
        elif group.startswith('androidx.lifecycle'): sub = 'lifecycle'
        elif group.startswith('androidx.media3'): sub = 'media3'
        elif 'navigation' in group: sub = 'navigation'
        elif group.startswith('androidx.activity'): sub = 'activity'
        elif group.startswith('androidx.savedstate'): sub = 'savedstate'
        elif group.startswith('androidx.annotation'): sub = 'annotation'
        elif group.startswith('androidx.collection'): sub = 'collection'
        else: sub = group.split('.')[1]
    elif group.startswith('org.jetbrains.compose') or group.startswith('org.jetbrains.androidx') or group.startswith('org.jetbrains.skiko'):
        cat = 'compose'
        if group.startswith('org.jetbrains.skiko'): sub = 'skiko'
        elif group.startswith('org.jetbrains.androidx'): sub = group.split('.')[2] if len(group.split('.')) > 2 else 'androidx'
        else: sub = group.split('.')[2] if len(group.split('.')) > 2 else 'other'
    elif group == 'io.ktor' or group.startswith('io.ktor.'):
        cat = 'ktor'
        sub = module.split('-')[1] if '-' in module else module
    elif group.startswith('org.jetbrains'):
        cat = 'jetbrains-other'
        sub = group
    elif group == 'native-compose':
        cat = 'native-compose'
        sub = 'native-compose'
    else:
        cat = 'thirdparty'
        sub = group
    return cat, sub

# ---- Harmony local adapted projects -> upstream Maven coordinates ----
catalog_version = {}
for e in catalog.values():
    if e.get('version'):
        catalog_version.setdefault(e['module'], e['version'])

HARMONY_PORTS = {
    'jetbrains-annotations': ('org.jetbrains', 'annotations'),
    'skiko': ('org.jetbrains.skiko', 'skiko'),
    'skiko-skottie': ('org.jetbrains.skiko', 'skiko-skottie'),
    'components-resources': ('org.jetbrains.compose.components', 'components-resources'),
    'compose-runtime': ('androidx.compose.runtime', 'runtime'),
    'runtime-annotation': ('androidx.compose.runtime', 'runtime-annotation'),
    'runtime-saveable': ('androidx.compose.runtime', 'runtime-saveable'),
    'runtime-retain': ('androidx.compose.runtime', 'runtime-retain'),
    'annotation': ('androidx.annotation', 'annotation'),
    'collection': ('androidx.collection', 'collection'),
    'graphics-shapes': ('androidx.graphics', 'graphics-shapes'),
    'window-core': ('androidx.window', 'window-core'),
    'savedstate': ('androidx.savedstate', 'savedstate'),
    'savedstate-compose': ('androidx.savedstate', 'savedstate-compose'),
    'navigationevent': ('androidx.navigationevent', 'navigationevent'),
    'navigationevent-compose': ('androidx.navigationevent', 'navigationevent-compose'),
    'navigation3-runtime': ('androidx.navigation3', 'navigation3-runtime'),
    'navigation3-ui': ('org.jetbrains.androidx.navigation3', 'navigation3-ui'),
    'adaptive': ('org.jetbrains.compose.material3.adaptive', 'adaptive'),
    'adaptive-layout': ('org.jetbrains.compose.material3.adaptive', 'adaptive-layout'),
    'adaptive-navigation': ('org.jetbrains.compose.material3.adaptive', 'adaptive-navigation'),
    'adaptive-navigation3': ('org.jetbrains.compose.material3.adaptive', 'adaptive-navigation3'),
    'material': ('org.jetbrains.compose.material', 'material'),
    'material-ripple': ('org.jetbrains.compose.material', 'material-ripple'),
    'material3': ('org.jetbrains.compose.material3', 'material3'),
    'material3-ripple': ('org.jetbrains.compose.material3', 'material3-ripple'),
    'material3-window-size-class': ('org.jetbrains.compose.material3', 'material3-window-size-class'),
    'material3-adaptive-navigation-suite': ('org.jetbrains.compose.material3', 'material3-adaptive-navigation-suite'),
}

def harmony_port_coord(project_path):
    name = project_path.lstrip(':')
    if name in HARMONY_PORTS:
        return HARMONY_PORTS[name]
    if name.startswith('lifecycle-'): return ('androidx.lifecycle', name)
    if name.startswith('ktor-'): return ('io.ktor', name)
    if name.startswith('kotlinx-') or name == 'atomicfu': return ('org.jetbrains.kotlinx', name)
    if name.startswith('ui-') or name == 'ui': return ('org.jetbrains.compose.ui', name)
    if name.startswith('foundation'): return ('org.jetbrains.compose.foundation', name)
    if name.startswith('animation'): return ('org.jetbrains.compose.animation', name)
    if name.startswith('material'): return ('org.jetbrains.compose.material3', name)
    return None

libs = {}

def ensure_ext_lib(group, module):
    lm = logical_module(group, module)
    if lm is None:
        return None
    lid = 'lib:' + group + ':' + lm
    if lid not in libs:
        cat, sub = classify(group, lm)
        libs[lid] = {
            'id': lid, 'group': group, 'name': lm, 'category': cat, 'sub': sub,
            'resolved': False, 'pseudo': False,
            'artifacts': set(), 'versions': collections.Counter(), 'platforms': set(),
            'declaredBy': [], 'aliases': set(), 'harmonyPorts': set(),
        }
    return lid

def ensure_pseudo_lib(path, plat=None):
    name = path.lstrip(':')
    lid = 'lib:native-compose:' + name
    if lid not in libs:
        libs[lid] = {
            'id': lid, 'group': 'native-compose', 'name': name, 'category': 'native-compose', 'sub': 'native-compose',
            'resolved': True, 'pseudo': False,
            'artifacts': set(), 'versions': collections.Counter(), 'platforms': set(),
            'declaredBy': [], 'aliases': set(), 'harmonyPorts': set(),
        }
    if plat:
        libs[lid]['platforms'].add(plat)
    return lid

def ensure_harmony_port_lib(project_path):
    coord = harmony_port_coord(project_path)
    if coord is None:
        # unknown adapted project: keep as local harmony-port pseudo lib
        name = project_path.lstrip(':')
        lid = 'lib:harmony-port:' + name
        if lid not in libs:
            libs[lid] = {
                'id': lid, 'group': 'harmony-port', 'name': name, 'category': 'native-compose', 'sub': 'harmony-port',
                'resolved': True, 'pseudo': False,
                'artifacts': set(), 'versions': collections.Counter(), 'platforms': set(),
                'declaredBy': [], 'aliases': set(), 'harmonyPorts': {project_path},
            }
        libs[lid]['platforms'].add('harmony')
        return lid
    group, name = coord
    lid = 'lib:' + group + ':' + name
    if lid not in libs:
        cat, sub = classify(group, name)
        libs[lid] = {
            'id': lid, 'group': group, 'name': name, 'category': cat, 'sub': sub,
            'resolved': True, 'pseudo': False,
            'artifacts': set(), 'versions': collections.Counter(), 'platforms': set(),
            'declaredBy': [], 'aliases': set(), 'harmonyPorts': set(),
        }
        ver = catalog_version.get(group + ':' + name)
        if ver:
            # only for display; count weight low so real artifact versions win
            libs[lid]['versions'][ver] += 1
    libs[lid]['harmonyPorts'].add(project_path)
    libs[lid]['platforms'].add('harmony')
    return lid

# ---- process raw configs ----
module_plat = collections.defaultdict(dict)
lib_used = collections.defaultdict(set)
lib_direct = collections.defaultdict(set)
lib_residual = collections.defaultdict(set)
plat_lib_edges = {p: set() for p in PLATFORMS}
unknown_ports = collections.Counter()

for path, d in raw.items():
    if path not in MAIN_PROJECTS: continue
    for cn, c in d['configs'].items():
        plat = PLATFORM_BY_CONFIG.get(cn)
        if plat is None: continue
        nodes = c['nodes']
        key_of = {}
        for nid, n in nodes.items():
            if nid == 'root':
                key_of[nid] = 'root'; continue
            k = None
            if n['kind'] == 'project':
                p = n['path']
                if p == ':':
                    k = None
                elif p in MAIN_PROJECTS:
                    k = 'project:' + p
                elif plat == 'harmony':
                    k = ensure_harmony_port_lib(p)
                elif plat in NATIVE_DESKTOP_PLATS:
                    k = ensure_pseudo_lib(p, plat)
                else:
                    unknown_ports[(plat, p)] += 1
                    k = ensure_pseudo_lib(p, plat)
            elif n['kind'] == 'external':
                k = ensure_ext_lib(n['group'], n['module'])
                if k:
                    libs[k]['resolved'] = True
                    libs[k]['artifacts'].add(n['group'] + ':' + n['module'])
                    libs[k]['versions'][n['version']] += 1
                    libs[k]['platforms'].add(plat)
            key_of[nid] = k
        adj = collections.defaultdict(set)
        direct = set()
        pairs = set()
        for fr, to, is_direct in c['edges']:
            a = key_of.get(fr); b = key_of.get(to)
            if b is None: continue
            if fr == 'root':
                direct.add(b)
            elif a is not None and a != b:
                adj[a].add(b)
                if a.startswith('lib:') and b.startswith('lib:'):
                    pairs.add((a, b))
        reach = set()
        seen = set(direct)
        q = list(direct)
        while q:
            cur = q.pop()
            if cur.startswith('lib:'):
                reach.add(cur)
            for nxt in adj.get(cur, ()):
                if nxt not in seen:
                    seen.add(nxt); q.append(nxt)
        slot = module_plat[path].setdefault(plat, {'direct': set(), 'reach': set(), 'configs': [], 'pairs': set()})
        slot['direct'] |= direct
        slot['reach'] |= reach
        slot['configs'].append(cn)
        slot['pairs'] |= pairs
        reach_libs = {x for x in reach if x.startswith('lib:')}
        for l in reach_libs:
            lib_used[l].add((path, plat))
        for l in direct:
            if l.startswith('lib:'):
                lib_direct[l].add((path, plat))
        for a, b in pairs:
            if a in reach_libs and b in reach_libs:
                plat_lib_edges[plat].add((a, b))

if unknown_ports:
    print('WARN unknown project components:', unknown_ports.most_common(10))

# aggregate carriers / residual per module-platform
lib_carrier_modules = collections.defaultdict(lambda: collections.defaultdict(set))
for path, pm in module_plat.items():
    for plat, slot in pm.items():
        reach_libs = {x for x in slot['reach'] if x.startswith('lib:')}
        for a, b in slot['pairs']:
            if a in reach_libs and b in reach_libs:
                lib_carrier_modules[b][a].add(path)
                lib_residual[b].add((path, plat))

print('libs', len(libs), 'modules with platform data', len(module_plat))
print('used pairs', sum(len(v) for v in lib_used.values()), 'residual pairs', sum(len(v) for v in lib_residual.values()))

# ---- declared mapping ----
def lib_id_for_coord(group, module):
    lm = logical_module(group, module)
    if lm is None: return None
    lid = 'lib:' + group + ':' + lm
    if lid not in libs:
        ensure_ext_lib(group, module)
    return lid

alias_to_lib = {}
for alias, e in catalog.items():
    group, name = e['module'].split(':', 1)
    if group == 'npm': continue
    lid = lib_id_for_coord(group, name)
    if lid:
        alias_to_lib[alias] = lid

module_declared = {}
for path, info in parsed.items():
    entries = []
    for ss, es in info['sources'].items():
        if 'Test' in ss or ss == 'test': continue
        for e in es:
            if e['type'] == 'lib':
                lid = alias_to_lib.get(e['alias'])
                if lid is None: continue
                entries.append({'kind': 'lib', 'id': lid, 'alias': e['alias'], 'scope': e['scope'], 'coord': e['module'], 'sourceSet': ss})
                libs[lid]['declaredBy'].append({'module': path, 'sourceSet': ss, 'scope': e['scope'], 'alias': e['alias']})
                libs[lid]['aliases'].add(e['alias'])
            elif e['type'] == 'project':
                entries.append({'kind': 'project', 'id': 'project:' + e['path'], 'scope': e['scope'], 'sourceSet': ss})
            elif e['type'] == 'npm':
                entries.append({'kind': 'npm', 'raw': e['raw'], 'scope': e['scope'], 'sourceSet': ss})
    module_declared[path] = entries

catalog_used = collections.defaultdict(list)
for path, info in parsed.items():
    for ss, es in info['sources'].items():
        for e in es:
            if e['type'] == 'lib':
                catalog_used[e['alias']].append({'module': path, 'sourceSet': ss, 'test': ('Test' in ss or ss == 'test'), 'scope': e['scope']})

for path in MAIN_PROJECTS:
    if path not in module_plat:
        module_plat[path] = {}

# ---- modules ----
modules = {}
for path in sorted(MAIN_PROJECTS):
    info = parsed[path]
    decl = module_declared.get(path, [])
    decl_lib_ids = {e['id'] for e in decl if e['kind'] == 'lib'}
    plats = {}
    for plat in PLATFORMS:
        slot = module_plat[path].get(plat)
        if not slot: continue
        direct = sorted(slot['direct'])
        direct_libs = sorted(x for x in direct if x.startswith('lib:'))
        direct_projects = sorted(x for x in direct if x.startswith('project:'))
        reach_libs = sorted(x for x in slot['reach'] if x.startswith('lib:'))
        reach_projects = sorted(x for x in slot['reach'] if x.startswith('project:') and x != 'project:' + path)
        implicit_direct = sorted(x for x in direct_libs if x not in decl_lib_ids)
        plats[plat] = {
            'configs': slot['configs'],
            'direct': direct,
            'directLibs': direct_libs,
            'directProjects': direct_projects,
            'implicitDirect': implicit_direct,
            'libs': reach_libs,
            'projects': reach_projects,
        }
    plugins = info['plugins']
    is_tooling = path.startswith(':ylcs-module:lint') or path.startswith(':ylcs-module:build-tool') or path.startswith(':ylcs-module:dokka') or path.startswith(':ylcs-module:benchmark')
    entry = {
        'path': path,
        'name': path.split(':')[-1],
        'segments': path.lstrip(':').split(':'),
        'plugins': plugins,
        'declared': decl,
        'platforms': plats,
        'hasCompose': 'composeMultiplatform' in plugins or 'composeCompiler' in plugins,
        'tooling': is_tooling,
        'unresolvedNote': (not plats),
    }
    if not plats and decl:
        direct_libs = sorted({e['id'] for e in decl if e['kind'] == 'lib'})
        direct_projs = sorted({e['id'][len('project:'):] for e in decl if e['kind'] == 'project'})
        entry['inferred'] = {'directLibs': direct_libs, 'directProjects': direct_projs, 'libs': [], 'projects': []}
    modules[path] = entry

# inferred closure
def expand_closure(direct_libs, direct_projs):
    libs_set = set(direct_libs)
    seen_proj = set()
    stack = list(direct_projs)
    while stack:
        pr = stack.pop()
        if pr in seen_proj: continue
        seen_proj.add(pr)
        m = modules.get(pr)
        if not m: continue
        for pl in m['platforms'].values():
            libs_set.update(pl['libs'])
            stack.extend(pl['projects'])
        for e in m['declared']:
            if e['kind'] == 'lib': libs_set.add(e['id'])
            elif e['kind'] == 'project': stack.append(e['id'][len('project:'):])
    return sorted(libs_set), sorted(seen_proj)

for path, m in modules.items():
    if m.get('inferred'):
        ls, ps = expand_closure(m['inferred']['directLibs'], m['inferred']['directProjects'])
        m['inferred']['libs'] = ls
        m['inferred']['projects'] = ps

# ---- lib aggregates ----
lib_used_modules = collections.defaultdict(set)
lib_direct_modules = collections.defaultdict(set)
lib_residual_modules = collections.defaultdict(set)
lib_implicit_direct_modules = collections.defaultdict(set)
lib_used_plats = collections.defaultdict(lambda: collections.defaultdict(set))
lib_direct_plats = collections.defaultdict(lambda: collections.defaultdict(set))
lib_residual_plats = collections.defaultdict(lambda: collections.defaultdict(set))

for path, m in modules.items():
    for plat, p in m['platforms'].items():
        for l in p['libs']:
            lib_used_modules[l].add(path); lib_used_plats[l][plat].add(path)
        for l in p['directLibs']:
            lib_direct_modules[l].add(path); lib_direct_plats[l][plat].add(path)
        for l in p['implicitDirect']:
            lib_implicit_direct_modules[l].add(path)

for l, pairs in lib_residual.items():
    for path, plat in pairs:
        lib_residual_modules[l].add(path); lib_residual_plats[l][plat].add(path)

libs_out = {}
for lid, info in sorted(libs.items()):
    if not info['resolved'] and not info['declaredBy'] and not info['platforms'] and not info['harmonyPorts']:
        continue
    versions = info['versions']
    primary = None
    # prefer real artifact/maven counts;.version Counter includes port catalog weight 1 as fallback
    if versions:
        # prefer versions that are not just from harmony port pseudo-version: if only one version keep
        primary = versions.most_common(1)[0][0]
    seen = set(); db = []
    for e in info['declaredBy']:
        k = (e['module'], e['sourceSet'], e['scope'])
        if k in seen: continue
        seen.add(k); db.append(e)
    carriers = [{'parent': p, 'count': len(v), 'modules': sorted(v)} for p, v in sorted(lib_carrier_modules.get(lid, {}).items(), key=lambda kv: -len(kv[1]))]
    libs_out[lid] = {
        'id': lid, 'group': info['group'], 'name': info['name'],
        'category': info['category'], 'sub': info['sub'],
        'version': primary, 'versions': sorted(versions.keys(), key=lambda v: -versions[v]),
        'artifacts': sorted(info['artifacts']),
        'platforms': sorted(info['platforms'], key=lambda x: PLATFORMS.index(x) if x in PLATFORMS else 99),
        'resolved': info['resolved'],
        'declaredBy': db,
        'aliases': sorted(info['aliases']),
        'harmonyPorts': sorted(info['harmonyPorts']),
        'usedCount': len(lib_used_modules[lid]),
        'directCount': len(lib_direct_modules[lid]),
        'residualCount': len(lib_residual_modules[lid]),
        'implicit': len(db) == 0,
        'implicitDirectModules': sorted(lib_implicit_direct_modules[lid]),
        'usedByPlatform': {p: len(v) for p, v in lib_used_plats[lid].items()},
        'directByPlatform': {p: len(v) for p, v in lib_direct_plats[lid].items()},
        'residualByPlatform': {p: len(v) for p, v in lib_residual_plats[lid].items()},
        'residual': sorted(path + '|' + plat for path, plat in lib_residual.get(lid, set())),
        'carriers': carriers,
    }

catalog_out = {}
for alias, e in catalog.items():
    uses = catalog_used.get(alias, [])
    catalog_out[alias] = {
        'alias': alias, 'module': e['module'], 'version': e['version'],
        'id': alias_to_lib.get(alias),
        'used': [u for u in uses if not u['test']],
        'usedTest': [u for u in uses if u['test']],
    }

platform_lib_edges_out = {}
for p in PLATFORMS:
    platform_lib_edges_out[p] = sorted([a, b] for a, b in plat_lib_edges[p] if a in libs_out and b in libs_out)

meta = {
    'platforms': [
        {'id': 'android', 'label': PLATFORM_LABEL['android'], 'short': 'Android', 'note': 'androidCompileClasspath（含 Android 应用的 debug/release 配置）'},
        {'id': 'jvm', 'label': PLATFORM_LABEL['jvm'], 'short': 'JVM', 'note': 'desktopCompileClasspath / compileClasspath'},
        {'id': 'js', 'label': PLATFORM_LABEL['js'], 'short': 'JS', 'note': 'jsCompileClasspath'},
        {'id': 'wasmJs', 'label': PLATFORM_LABEL['wasmJs'], 'short': 'Wasm', 'note': 'wasmJsCompileClasspath'},
        {'id': 'win', 'label': PLATFORM_LABEL['win'], 'short': 'Win', 'note': 'windowsCompileKlibraries / mingwX64CompileKlibraries（Native Compose）'},
        {'id': 'linux', 'label': PLATFORM_LABEL['linux'], 'short': 'Linux', 'note': 'linuxCompileKlibraries（Native Compose）'},
        {'id': 'macos', 'label': PLATFORM_LABEL['macos'], 'short': 'macOS', 'note': 'macosCompileKlibraries（Native Compose）'},
        {'id': 'ios', 'label': PLATFORM_LABEL['ios'], 'short': 'iOS', 'note': 'iosArm64CompileKlibraries'},
        {'id': 'harmony', 'label': PLATFORM_LABEL['harmony'], 'short': 'Harmony', 'note': 'ohosArm64CompileKlibraries（Harmony 独立工作区实际解析，上游库显示为本地适配工程）'},
    ],
    'notResolved': [],
    'counts': {
        'modules': len([m for m in modules.values() if not m['tooling']]),
        'modulesTotal': len(modules),
        'libs': len(libs_out),
        'resolvedLibs': len([l for l in libs_out.values() if l['resolved']]),
        'platformEdges': {p: len(platform_lib_edges_out[p]) for p in PLATFORMS},
    },
    'notes': '数据由 Gradle 离线解析（根工程 + Harmony 独立工作区）与 build.gradle.kts 静态解析合并生成；平台制品已按逻辑库折叠，BOM 约束已剔除；Native Compose 与 Harmony 的本地适配工程归并到对应上游逻辑库（Native Compose 保留为独立上游类别）。',
}

data = {
    'meta': meta,
    'modules': modules,
    'libs': libs_out,
    'catalog': catalog_out,
    'platformLibEdges': platform_lib_edges_out,
}
outpath = os.path.join(CACHE, 'data.json')
json.dump(data, open(outpath, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
print('wrote', outpath, round(os.path.getsize(outpath) / 1024 / 1024, 2), 'MB')

# ---- stats ----
print('\n=== modules per platform ===')
for p in PLATFORMS:
    print(p, sum(1 for m in modules.values() if p in m['platforms']))
print('\n=== modules without platforms ===')
print([(p, bool(m.get('inferred'))) for p, m in modules.items() if not m['platforms']])
print('\n=== harmony port libs sample ===')
for lid, l in libs_out.items():
    if l['harmonyPorts']:
        print(lid, l['harmonyPorts'], l['category'], l['version'], l['platforms'], l['usedCount'])
print('\n=== key libs residual ===')
for key in ['kotlinx-browser', 'kotlinx-io-core', 'kotlinx-datetime', 'kotlinx-coroutines-core']:
    for lid, l in libs_out.items():
        if l['name'] == key and l['group'].startswith('org.jetbrains.kotlin'):
            print(lid, 'used', l['usedCount'], 'direct', l['directCount'], 'residual', l['residualCount'], 'plats', l['platforms'], 'ports', l['harmonyPorts'])
            print('  carriers', [(c['parent'], c['count']) for c in l['carriers'][:5]])
