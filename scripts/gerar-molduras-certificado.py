#!/usr/bin/env python3
"""Gera as molduras de fabrica do editor de certificados (SVG com currentColor, paisagem e retrato).

Uso: python3 scripts/gerar-molduras-certificado.py
Saida: src/main/resources/certificados/molduras/<chave>-<orientacao>.svg e molduras.json
Medidas em mm (viewBox do tamanho da pagina A4). O backend troca currentColor pela cor escolhida.
"""
import json
import math
from pathlib import Path

DESTINO = Path(__file__).resolve().parent.parent / 'src/main/resources/certificados/molduras'


def svg(w, h, corpo):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}mm" height="{h}mm" '
            f'preserveAspectRatio="none" fill="none" stroke="currentColor">{corpo}</svg>\n')


def f(v):
    return f'{v:.2f}'.rstrip('0').rstrip('.')


def classica(w, h):
    m1, m2 = 8, 12
    c = f'<rect x="{m1}" y="{m1}" width="{w-2*m1}" height="{h-2*m1}" stroke-width="1.4"/>'
    c += f'<rect x="{m2}" y="{m2}" width="{w-2*m2}" height="{h-2*m2}" stroke-width="0.35"/>'
    for x, y in [(m1, m1), (w - m1, m1), (m1, h - m1), (w - m1, h - m1)]:
        c += f'<rect x="{x-3}" y="{y-3}" width="6" height="6" fill="currentColor" stroke="none"/>'
    return c


def art_deco(w, h):
    c = f'<rect x="10" y="10" width="{w-20}" height="{h-20}" stroke-width="0.4"/>'
    for sx, sy in [(1, 1), (-1, 1), (1, -1), (-1, -1)]:
        ox = 6 if sx == 1 else w - 6
        oy = 6 if sy == 1 else h - 6
        for i, comp in enumerate([46, 36, 26]):
            d = i * 3
            x0, y0 = ox + sx * d, oy + sy * d
            c += (f'<path d="M{f(x0)} {f(y0 + sy*comp)} L{f(x0)} {f(y0)} L{f(x0 + sx*comp)} {f(y0)}" '
                  f'stroke-width="{1.2 - i*0.3:.1f}"/>')
        cx, cy = ox + sx * 14, oy + sy * 14
        c += (f'<path d="M{f(cx)} {f(cy-3)} L{f(cx+3)} {f(cy)} L{f(cx)} {f(cy+3)} L{f(cx-3)} {f(cy)} Z" '
              f'fill="currentColor" stroke="none"/>')
    return c


def filete(w, h):
    m = 11
    c = f'<rect x="{m}" y="{m}" width="{w-2*m}" height="{h-2*m}" stroke-width="0.5"/>'
    for x, y in [(w / 2, m), (w / 2, h - m), (m, h / 2), (w - m, h / 2)]:
        c += (f'<path d="M{f(x)} {f(y-2.4)} L{f(x+2.4)} {f(y)} L{f(x)} {f(y+2.4)} L{f(x-2.4)} {f(y)} Z" '
              f'fill="currentColor" stroke="none"/>')
    return c


def ondas(w, h):
    def borda(x0, y0, x1, y1, amp=1.6, passo=6):
        comp = math.hypot(x1 - x0, y1 - y0)
        n = max(2, int(comp / passo))
        ux, uy = (x1 - x0) / comp, (y1 - y0) / comp
        nx, ny = -uy, ux
        pts = []
        for i in range(n * 8 + 1):
            t = i / (n * 8)
            s = math.sin(t * n * 2 * math.pi) * amp
            pts.append((x0 + ux * comp * t + nx * s, y0 + uy * comp * t + ny * s))
        return 'M' + ' L'.join(f'{f(px)} {f(py)}' for px, py in pts)
    m = 10
    d = ' '.join([borda(m, m, w - m, m), borda(w - m, m, w - m, h - m), borda(w - m, h - m, m, h - m),
                  borda(m, h - m, m, m)])
    d2 = ' '.join([borda(m, m, w - m, m, -1.6), borda(w - m, m, w - m, h - m, -1.6),
                   borda(w - m, h - m, m, h - m, -1.6), borda(m, h - m, m, m, -1.6)])
    return (f'<path d="{d}" stroke-width="0.3"/><path d="{d2}" stroke-width="0.3"/>'
            f'<rect x="{m+5}" y="{m+5}" width="{w-2*m-10}" height="{h-2*m-10}" stroke-width="0.4"/>')


def florais(w, h):
    c = f'<rect x="12" y="12" width="{w-24}" height="{h-24}" stroke-width="0.35"/>'
    for sx, sy in [(1, 1), (-1, 1), (1, -1), (-1, -1)]:
        ox = 12 if sx == 1 else w - 12
        oy = 12 if sy == 1 else h - 12
        p = lambda dx, dy: f'{f(ox + sx*dx)} {f(oy + sy*dy)}'
        c += f'<path d="M{p(0,34)} C{p(0,14)} {p(14,0)} {p(34,0)}" stroke-width="0.9"/>'
        c += f'<path d="M{p(4,22)} C{p(4,10)} {p(10,4)} {p(22,4)}" stroke-width="0.5"/>'
        c += f'<path d="M{p(10,10)} C{p(18,6)} {p(22,14)} {p(16,16)} C{p(12,17)} {p(12,12)} {p(15,12)}" stroke-width="0.5"/>'
        c += f'<circle cx="{f(ox + sx*6)}" cy="{f(oy + sy*6)}" r="1.6" fill="currentColor" stroke="none"/>'
    return c


def faixas(w, h):
    a = min(w, h) * 0.3
    c = ''
    for sx, sy in [(1, 1), (-1, -1)]:
        ox = 0 if sx == 1 else w
        oy = 0 if sy == 1 else h
        p = lambda dx, dy: f'{f(ox + sx*dx)} {f(oy + sy*dy)}'
        c += f'<path d="M{p(0,0)} L{p(a,0)} L{p(0,a)} Z" fill="currentColor" stroke="none"/>'
        c += f'<path d="M{p(0,a+6)} L{p(a+6,0)} L{p(a+10,0)} L{p(0,a+10)} Z" fill="currentColor" stroke="none" opacity="0.55"/>'
    c += f'<rect x="9" y="9" width="{w-18}" height="{h-18}" stroke-width="0.4"/>'
    return c


MOLDURAS = [
    ('classica', 'Clássica dupla', classica),
    ('art-deco', 'Cantos art déco', art_deco),
    ('filete', 'Filete com losangos', filete),
    ('ondas', 'Ondas (guilhoché)', ondas),
    ('florais', 'Cantos florais', florais),
    ('faixas', 'Faixas diagonais', faixas),
]

if __name__ == '__main__':
    DESTINO.mkdir(parents=True, exist_ok=True)
    catalogo = []
    for chave, nome, fn in MOLDURAS:
        for orient, (w, h) in (('paisagem', (297, 210)), ('retrato', (210, 297))):
            (DESTINO / f'{chave}-{orient}.svg').write_text(svg(w, h, fn(w, h)), encoding='utf-8')
        catalogo.append({'chave': chave, 'nome': nome})
    (DESTINO / 'molduras.json').write_text(json.dumps(catalogo, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(f'{len(MOLDURAS)} molduras geradas em {DESTINO}')
