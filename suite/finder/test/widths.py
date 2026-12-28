#!/usr/bin/env python3
"""Влезают ли подписи Finder. Ширины берутся из шрифта игры: widths.py <jar с ресурсами клиента> (нужен Pillow)."""
import io, json, os, sys, zipfile
from PIL import Image

z = zipfile.ZipFile(sys.argv[1])
W = {' ': 4}


def load(name):
    for p in json.load(z.open('assets/minecraft/font/' + name + '.json'))['providers']:
        if p['type'] == 'reference':
            load(p['id'].split(':')[1])
        elif p['type'] == 'bitmap':
            im = Image.open(io.BytesIO(z.read('assets/minecraft/textures/' + p['file'].split(':')[1]))).convert('RGBA')
            rows = p['chars']
            cw, ch, h = im.width // len(rows[0]), im.height // len(rows), p.get('height', 8)
            alpha = im.split()[3]
            for j, row in enumerate(rows):
                for i, c in enumerate(row):
                    if c == '\0' or c in W:
                        continue
                    box = alpha.crop((i * cw, j * ch, (i + 1) * cw, (j + 1) * ch)).getbbox()
                    W[c] = int(0.5 + (box[2] if box else 0) * h / ch) + 1


load('default')
# Стрелки и треугольники игра берёт из unifont; с запасом считаем их по 9.
for c in '↑↗→↘↓↙←↖▲▼✕':
    W.setdefault(c, 9)


def width(s):
    return sum(W[c] for c in s)


lang_dir = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'resources', 'assets', 'hvoya_finder', 'lang')
bad = 0


def fits(lang, what, text, limit):
    global bad
    if width(text) > limit:
        bad += 1
        print(lang, what, 'НЕ ВЛЕЗАЕТ', width(text), '>', limit, repr(text))
    return width(text)


for lang, on, off in (('ru_ru', 'Вкл.', 'Выкл.'), ('en_us', 'ON', 'OFF')):
    L = json.load(open(os.path.join(lang_dir, lang + '.json'), encoding='utf-8'))
    o = lambda k: L['option.hvoya_finder.' + k]
    buttons = [o(k) + ': ' + v for k in ('slots', 'remember', 'named') for v in (on, off)]
    buttons += [o('time') + ': ' + v for v in [o('until_off')] + [o('seconds') % s for s in (10, 30, 60, 120, 300, 600)]]
    buttons += [o('color') + ': ' + L[k] for k in L if k.startswith('option.hvoya_finder.color.')]
    buttons += [o('radius') + ': ' + v for v in [o('everywhere')] + [o('blocks') % r for r in (32, 64, 128, 256, 1000)]]
    buttons += [o('forget')]
    widest = max(fits(lang, 'кнопка настроек', b, 152 - 4) for b in buttons)
    stop = fits(lang, 'кнопка окна поиска', L['screen.hvoya_finder.stop'], 150 - 4)
    wide = [o('named.note1'), o('named.note2')] + [L['screen.hvoya_finder.' + k]
                                                  for k in ('empty', 'nothing', 'elsewhere_only', 'loading')]
    note = max(fits(lang, 'строка окна', t, 308) for t in wide)
    # Строка подсветки при 427 точках: всё, кроме названия, в худшем случае и что остаётся названию.
    height = L['hud.hvoya_finder.above'] % 319
    rest = width(L['hud.hvoya_finder.status'] % ('', '↗', 99999, height, 'Z'))
    room = 427 - 256  # StatusLine.maxWidth(427)
    name = room - rest
    if name < 40:
        bad += 1
    print(lang, 'кнопки до', widest, 'из 148; стоп', stop, '; строки до', note, 'из 308; строка подсветки: прочее', rest,
          ', названию не меньше', name, 'из', room)
sys.exit(1 if bad else 0)
