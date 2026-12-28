import sys, os
from PIL import Image, ImageDraw

src, res, prev = sys.argv[1], sys.argv[2], sys.argv[3]
srcim = Image.open(src).convert('RGB')
Y = (255, 201, 60); N = (27, 20, 64); C = (255, 90, 78)

def fit(p, F):
    d = [F[i] - Y[i] for i in range(3)]
    v = [p[i] - Y[i] for i in range(3)]
    dd = sum(x * x for x in d)
    a = max(0.0, min(1.0, sum(v[i] * d[i] for i in range(3)) / dd))
    r = sum((p[i] - (Y[i] + a * d[i])) ** 2 for i in range(3)) ** 0.5
    return a, r

cache = {}
out_c, out_m = [], []
for p in srcim.getdata():
    if p not in cache:
        aN, rN = fit(p, N); aC, rC = fit(p, C)
        a, r = (aN, rN) if rN <= rC else (aC, rC)
        if r > 25: a = 1.0
        if a < 0.02: a = 0.0
        if a > 0:
            col = tuple(max(0, min(255, round((p[i] - (1 - a) * Y[i]) / a))) for i in range(3))
        else:
            col = (0, 0, 0)
        A = round(a * 255)
        cache[p] = (col + (A,), (255, 255, 255, A))
    c, m = cache[p]
    out_c.append(c); out_m.append(m)
glyph = Image.new('RGBA', srcim.size); glyph.putdata(out_c)
mono = Image.new('RGBA', srcim.size); mono.putdata(out_m)

SCALE = 0.65  # orijinal 1024'luk kare, 108dp tuvalin %65'i olur (nota guvenli alanda kalir)
dens = {'mdpi': 108, 'hdpi': 162, 'xhdpi': 216, 'xxhdpi': 324, 'xxxhdpi': 432}
for d, px in dens.items():
    os.makedirs(f'{res}/mipmap-{d}', exist_ok=True)
    for name, layer in (('ic_launcher_fg', glyph), ('ic_launcher_mono', mono)):
        side = round(px * SCALE)
        canvas = Image.new('RGBA', (px, px), (0, 0, 0, 0))
        canvas.alpha_composite(layer.resize((side, side), Image.LANCZOS), ((px - side) // 2, (px - side) // 2))
        canvas.save(f'{res}/mipmap-{d}/{name}.png', optimize=True)

# Onizleme: daire, yuvarlak kare, temali (monokrom) ve guvenli alan
P = 432
fg = Image.open(f'{res}/mipmap-xxxhdpi/ic_launcher_fg.png')
mo = Image.open(f'{res}/mipmap-xxxhdpi/ic_launcher_mono.png')
def shape(kind, layer, bg):
    base = Image.new('RGBA', (P, P), bg); base.alpha_composite(layer)
    m = Image.new('L', (P, P), 0); dr = ImageDraw.Draw(m)
    inset = P * 18 / 108
    box = (inset, inset, P - inset, P - inset)
    if kind == 'circle': dr.ellipse(box, fill=255)
    else: dr.rounded_rectangle(box, radius=P * 0.12, fill=255)
    out = Image.new('RGBA', (P, P), (240, 240, 240, 255)); out.paste(base, (0, 0), m)
    return out
tiles = [shape('circle', fg, (255, 201, 60, 255)), shape('squircle', fg, (255, 201, 60, 255))]
dark_mono = Image.new('RGBA', (P, P), (0, 0, 0, 0))
tint = Image.new('RGBA', (P, P), (200, 215, 255, 255)); tint.putalpha(mo.getchannel('A'))
dark_mono.alpha_composite(tint)
tiles.append(shape('circle', dark_mono, (40, 48, 70, 255)))
g = shape('circle', fg, (255, 201, 60, 255)); ImageDraw.Draw(g).ellipse((P*21/108, P*21/108, P*87/108, P*87/108), outline=(255, 0, 0, 255), width=2)
tiles.append(g)
sheet = Image.new('RGB', (P * 4 + 30, P), (255, 255, 255))
for i, t in enumerate(tiles): sheet.paste(t.convert('RGB'), (i * (P + 10), 0))
sheet.save(prev)
