import os

BASE = os.path.abspath(os.path.dirname(__file__))

def _find_root():
    env = os.environ.get('DEPMAP_ROOT')
    if env:
        return os.path.abspath(env)
    p = BASE
    while os.path.dirname(p) != p:
        if os.path.isfile(os.path.join(p, 'settings.gradle.kts')):
            return p
        p = os.path.dirname(p)
    raise RuntimeError('Cannot locate repository root (settings.gradle.kts)')

ROOT = _find_root()
CACHE = os.path.abspath(os.environ.get('DEPMAP_CACHE') or os.path.join(ROOT, 'outputs', 'dependency-map-cache'))
DATA_FILE = os.environ.get('DEPMAP_DATA') or os.path.join(CACHE, 'data.json')
HTML_DIR = os.path.abspath(os.environ.get('DEPMAP_HTML_DIR') or BASE)

def read(name):
    return open(os.path.join(BASE, name), encoding='utf-8').read()

css = read('style.css')
tpl = read('template.html')
data_text = open(DATA_FILE, encoding='utf-8').read()
js = read('app_core.js') + '\n' + read('app_modules.js') + '\n' + read('app_graph_matrix.js')

# guard against breaking out of script tag
data_text = data_text.replace('</', '<\\/').replace('\u2028', '\\u2028').replace('\u2029', '\\u2029')

html = tpl.replace('/*__CSS__*/', css).replace('/*__DATA__*/', data_text).replace('/*__JS__*/', js)
out = os.path.join(HTML_DIR, 'index.html')
open(out, 'w', encoding='utf-8').write(html)
print('wrote', out, round(os.path.getsize(out) / 1024 / 1024, 2), 'MB')
