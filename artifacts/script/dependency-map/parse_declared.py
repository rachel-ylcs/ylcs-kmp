import json, glob, os, re, sys, tomllib, collections

def _find_root():
    env = os.environ.get('DEPMAP_ROOT')
    if env:
        return os.path.abspath(env)
    p = os.path.abspath(os.path.dirname(__file__))
    while os.path.dirname(p) != p:
        if os.path.isfile(os.path.join(p, 'settings.gradle.kts')):
            return p
        p = os.path.dirname(p)
    raise RuntimeError('Cannot locate repository root (settings.gradle.kts)')

ROOT = _find_root()
CACHE = os.path.abspath(os.environ.get('DEPMAP_CACHE') or os.path.join(ROOT, 'outputs', 'dependency-map-cache'))
os.makedirs(CACHE, exist_ok=True)

# ---------- helpers ----------
def camel(seg):
    parts = seg.split('-')
    return parts[0] + ''.join(p[:1].upper() + p[1:] for p in parts[1:])

def parse_catalog():
    with open(os.path.join(ROOT, 'libs.versions.toml'), 'rb') as f:
        data = tomllib.load(f)
    versions = data.get('versions', {})
    libs = {}
    for alias, v in data.get('libraries', {}).items():
        if isinstance(v, str):
            mod = v
            ver = None
        else:
            mod = v['module']
            ver = v.get('version')
            if isinstance(ver, dict):
                ver = ver.get('strictly') or ver.get('require') or ver.get('ref')
                ver = versions.get(ver) if ver in versions else ver
            elif isinstance(ver, str) and ver in versions:
                ver = versions[ver]
        group, name = mod.split(':', 1)
        libs[alias] = {'alias': alias, 'module': mod, 'group': group, 'name': name, 'version': ver}
    return libs

def strip_comments(text):
    # remove // comments outside strings (simple enough: build scripts don't have // inside strings except URLs in actions)
    out = []
    for line in text.split('\n'):
        idx = None
        in_str = False
        i = 0
        while i < len(line):
            ch = line[i]
            if ch == '"' and (i == 0 or line[i-1] != '\\'):
                in_str = not in_str
            elif not in_str and ch == '/' and i + 1 < len(line) and line[i+1] == '/':
                idx = i
                break
            i += 1
        out.append(line[:idx] if idx is not None else line)
    return '\n'.join(out)

def find_matching(text, start, open_ch, close_ch):
    depth = 0
    i = start
    in_str = False
    while i < len(text):
        ch = text[i]
        if ch == '"' and (i == 0 or text[i-1] != '\\'):
            in_str = not in_str
        elif not in_str:
            if ch == open_ch: depth += 1
            elif ch == close_ch:
                depth -= 1
                if depth == 0: return i
        i += 1
    return -1

def split_args(s):
    args, depth, cur, in_str = [], 0, [], False
    for ch in s:
        if ch == '"':
            in_str = not in_str
        if not in_str:
            if ch in '([{': depth += 1
            elif ch in ')]}': depth -= 1
            elif ch == ',' and depth == 0:
                args.append(''.join(cur).strip()); cur = []; continue
        cur.append(ch)
    if ''.join(cur).strip(): args.append(''.join(cur).strip())
    return args

