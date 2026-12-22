"""Check that every Korean text of the app has its four translations in app/src/main/assets/i18n.json.
Usage: python3 tools/i18n_check.py            exit code 1 if a translation is missing or its placeholders differ
       python3 tools/i18n_check.py --prune    also removes translations nothing uses any more
Every string literal with Korean letters in the Kotlin and Java sources counts, and the movement names of catalog.json.
Literals that are stored or compared but never shown are listed in DATA.
"""
import json, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / 'app/src/main'
HAN = re.compile('[가-힣]')
# stored values of the first version (Model.kt), the language's own name (Lang.kt), a brand in the user's own watch name (Model.kt)
DATA = {'미지정', '다이얼 위', '다이얼 아래', '9시 아래 (용두 위)', '3시 아래 (용두 아래)', '6시 아래', '12시 아래', '한국어', '해밀턴'}
SKIP = re.compile(r'Regex\(|\bpick\(|when \(Lang\.code\)')     # letter ranges, date patterns that are already chosen by language


def literals(code):
    """(text, line number) of every "…" outside comments; a Kotlin template keeps its $…"""
    out, i, line = [], 0, 1
    while i < len(code):
        c = code[i]
        if c == '\n': line += 1
        if code.startswith('//', i): i = code.find('\n', i); continue
        if code.startswith('/*', i):
            e = code.index('*/', i) + 2; line += code.count('\n', i, e); i = e; continue
        if c == "'":            # a character: 'x', '\n', '"'
            i = code.index("'", i + (3 if code[i + 1] == '\\' else 2)) + 1; continue
        if code.startswith('"""', i):
            e = code.index('"""', i + 3); line += code.count('\n', i, e); i = e + 3; continue
        if c == '"':
            j, s, start = i + 1, '', line
            while code[j] != '"':
                if code[j] == '\\': s += {'n': '\n', 't': '\t'}.get(code[j + 1], code[j + 1]); j += 2
                elif code.startswith('${', j):      # skip the expression, literals in it are found on their own
                    d, k = 0, j + 2
                    while code[k] != '}' or d:
                        if code[k] == '"':
                            q = k + 1
                            while code[q] != '"': q += 2 if code[q] == '\\' else 1
                            out.append((code[k + 1:q], line)); k = q
                        d += (code[k] == '{') - (code[k] == '}'); k += 1
                    s += '${}'; j = k + 1
                else: s += code[j]; j += 1
            out.append((s, start)); i = j + 1; continue
        i += 1
    return out


used, wrong = {}, []
for f in sorted((ROOT / 'java').rglob('*')):
    if f.suffix not in ('.kt', '.java') or f.name == 'Names.kt': continue     # Names.kt: search words, never shown
    code = f.read_text(encoding='utf-8'); lines = code.split('\n')
    for text, n in literals(code):
        if not HAN.search(text) or text in DATA or SKIP.search(lines[n - 1]): continue
        if '$' in text: wrong.append(f'{f.name}:{n} use {{0}} instead of a template: {text}')
        used.setdefault(text, f'{f.name}:{n}')
for key, name in json.loads((ROOT / 'assets/catalog.json').read_text(encoding='utf-8'))['movements']:
    if HAN.search(name): used.setdefault(name, 'catalog.json')

path = ROOT / 'assets/i18n.json'
table = json.loads(path.read_text(encoding='utf-8'))
places = lambda s: sorted(set(re.findall(r'\{\d\}', s)))
missing = [k for k in used if k not in table]
for k in missing: wrong.append(f'{used[k]} no translation: {k}')
for k, v in table.items():
    if len(v) != 4 or not all(v): wrong.append(f'needs 4 translations: {k}')
    for t in v:
        if places(t) != places(k): wrong.append(f'placeholders differ: {k} → {t}')
        if HAN.search(t.replace('한국어', '')): wrong.append(f'Korean left in: {k} → {t}')
unused = [k for k in table if k not in used]
if '--prune' in sys.argv and unused:
    path.write_text('{\n' + ',\n'.join(json.dumps(k, ensure_ascii=False) + ': ' + json.dumps(v, ensure_ascii=False) for k, v in table.items() if k in used) + '\n}\n', encoding='utf-8')
    print('removed', len(unused))
if '--missing' in sys.argv: print(json.dumps(missing, ensure_ascii=False, indent=0))
else: print('\n'.join(wrong))
print(len(used), 'texts,', len(table), 'translations,', len(missing), 'missing,', len(unused), 'unused')
sys.exit(1 if wrong else 0)