def parse_build(path, catalog, proj_by_accessor):
    text = strip_comments(open(path, encoding='utf-8').read())
    info = {'plugins': [], 'sources': {}, 'parse_errors': []}
    for m in re.finditer(r'\binstall\s*\(', text):
        end = find_matching(text, m.end()-1, '(', ')')
        if end < 0: continue
        inner = text[m.end():end]
        info['plugins'] = [x.split('.')[-1] for x in re.findall(r'libs\.plugins\.([a-zA-Z0-9_.]+)', inner)]
    # sources blocks (there may be one; collect all)
    for sm in re.finditer(r'\bsources\s*\{', text):
        end = find_matching(text, sm.end()-1, '{', '}')
        if end < 0: continue
        block = text[sm.end():end]
        # top-level source set blocks within sources block
        i = 0
        while i < len(block):
            m = re.search(r'\b([A-Za-z_][A-Za-z0-9_]*)\s*\{', block[i:])
            if not m: break
            name = m.group(1)
            bstart = i + m.end() - 1
            bend = find_matching(block, bstart, '{', '}')
            if bend < 0: break
            inner = block[bstart+1:bend]
            # skip nested sources blocks like test { ... }? treat any block; standard names end Main/Test or main/test
            if re.search(r'\blib\s*\(', inner):
                entries = info['sources'].setdefault(name, [])
                for lm in re.finditer(r'\blib\s*\(', inner):
                    lend = find_matching(inner, lm.end()-1, '(', ')')
                    if lend < 0: continue
                    args = split_args(inner[lm.end():lend])
                    is_export = False
                    for a in args:
                        if a == 'ExportLib':
                            is_export = True
                        elif a.startswith('libs.'):
                            alias = a[len('libs.'):].replace('.', '-')
                            if alias not in catalog:
                                info['parse_errors'].append(f'unknown alias {alias}')
                            else:
                                e = catalog[alias]
                                entries.append({'type': 'lib', 'alias': alias, 'module': e['module'], 'group': e['group'], 'name': e['name'], 'version': e['version'], 'scope': 'api' if is_export else 'implementation'})
                        elif a.startswith('projects.'):
                            acc = a[len('projects.'):]
                            if acc not in proj_by_accessor:
                                info['parse_errors'].append(f'unknown project {acc}')
                            else:
                                entries.append({'type': 'project', 'path': proj_by_accessor[acc], 'scope': 'api' if is_export else 'implementation'})
                        elif a.startswith('npm('):
                            entries.append({'type': 'npm', 'raw': a, 'scope': 'api' if is_export else 'implementation'})
                        else:
                            info['parse_errors'].append(f'unparsed arg {a}')
            i = bend + 1
    return info

# ---------- load projects ----------
raw = {}
for f in glob.glob(os.path.join(CACHE, 'raw', '*.json')):
    d = json.load(open(f, encoding='utf-8'))
    raw[d['path']] = d
all_paths = set(raw.keys())

# map build dirs to project paths
build_dirs = {}
for top in ['ylcs-module', 'ylcs-app']:
    for dp, dn, fn in os.walk(os.path.join(ROOT, top)):
        if 'build.gradle.kts' in fn:
            rel = os.path.relpath(dp, ROOT).replace('\\', '/')
            if '/cpp/' in rel or 'miniaudio' in rel or 'mmkv' in rel: continue
            p = ':' + rel.replace('/', ':')
            build_dirs[p] = dp
print('build dirs', len(build_dirs), 'raw projects', len(raw))

proj_by_accessor = {}
for p in raw:
    segs = p.lstrip(':').split(':')
    proj_by_accessor['.'.join(camel(s) for s in segs)] = p

catalog = parse_catalog()
parsed = {}
for p, d in build_dirs.items():
    if p not in raw:
        print('MISSING raw for', p); continue
    parsed[p] = parse_build(os.path.join(d, 'build.gradle.kts'), catalog, proj_by_accessor)

errs = {p: i['parse_errors'] for p, i in parsed.items() if i['parse_errors']}
print('parse errors', len(errs))
for p, e in list(errs.items())[:15]: print(' ', p, e[:5])
srcsets = collections.Counter()
for p, i in parsed.items():
    for s in i['sources']: srcsets[s] += 1
print('source sets', srcsets.most_common())
print('plugins', collections.Counter(x for i in parsed.values() for x in i['plugins']).most_common())

# catalog usage
used_aliases = collections.Counter(e['alias'] for i in parsed.values() for entries in i['sources'].values() for e in entries if e['type']=='lib')
print('catalog aliases total', len(catalog), 'used', len(used_aliases))
print('UNUSED aliases:', sorted(set(catalog) - set(used_aliases)))
print('declaring modules of kotlinx-browser:', [p for p,i in parsed.items() for es in i['sources'].values() for e in es if e.get('alias')=='kotlinx-browser'])

json.dump({'catalog': catalog, 'parsed': {p: i for p, i in parsed.items()}}, open(os.path.join(CACHE, 'declared.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('wrote', os.path.join(CACHE, 'declared.json'))
