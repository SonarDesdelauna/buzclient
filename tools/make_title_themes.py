"""Disegna gli sfondi e i personaggi originali dei temi della schermata principale.

Ogni tema ha due strati 1920x1080 (dietro: cielo e colline; davanti: terreno, alberi, case) che il client
muove in parallasse. Uso: python tools/make_title_themes.py [anteprima.png]
"""
import json
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

OUT = Path(__file__).resolve().parent.parent / "client/src/main/resources/assets/buzclient/textures/title"
W, H, S = 1920, 1080, 2


def hx(c, a=255):
    if isinstance(c, tuple):
        return c
    return (c >> 16 & 255, c >> 8 & 255, c & 255, a)


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(hx(a), hx(b)))


class Layer:
    """Tela con coordinate in unità, disegnata a risoluzione maggiorata."""

    def __init__(self, w=W, h=H, s=S):
        self.w, self.h, self.s = w, h, s
        self.im = Image.new("RGBA", (w * s, h * s), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def p(self, pts):
        return [(x * self.s, y * self.s) for x, y in pts]

    def poly(self, pts, c):
        self.d.polygon(self.p(pts), fill=c if isinstance(c, tuple) else hx(c))

    def oval(self, cx, cy, rx, ry, c, rot=0):
        pts = []
        for i in range(72):
            t = math.tau * i / 72
            x, y = rx * math.cos(t), ry * math.sin(t)
            pts.append((cx + x * math.cos(rot) - y * math.sin(rot), cy + x * math.sin(rot) + y * math.cos(rot)))
        self.poly(pts, c)

    def rect(self, x, y, w, h, c, r=0):
        self.d.rounded_rectangle([x * self.s, y * self.s, (x + w) * self.s, (y + h) * self.s], r * self.s, fill=c if isinstance(c, tuple) else hx(c))

    def line(self, pts, w, c, w2=None):
        """Linea a estremità tonde che può assottigliarsi da w a w2."""
        w2 = w if w2 is None else w2
        seg = []
        for (x1, y1), (x2, y2) in zip(pts, pts[1:]):
            n = max(1, int(math.hypot(x2 - x1, y2 - y1) * self.s / max(1.0, min(w, w2) * self.s * 0.2)))
            seg += [(x1 + (x2 - x1) * i / n, y1 + (y2 - y1) * i / n) for i in range(n)]
        seg.append(pts[-1])
        c = c if isinstance(c, tuple) else hx(c)
        for i, (x, y) in enumerate(seg):
            r = (w + (w2 - w) * i / max(1, len(seg) - 1)) / 2
            self.d.ellipse([(x - r) * self.s, (y - r) * self.s, (x + r) * self.s, (y + r) * self.s], fill=c)

    def glow(self, cx, cy, r, c, a=255):
        """Alone morbido, sommato con trasparenza."""
        R = int(r * self.s)
        yy, xx = np.mgrid[-R:R, -R:R]
        v = np.clip(1 - np.hypot(xx, yy) / R, 0, 1) ** 2 * a
        patch = np.zeros((2 * R, 2 * R, 4), np.uint8)
        patch[..., :3] = hx(c)[:3]
        patch[..., 3] = v
        x, y = int(cx * self.s) - R, int(cy * self.s) - R
        big = Image.new("RGBA", self.im.size, (0, 0, 0, 0))
        big.paste(Image.fromarray(patch, "RGBA"), (x, y))
        self.im.alpha_composite(big)

    def shade(self, pts, top, bottom):
        """Poligono con gradiente verticale."""
        q = self.p(pts)
        y0, y1 = max(0, int(min(y for _, y in q))), min(self.im.height, int(max(y for _, y in q)) + 1)
        if y1 <= y0:
            return
        t = np.linspace(0, 1, y1 - y0)[:, None]
        col = np.array(hx(top)) * (1 - t) + np.array(hx(bottom)) * t
        grad = Image.fromarray(np.repeat(col[:, None, :], self.im.width, 1).round().astype(np.uint8), "RGBA")
        mask = Image.new("L", (self.im.width, y1 - y0), 0)
        ImageDraw.Draw(mask).polygon([(x, y - y0) for x, y in q], fill=255)
        self.im.paste(grad, (0, y0), mask)

    def out(self, w=None, h=None):
        # alpha premoltiplicata: niente bordi scuri attorno alle sagome
        a = np.asarray(self.im).astype(np.float32)
        a[..., :3] *= a[..., 3:] / 255
        size = (w or self.w, h or self.h)
        ch = [np.asarray(Image.fromarray(a[..., i]).resize(size, Image.LANCZOS)) for i in range(4)]
        al = np.clip(ch[3], 0, 255)
        rgb = [np.clip(c / np.maximum(al, 1) * 255, 0, 255) for c in ch[:3]]
        return Image.fromarray(np.dstack(rgb + [al]).round().astype(np.uint8), "RGBA")


def sky(stops):
    L = Layer()
    ys = np.linspace(0, 1, H * S)
    pos = [s[0] for s in stops]
    cols = np.stack([np.interp(ys, pos, [hx(s[1])[i] for s in stops]) for i in range(3)], 1)
    L.im = Image.fromarray(np.dstack([np.repeat(cols[:, None, :], W * S, 1), np.full((H * S, W * S, 1), 255)]).round().astype(np.uint8), "RGBA")
    L.d = ImageDraw.Draw(L.im)
    return L


def ridge(seed, base, amp, rough=1.0):
    r = random.Random(seed)
    waves = [(r.uniform(0.6, 1.2) * f, r.uniform(0, 6.28), 1 / f ** rough) for f in (1, 2, 3.1, 5.3)]

    def y(x):
        return base - amp * sum(a * math.sin(x / W * 5 * f + ph) for f, ph, a in waves) / 2
    return y


def hill(L, y, top, bottom):
    L.shade([(x, y(x)) for x in range(-10, W + 20, 6)] + [(W + 20, H + 5), (-10, H + 5)], top, bottom)


def stars(L, n, seed, ymax, c=0xFFFFFF):
    r = random.Random(seed)
    for _ in range(n):
        x, y = r.uniform(0, W), ymax * r.random() ** 1.4
        s = r.choice([0.8, 1, 1, 1.4, 2.1])
        L.oval(x, y, s, s, mix(0x7F93C8, c, r.random()))


def moon(L, x, y, r, c, dark, halo):
    L.glow(x, y, r * 4, halo, 130)
    L.glow(x, y, r * 2, halo, 120)
    L.oval(x, y, r, r, c)
    for dx, dy, q in ((-.35, -.3, .2), (.3, .1, .26), (-.2, .42, .15), (.42, -.42, .11), (-.58, .12, .1)):
        L.oval(x + dx * r, y + dy * r, q * r, q * r, dark)


def pine(L, x, base, h, c, snow=None, seed=0):
    r = random.Random(seed or x)
    w = h * 0.46
    L.rect(x - h * .03, base - h * .12, h * .06, h * .14, mix(c, 0x1A1210, .6))
    for i in range(5):
        t = i / 4
        top = base - h * (0.08 + 0.62 * t) - h * .30
        bot = base - h * (0.08 + 0.17 * i)
        half = w * (0.5 - 0.092 * i)
        left = [(x - half, bot), (x - half * .62, bot - h * .015), (x - half * .42, bot + h * .012), (x - half * .12, bot - h * .01)]
        right = [(2 * x - a, b) for a, b in reversed(left)]
        col = mix(c, 0xFFFFFF, .02 + .035 * i)
        L.poly([(x, top)] + left + right, col)
        # lato in ombra
        L.poly([(x, top)] + [(x + h * .01, bot - h * .01)] + right, tuple(round(v * .84) for v in col[:3]) + (255,))
        if snow:
            k = .66
            sx = half * k
            sy = top + (bot - top) * k
            L.poly([(x, top - h * .006), (x - sx, sy), (x - sx * .62, sy - h * .012), (x - sx * .35, sy + h * .018), (x - sx * .05, sy - h * .006),
                    (x + sx * .3, sy + h * .016), (x + sx * .6, sy - h * .012), (x + sx, sy)], snow)
            L.poly([(x, top - h * .006), (x + sx * .05, sy - h * .004), (x + sx * .3, sy + h * .016), (x + sx * .6, sy - h * .012), (x + sx, sy)],
                   tuple(round(v * .86) for v in hx(snow)[:3]) + (255,))


def tree(L, x, base, h, trunk, leaves, seed):
    """Albero a chioma: tronco ramificato e macchie di foglie dal più scuro al più chiaro."""
    r = random.Random(seed)
    L.line([(x, base + 8), (x + h * .02, base - h * .3), (x - h * .01, base - h * .62)], h * .085, trunk, h * .03)
    for dx, dy in ((-.24, -.62), (.25, -.6), (-.12, -.78), (.14, -.8)):
        L.line([(x + h * .01, base - h * .34), (x + dx * h * .55, base - h * .5), (x + dx * h, base + dy * h)], h * .04, trunk, h * .012)
    blobs = [(0, -.8, .2), (-.2, -.68, .18), (.2, -.67, .18), (-.32, -.55, .13), (.33, -.55, .13), (-.09, -.6, .16), (.1, -.58, .16), (-.1, -.92, .13), (.12, -.9, .13)]
    for k, c in enumerate(leaves):
        q = k / max(1, len(leaves) - 1)
        for bx, by, br in blobs:
            for _ in range(10):
                a, d = r.uniform(0, math.tau), r.random() ** .5 * br * h * (1 - .25 * q)
                s = h * r.uniform(.028, .062) * (1 - .4 * q)
                L.oval(x + bx * h + math.cos(a) * d - q * h * .025, base + by * h + math.sin(a) * d * .85 - q * h * .04, s, s * .85, c)


def soft(L, pts, c, blur):
    im = Image.new("RGBA", L.im.size, hx(c)[:3] + (0,))
    ImageDraw.Draw(im).polygon(L.p(pts), fill=c if isinstance(c, tuple) else hx(c))
    L.im.alpha_composite(im.filter(ImageFilter.GaussianBlur(blur * L.s)))


# ------------------------------------------------------------------ natale e inverno
def winter_back():
    L = sky([(0, 0x081230), (.35, 0x14295A), (.62, 0x35558F), (.8, 0x6C8DBE), (1, 0x8CA9CF)])
    for k, (c, a) in enumerate(((0x3CE6B0, 46), (0x58B8FF, 38), (0x9A7BFF, 34))):
        top = [(x, 130 + 60 * k + 60 * math.sin(x / 260 + k * 1.3) + 24 * math.sin(x / 97 + k)) for x in range(-100, W + 120, 20)]
        soft(L, top + [(x, y + 110 + 40 * math.sin(x / 150)) for x, y in reversed(top)], hx(c, a), 34)
    stars(L, 320, 4, 620)
    moon(L, 1440, 230, 92, 0xFFF6DC, 0xEBDDBB, 0xA9C6FF)
    hill(L, ridge(3, 640, 150, .7), 0x5B7AB0, 0x7F9CC8)
    hill(L, ridge(8, 720, 90, .9), 0x45659C, 0x6887B8)
    y = ridge(12, 800, 55)
    r = random.Random(5)
    for x in sorted((r.uniform(0, W) for _ in range(90)), key=y):
        pine(L, x, y(x) + 14, r.uniform(50, 95), 0x2B4A78, 0x7C9AC8, seed=int(x) + 1)
    hill(L, y, 0x7E9BC9, 0x5F7EB0)
    return L


def cabin(L, x, y):
    L.rect(x + 196, y - 250, 34, 90, 0x6A3E34)
    L.rect(x + 190, y - 258, 46, 16, 0xE6EEFA, 6)
    L.rect(x, y - 130, 270, 140, 0x6B4129)
    for i in range(7):
        L.rect(x, y - 130 + i * 20, 270, 3, 0x4C2C1C)
    L.poly([(x, y - 129), (x + 135, y - 232), (x + 270, y - 129)], 0x5E3824)
    L.poly([(x - 34, y - 112), (x + 135, y - 246), (x + 304, y - 112), (x + 284, y - 100), (x + 135, y - 216), (x - 14, y - 100)], 0x3C2318)
    L.poly([(x - 40, y - 116), (x + 135, y - 262), (x + 310, y - 116), (x + 296, y - 108), (x + 270, y - 122), (x + 135, y - 234), (x, y - 122), (x - 26, y - 108)], 0xE6EEFA)
    for wx in (x + 28, x + 186):
        L.glow(wx + 28, y - 62, 110, 0xFFB347, 150)
        L.rect(wx - 5, y - 95, 66, 66, 0x3C2318, 4)
        L.rect(wx, y - 90, 56, 56, 0xFFD36B, 2)
        L.rect(wx + 26, y - 90, 4, 56, 0x3C2318)
        L.rect(wx, y - 64, 56, 4, 0x3C2318)
        L.rect(wx - 8, y - 32, 72, 9, 0xF2F6FD, 4)
    L.rect(x + 108, y - 90, 54, 100, 0x8E2B2B, 4)
    L.oval(x + 135, y - 58, 17, 17, 0x2E7D46)
    L.oval(x + 135, y - 58, 9, 9, 0x8E2B2B)
    L.oval(x + 135, y - 42, 5, 5, 0xFF4B4B)
    L.oval(x + 154, y - 36, 3, 3, 0xFFD36B)


def winter_front(xmas):
    L = Layer()
    y = ridge(21, 900, 40)
    for x, h in ((-10, 420), (95, 330), (1870, 440), (1770, 320), (620, 190), (560, 240), (1290, 210), (1350, 170)):
        pine(L, x, y(x) + 20, h, 0x1C4A48, 0xC9D9F0)
    hill(L, y, 0xB4C8E6, 0x7D99C4)
    if xmas:
        cabin(L, 190, 905)
    else:
        pine(L, 300, 925, 380, 0x1E5250, 0xD4E1F4)
        pine(L, 420, 935, 250, 0x1E5250, 0xD4E1F4)
        pine(L, 1580, 935, 360, 0x1E5250, 0xD4E1F4)
    y2 = ridge(33, 960, 22)
    hill(L, y2, 0xC9D8EF, 0x6F8CBA)
    if xmas:
        x, base, h = 1610, 985, 430
        L.glow(x, base - h * .45, 330, 0xFFC860, 70)
        pine(L, x, base, h, 0x17603F, 0xDCE8F8)
        r = random.Random(2)
        for i in range(44):
            t = (i + .5) / 44
            half = h * .2 * (1 - t) + 4
            bx = x + half * math.sin(i * 2.4)
            by = base - h * (.1 + .78 * t)
            c = (0xFF4747, 0xFFC93C, 0x4FB7FF, 0xFF7FD1, 0xFFFFFF)[i % 5]
            L.glow(bx, by, 20, c, 150)
            L.oval(bx, by, 6.5, 6.5, c)
            L.oval(bx - 2, by - 2, 2, 2, 0xFFFFFF)
        L.glow(x, base - h - 6, 110, 0xFFE07A, 220)
        L.poly([(x + (26 if i % 2 == 0 else 11) * math.sin(i * math.pi / 5), base - h - 6 - (26 if i % 2 == 0 else 11) * math.cos(i * math.pi / 5)) for i in range(10)], 0xFFDF6B)
        for gx, gw, gh, c, rib in ((1488, 62, 50, 0xC43A3A, 0xFFE08A), (1672, 70, 58, 0x2F6FB7, 0xF4F7FF), (1735, 46, 40, 0x8A49B8, 0xFFD36B), (1440, 42, 36, 0x2E8B57, 0xFF6161)):
            gy = 990
            L.rect(gx, gy - gh, gw, gh, c, 3)
            L.rect(gx - 4, gy - gh - 8, gw + 8, 14, mix(c, 0xFFFFFF, .15), 3)
            L.rect(gx + gw / 2 - 5, gy - gh - 8, 10, gh + 8, rib)
            L.oval(gx + gw / 2 - 10, gy - gh - 14, 10, 6, rib, .5)
            L.oval(gx + gw / 2 + 10, gy - gh - 14, 10, 6, rib, -.5)
    return L


# ------------------------------------------------------------------ halloween
def halloween_back():
    L = sky([(0, 0x150A2C), (.4, 0x3B1652), (.68, 0x8B2F4E), (.86, 0xD9622B), (1, 0xF08A2E)])
    stars(L, 160, 9, 460, 0xFFE2B8)
    moon(L, 1400, 300, 165, 0xFFC65C, 0xEFA63E, 0xFF8A2E)
    for k in range(5):
        cy = 250 + 85 * k
        pts = [(x, cy + 10 * math.sin(x / 130 + k * 2)) for x in range(-100, W + 120, 30)]
        soft(L, pts + [(x, y + 26) for x, y in reversed(pts)], hx(0x1B0B2E, 90), 14)
    hill(L, ridge(41, 740, 110, .6), 0x47193F, 0x5B2142)
    hill(L, ridge(44, 830, 60), 0x2E1131, 0x3D1735)
    return L


def halloween_front():
    L = Layer()
    c, y = 0x140A1C, ridge(51, 930, 34)
    # casa stregata
    x, b = 170, 940
    for rx, ry, rw, rh in ((0, 190, 300, 190), (40, 330, 120, 330), (205, 290, 84, 290)):
        L.rect(x + rx, b - ry, rw, rh, c)
    L.poly([(x + 22, b - 326), (x + 100, b - 500), (x + 178, b - 326)], c)
    L.poly([(x + 190, b - 286), (x + 247, b - 410), (x + 304, b - 286)], c)
    L.poly([(x - 26, b - 186), (x + 40, b - 250), (x + 326, b - 250), (x + 326, b - 186)], c)
    L.line([(x + 100, b - 495), (x + 100, b - 530)], 5, c)
    for wx, wy, ww, wh in ((82, 300, 36, 54), (232, 262, 30, 46), (24, 150, 40, 52), (180, 150, 40, 52), (240, 150, 40, 52)):
        L.glow(x + wx + ww / 2, b - wy + wh / 2, 75, 0xFFA52E, 130)
        L.d.pieslice([(x + wx) * S, (b - wy - ww / 2) * S, (x + wx + ww) * S, (b - wy + ww / 2) * S], 180, 360, fill=hx(0xFFB93E))
        L.rect(x + wx, b - wy, ww, wh - 8, 0xFFB93E)
        L.rect(x + wx + ww / 2 - 2, b - wy - ww / 2, 4, wh + 10, c)
        L.rect(x + wx, b - wy + 14, ww, 4, c)
    L.rect(x + 100, b - 80, 54, 90, 0x3A1A2A, 8)
    # albero secco
    r = random.Random(3)

    def branch(x, y, a, l, w, n):
        x2, y2 = x + math.cos(a) * l, y + math.sin(a) * l
        L.line([(x, y), ((x + x2) / 2 + r.uniform(-8, 8), (y + y2) / 2), (x2, y2)], w, c, w * .62)
        if n:
            for da in (-.55, .1, .6):
                if n > 1 or da:
                    branch(x2, y2, a + da + r.uniform(-.2, .2), l * r.uniform(.62, .8), w * .6, n - 1)
    branch(1700, 950, -1.65, 170, 46, 5)
    hill(L, y, 0x1C0E24, 0x0E0714)
    for gx, gh in ((560, 62), (650, 48), (1330, 58), (1440, 46)):
        gy = y(gx) + 10
        L.rect(gx - 24, gy - gh, 48, gh, 0x55495F, 20)
        L.rect(gx - 24, gy - 24, 48, 26, 0x55495F)
        L.rect(gx - 3, gy - gh + 12, 6, 26, 0x3A3046)
        L.rect(gx - 10, gy - gh + 19, 20, 6, 0x3A3046)
    for x, r0 in ((470, 46), (1560, 60), (1655, 40), (1810, 52)):
        pumpkin(L, x, 985, r0)
    return L


def pumpkin(L, x, y, r):
    L.glow(x, y - r * .7, r * 3.2, 0xFF8A1E, 110)
    for k, c in ((-.62, 0xC9560F), (.62, 0xC9560F), (-.33, 0xE26B16), (.33, 0xE26B16), (0, 0xF57F22)):
        L.oval(x + k * r, y - r * .72, r * .52, r * .74, c)
    L.line([(x, y - r * 1.4), (x + r * .12, y - r * 1.72)], r * .2, 0x4C7A34, r * .14)
    e = 0xFFE66B
    for s in (-1, 1):
        L.poly([(x + s * r * .52, y - r * .78), (x + s * r * .16, y - r * .78), (x + s * r * .36, y - r * 1.1)], e)
    L.poly([(x - r * .62, y - r * .58), (x - r * .3, y - r * .5), (x - r * .2, y - r * .38), (x - r * .08, y - r * .48), (x + r * .1, y - r * .48), (x + r * .2, y - r * .38),
            (x + r * .32, y - r * .5), (x + r * .62, y - r * .58), (x + r * .36, y - r * .22), (x, y - r * .14), (x - r * .36, y - r * .22)], e)


# ------------------------------------------------------------------ primavera, estate, autunno
def spring_back():
    L = sky([(0, 0x3E4F9E), (.35, 0x8073C0), (.65, 0xE095BE), (.85, 0xFFC9B8), (1, 0xFFE2C4)])
    L.glow(960, 700, 620, 0xFFE9B8, 150)
    # montagna innevata
    L.poly([(430, 790), (900, 400), (960, 385), (1020, 400), (1500, 790)], 0x7A77B4)
    L.poly([(960, 385), (1020, 400), (1500, 790), (1000, 790)], 0x6A67A4)
    L.poly([(755, 520), (900, 400), (960, 385), (1020, 400), (1168, 520), (1090, 500), (1040, 548), (975, 500), (900, 552), (840, 502)], 0xF3ECFA)
    hill(L, ridge(61, 770, 60), 0x7E86B5, 0x8F9CB8)
    hill(L, ridge(64, 840, 45), 0x5E8C86, 0x6FA07E)
    return L


def spring_front():
    L = Layer()
    y = ridge(66, 930, 30)
    pink = (0xB9557F, 0xDC7BA3, 0xF3A3C2, 0xFFCFE0)
    for x, h, s in ((640, 190, 4), (1270, 210, 5)):
        tree(L, x, y(x) + 10, h, 0x5A3A44, pink, s)
    hill(L, y, 0x4E8F5C, 0x2C5E45)
    tree(L, 190, 1000, 640, 0x4C2F38, pink, 1)
    tree(L, 1730, 1005, 600, 0x4C2F38, pink, 2)
    r = random.Random(8)
    for _ in range(260):
        x = r.uniform(0, W)
        yy = y(x) + r.uniform(16, 130)
        s = r.uniform(2, 5)
        L.oval(x, yy, s, s * .6, r.choice((0xFFCFE0, 0xF3A3C2, 0xFFFFFF, 0xFFE07A)))
    return L


def summer_back():
    L = sky([(0, 0x1E2E6E), (.3, 0x6A3E90), (.52, 0xE2587A), (.68, 0xFF9A4D), (.74, 0xFFD27A), (1, 0xFFD27A)])
    L.glow(960, 760, 760, 0xFFD98A, 190)
    L.oval(960, 735, 150, 150, 0xFFF0B8)
    for cx, cy, s in ((380, 330, 1.2), (1500, 270, 1.4), (1130, 450, .8), (160, 500, .9), (1780, 520, 1)):
        for dx, dy, q in ((0, 0, 60), (60, 8, 46), (-64, 10, 44), (118, 18, 28), (-120, 18, 26)):
            L.oval(cx + dx * s, cy + dy * s, q * 1.5 * s, q * .34 * s, mix(0xE2587A, 0xFFB98A, .4 + cy / 1400))
    L.shade([(0, 765), (W, 765), (W, H), (0, H)], 0xE8776A, 0x2A3F80)
    r = random.Random(6)
    for i in range(170):
        t = r.random() ** 1.3
        yy = 770 + t * 270
        x = 960 + r.gauss(0, 60 + 260 * t)
        L.rect(x - 30 * (t + .3), yy, 70 * (t + .3), 2 + 4 * t, mix(0xFFE9A8, 0xF08A6A, t), 2)
    for x0, w0, h0 in ((90, 380, 60), (1480, 330, 48)):
        L.poly([(x0 + w0 * i / 20, 768 - h0 * math.sin(math.pi * i / 20) * (1 + .18 * math.sin(i * 1.9))) for i in range(21)], 0x6B3A72)
    return L


def palm(L, x, base, h, lean, seed):
    r = random.Random(seed)
    pts = [(x + lean * (t / 12) ** 1.8, base - h * t / 12) for t in range(13)]
    L.line(pts, h * .06, 0x2A1830, h * .032)
    tx, ty = pts[-1]
    for i in range(10):
        a = math.pi * (-1.12 + 1.24 * i / 9) + r.uniform(-.08, .08)
        l = h * r.uniform(.38, .46)
        sp = [(tx + math.cos(a) * l * t, ty + math.sin(a) * l * t * .72 + l * .62 * t * t) for t in [j / 14 for j in range(15)]]
        c = mix(0x1E2A3C, 0x2E5548, r.random())
        L.line(sp, 5, c, 2)
        for j in range(1, 15):
            px, py = sp[j]
            dx, dy = px - sp[j - 1][0], py - sp[j - 1][1]
            n = math.hypot(dx, dy) or 1
            f = l * .2 * math.sin(math.pi * (j / 15) ** .7) + 6
            for s in (-1, 1):
                L.poly([(px - dx * .55, py - dy * .55), (px + dx * .4, py + dy * .4), (px + dx / n * f * .7 - s * dy / n * f * .6, py + dy / n * f * .7 + s * dx / n * f * .6 + f * .35)], c)
    for dx in (-12, 8, 0):
        L.oval(tx + dx, ty + 10 + abs(dx) * .4, 11, 11, 0x3A2030)


def summer_front():
    L = Layer()
    y = ridge(71, 985, 26)
    palm(L, 120, 1040, 620, 130, 1)
    palm(L, 330, 1050, 430, -60, 2)
    palm(L, 1800, 1040, 640, -150, 3)
    hill(L, y, 0xB4745E, 0x5B3A58)
    # ombrellone e sdraio
    L.line([(1500, 1012), (1545, 800)], 8, 0xE8DCCB)
    for i in range(6):
        a0, a1 = math.pi * (1 + i / 6), math.pi * (1 + (i + 1) / 6)
        arc = [(150 * math.cos(a0 + (a1 - a0) * k / 8), 90 * math.sin(a0 + (a1 - a0) * k / 8)) for k in range(9)]
        rot = .2
        L.poly([(1545 + u * math.cos(rot) - v * math.sin(rot), 812 + u * math.sin(rot) + v * math.cos(rot)) for u, v in arc + [(0, -8)]], (0xE64B55, 0xFFF1DD)[i % 2])
    L.line([(1590, 1020), (1660, 975), (1760, 985)], 9, 0xFFF1DD)
    L.line([(1660, 975), (1720, 925)], 9, 0xE64B55)
    L.line([(1640, 1020), (1640, 990)], 6, 0xE8DCCB)
    L.line([(1745, 1020), (1745, 986)], 6, 0xE8DCCB)
    return L


def autumn_back():
    L = sky([(0, 0x34406E), (.35, 0x8A5F84), (.62, 0xE58A5C), (.82, 0xFFC274), (1, 0xFFD890)])
    L.glow(1330, 620, 560, 0xFFE2A0, 190)
    L.oval(1330, 620, 84, 84, 0xFFF1C9)
    hill(L, ridge(81, 690, 130, .7), 0x8E5A78, 0xB9705F)
    hill(L, ridge(84, 780, 70), 0x8F4D4B, 0xA9603F)
    y = ridge(87, 850, 46)
    r = random.Random(7)
    for x in range(10, W, 34):
        h = r.uniform(46, 86)
        c = r.choice((0xB5482B, 0xD4722B, 0xC98A2E, 0x8E3B2E))
        L.oval(x + r.uniform(-9, 9), y(x) - h * .4, h * .34, h * .56, c)
    hill(L, y, 0x7E4A30, 0x6B3C2C)
    return L


def autumn_front():
    L = Layer()
    y = ridge(91, 940, 30)
    red = (0x7E2B20, 0xB5432A, 0xDB6C2C, 0xF59A3B)
    gold = (0x8A4A1C, 0xC77A24, 0xE9A437, 0xFFCB5C)
    tree(L, 600, y(600) + 10, 220, 0x3B2420, gold, 4)
    tree(L, 1310, y(1310) + 10, 200, 0x3B2420, red, 5)
    hill(L, y, 0x8A5A30, 0x40291F)
    tree(L, 180, 1000, 630, 0x35201D, red, 1)
    tree(L, 1740, 1005, 600, 0x35201D, gold, 2)
    r = random.Random(8)
    for _ in range(420):
        x = r.uniform(0, W)
        yy = y(x) + 14 + 130 * r.random()
        L.oval(x, yy, r.uniform(4, 9), r.uniform(2, 4), r.choice(red[1:] + gold[1:]), r.uniform(-.5, .5))
    return L


# ------------------------------------------------------------------ personaggi e dettagli
RED, RED_D, WHITE, SKIN = 0xD8323A, 0xA8222C, 0xF7F9FD, 0xF3BE9B


def santa():
    """Babbo Natale in piedi; il braccio che saluta è a parte."""
    L = Layer(300, 380, 6)
    L.oval(150, 370, 100, 9, hx(0x2B4470, 90))
    for x in (112, 188):
        L.rect(x - 27, 300, 54, 48, RED_D, 8)
        L.rect(x - 32, 330, 66, 38, 0x23232B, 14)
        L.rect(x - 32, 324, 62, 16, WHITE, 8)
    L.line([(74, 208), (46, 262)], 48, RED_D, 42)
    L.line([(36, 264), (56, 274)], 20, WHITE)
    L.oval(40, 288, 21, 22, 0x2C6B45)
    L.oval(150, 240, 98, 94, RED)
    L.oval(176, 246, 70, 84, 0xDE3F47)
    L.rect(56, 300, 188, 26, WHITE, 13)
    L.rect(53, 240, 194, 26, 0x23232B, 6)
    L.rect(126, 233, 48, 40, 0xFFC93C, 7)
    L.rect(137, 243, 26, 20, 0x23232B, 3)
    L.rect(140, 160, 20, 78, WHITE, 8)
    # testa
    L.oval(150, 112, 62, 60, SKIN)
    for x in (88, 212):
        L.oval(x, 116, 11, 14, SKIN)
    for x, y, r in ((95, 140, 24), (205, 140, 24), (108, 170, 27), (192, 170, 27), (130, 190, 27), (170, 190, 27), (150, 198, 26), (150, 165, 38)):
        L.oval(x, y, r, r, WHITE)
    L.oval(150, 148, 15, 10, 0x9A3038)
    L.oval(127, 138, 27, 12, 0xE6ECF6, .25)
    L.oval(173, 138, 27, 12, 0xE6ECF6, -.25)
    L.oval(127, 135, 26, 11, WHITE, .25)
    L.oval(173, 135, 26, 11, WHITE, -.25)
    for x in (108, 192):
        L.oval(x, 122, 12, 8, 0xF19C88)
    for x in (126, 174):
        L.oval(x, 104, 7, 9, 0x23232B)
        L.oval(x - 2, 101, 2.4, 2.8, 0xFFFFFF)
        L.line([(x - 11, 88), (x, 84), (x + 11, 88)], 7, WHITE)
    L.oval(150, 120, 14, 11, 0xE88A78)
    L.oval(146, 116, 4, 3, 0xF9B8A6)
    # cappello
    L.poly([(90, 80), (98, 40), (135, 12), (185, 10), (228, 34), (250, 78), (238, 84), (212, 60), (208, 80)], RED)
    L.poly([(185, 10), (228, 34), (250, 78), (238, 84), (212, 60), (200, 40)], RED_D)
    L.rect(82, 62, 136, 28, WHITE, 14)
    L.oval(246, 88, 17, 17, WHITE)
    return L.out()


def santa_arm():
    """Braccio destro, perno in (30, 130) di una tela 140x150."""
    L = Layer(140, 150, 6)
    L.line([(30, 124), (86, 66)], 48, RED, 42)
    L.line([(74, 46), (106, 78)], 20, WHITE)
    L.oval(108, 40, 22, 23, 0x2C6B45)
    L.line([(90, 40), (84, 26)], 13, 0x2C6B45)
    return L.out()


def reindeer(L, x, y, k, nose):
    """Renna in corsa verso destra, (x, y) è il centro del corpo."""
    c, d = 0x8A5A3A, 0x6A4029
    a = math.sin(k)
    for px, dx, ang, col in ((-30, -34, 0, d), (30, 30, 0, d), (-38, -10, 1, c), (36, 46, 1, c)):
        knee = (x + px + dx * .35 + 5 * a, y + 34)
        L.line([(x + px, y + 10), knee, (x + px + dx + 6 * a, y + 56 - 8 * ang)], 11, col, 6)
    L.oval(x, y, 50, 24, c)
    L.oval(x, y + 10, 38, 12, 0xA87850)
    L.oval(x - 52, y - 12, 9, 7, WHITE, .6)
    L.line([(x + 36, y - 6), (x + 62, y - 44)], 27, c, 18)
    L.oval(x + 76, y - 52, 22, 13, c, .25)
    L.oval(x + 96, y - 46, 6.5, 6.5, nose)
    L.oval(x + 74, y - 57, 3, 3.4, 0x1E1410)
    L.oval(x + 54, y - 62, 12, 5, d, .7)
    for s in (0, 8):
        L.line([(x + 62 + s, y - 62), (x + 54 + s, y - 84), (x + 62 + s, y - 102)], 5, 0xD9B98A, 3)
        L.line([(x + 56 + s, y - 84), (x + 42 + s, y - 94)], 4, 0xD9B98A, 3)
        L.line([(x + 57 + s, y - 90), (x + 74 + s, y - 98)], 4, 0xD9B98A, 3)
    L.line([(x + 30, y - 24), (x + 22, y + 22)], 7, RED)


def sleigh():
    L = Layer(900, 260, 4)
    L.line([(250, 152), (440, 130), (620, 112), (800, 98)], 4, 0xC79A4A)
    for i, (x, y) in enumerate(((410, 140), (590, 122), (770, 104))):
        reindeer(L, x, y, i * 2.1, 0xFF3B3B if i == 2 else 0x2A1A14)
    # pattini
    L.line([(36, 226), (230, 226), (262, 216), (276, 196), (268, 182)], 8, 0xFFC93C)
    for x in (80, 190):
        L.line([(x, 196), (x - 4, 224)], 7, 0xFFC93C)
    # sacco e Babbo Natale
    L.oval(84, 106, 48, 50, 0x8A5A33)
    L.oval(94, 60, 16, 12, 0x8A5A33)
    L.rect(78, 66, 32, 8, 0xFFC93C, 4)
    for x, y, c in ((56, 62, 0x4FB7FF), (70, 46, 0x2E8B57)):
        L.rect(x, y, 26, 26, c, 3)
        L.rect(x + 10, y, 6, 26, 0xFFE08A)
    L.oval(176, 134, 42, 46, RED)
    L.line([(184, 120), (236, 140)], 20, RED_D, 17)
    L.oval(244, 144, 11, 11, 0x2C6B45)
    L.oval(184, 80, 25, 25, SKIN)
    for x, y, r in ((172, 98, 15), (188, 104, 17), (202, 96, 13), (162, 88, 11)):
        L.oval(x, y, r, r, WHITE)
    L.oval(206, 82, 6, 5, 0xE88A78)
    L.oval(194, 74, 3, 3.8, 0x23232B)
    L.poly([(156, 66), (166, 40), (190, 34), (212, 64)], RED)
    L.poly([(166, 40), (190, 34), (150, 34), (126, 56), (134, 62)], RED_D)
    L.rect(153, 58, 62, 13, WHITE, 6)
    L.oval(128, 60, 9, 9, WHITE)
    # slitta
    body = [(22, 92), (40, 96), (52, 128), (110, 146), (180, 148), (232, 142), (262, 116), (284, 112), (290, 122), (272, 136), (262, 176), (236, 198), (70, 200), (36, 176), (26, 130)]
    L.poly(body, RED)
    L.poly([(36, 176), (262, 176), (236, 198), (70, 200)], RED_D)
    L.line([(22, 92), (40, 96), (52, 128), (110, 146), (180, 148), (232, 142), (262, 116), (284, 112)], 8, 0xFFC93C)
    for x in (90, 140, 190):
        L.oval(x, 170, 7, 7, 0xFFC93C)
    return L.out()


def hat_santa():
    L = Layer(200, 140, 6)
    L.poly([(34, 108), (44, 58), (78, 22), (124, 14), (164, 36), (184, 88), (170, 94), (148, 66), (158, 108)], RED)
    L.poly([(124, 14), (164, 36), (184, 88), (170, 94), (148, 66), (138, 40)], RED_D)
    L.rect(22, 96, 146, 32, WHITE, 16)
    L.oval(178, 100, 18, 18, WHITE)
    return L.out()


def hat_witch():
    L = Layer(200, 140, 6)
    L.oval(100, 116, 94, 17, 0x5A3196)
    L.poly([(48, 114), (80, 50), (96, 22), (142, 8), (122, 34), (126, 60), (152, 114)], 0x7E4BC4)
    L.poly([(142, 8), (122, 34), (126, 60), (152, 114), (112, 114), (104, 56)], 0x5A3196)
    L.poly([(48, 114), (55, 98), (100, 106), (146, 98), (152, 114), (100, 124)], 0xF57F22)
    L.rect(88, 98, 26, 26, 0xFFD36B, 4)
    L.rect(94, 104, 14, 14, 0x7E4BC4, 2)
    return L.out()


def bat():
    L = Layer(128, 64, 8)
    c = 0x160A20
    half = [(64, 24), (54, 26), (44, 16), (26, 8), (4, 14), (14, 24), (16, 38), (27, 32), (36, 42), (46, 37), (56, 50), (64, 46)]
    L.poly(half + [(128 - x, y) for x, y in reversed(half)], c)
    L.oval(64, 32, 8, 14, c)
    L.oval(64, 20, 8, 8, c)
    for s in (-1, 1):
        L.poly([(64 + s * 2, 15), (64 + s * 8, 18), (64 + s * 8, 5)], c)
        L.oval(64 + s * 3, 20, 1.6, 1.8, 0xFFB93E)
    return L.out()


def petal():
    L = Layer(32, 32, 12)
    L.poly([(16, 2), (25, 8), (27, 18), (20, 28), (16, 25), (12, 28), (5, 18), (7, 8)], 0xFFFFFF)
    return L.out()


def leaf():
    L = Layer(32, 32, 12)
    pts = [(16, 1), (19, 8), (25, 5), (24, 12), (31, 13), (26, 18), (28, 23), (20, 22), (16, 27)]
    L.poly(pts + [(32 - x, y) for x, y in reversed(pts)], 0xFFFFFF)
    L.line([(16, 10), (16, 31)], 1.6, 0xC8C8C8)
    return L.out()


def noise1(n, step, seed):
    """Rumore morbido 0..1 lungo n, con un punto casuale ogni step."""
    r = np.random.default_rng(seed)
    k = r.random(n // step + 3)
    x = np.arange(n) / step
    i = x.astype(int)
    t = x - i
    t = t * t * (3 - 2 * t)
    return k[i] * (1 - t) + k[i + 1] * t


def shade_snow(inside, depth, seed):
    """Neve: bianca in alto, azzurrina verso il basso, con grana e qualche cristallo che brilla."""
    h, w = inside.shape
    r = np.random.default_rng(seed)
    grain = np.asarray(Image.fromarray((r.random((h, w)) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.1)), float) / 255 - .5
    lump = np.asarray(Image.fromarray((r.random((h // 6 + 1, w // 6 + 1)) * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC), float) / 255 - .5
    k = np.clip(depth + lump * .34 + grain * .5, 0, 1)[..., None]
    rgb = np.array([255, 255, 255]) * (1 - k) + np.array([168, 196, 232]) * k
    rgb[(r.random((h, w)) > .994) & (inside > .9)] = 255
    out = np.zeros((h, w, 4), np.uint8)
    out[..., :3] = np.clip(rgb, 0, 255)
    out[..., 3] = np.clip(inside, 0, 1) * 255
    return Image.fromarray(out, "RGBA")


def snowcap():
    """Cumulo di neve su un pulsante largo 200 pixel GUI, a 4 pixel per unità: 816x80, il bordo del pulsante è a y 40."""
    w, h = 816, 80
    x = np.arange(w)
    edge = np.clip(np.minimum(x, w - 1 - x) / 26, 0, 1) ** .5
    top = 40 - edge * (11 + 13 * noise1(w, 96, 1) + 6 * noise1(w, 37, 2) + 2 * noise1(w, 9, 3))
    drip = np.clip(noise1(w, 30, 4) - .45, 0, 1) * 34
    bottom = 40 + edge * (3 + 4 * noise1(w, 48, 5) + drip + 1.6 * noise1(w, 7, 6))
    y = np.arange(h)[:, None]
    inside = np.clip(y - top + .5, 0, 1) * np.clip(bottom - y + .5, 0, 1)
    depth = np.clip((y - top) / np.maximum(bottom - top, 1), 0, 1) ** 1.7 * .95
    return shade_snow(inside, depth, 7)


def snowclump():
    """Quattro grumi di neve da 48x48 affiancati."""
    out = Image.new("RGBA", (192, 48), (0, 0, 0, 0))
    for i in range(4):
        yy, xx = np.mgrid[-23.5:24, -23.5:24]
        ang = np.arctan2(yy, xx)
        r = np.random.default_rng(20 + i)
        rad = 16 + sum((2.6 / (k * .6 + .5)) * np.sin(k * ang + r.random() * 6.3) for k in range(2, 7))
        d = np.hypot(xx, yy)
        out.paste(shade_snow(np.clip(rad - d + .5, 0, 1), np.clip((yy + 10) / 34, 0, 1) * .9, 30 + i), (i * 48, 0))
    return out


def rays():
    """Raggi di luce attorno ai regali."""
    yy, xx = np.mgrid[-255.5:256, -255.5:256]
    d = np.hypot(xx, yy) / 256
    ang = np.arctan2(yy, xx)
    beam = np.clip(np.cos(ang * 12) * 2.2 + .2, 0, 1) * .75 + np.clip(np.cos(ang * 7 + 1) * 2 - .6, 0, 1) * .35
    a = np.full((512, 512, 4), 255, np.uint8)
    a[..., 3] = np.clip(beam, 0, 1) * np.clip(1 - d, 0, 1) ** 1.3 * np.clip(d * 9, 0, 1) * 255
    return Image.fromarray(a, "RGBA")


def glow():
    yy, xx = np.mgrid[-31.5:32, -31.5:32]
    a = np.full((64, 64, 4), 255, np.uint8)
    a[..., 3] = np.clip(1 - np.hypot(xx, yy) / 32, 0, 1) ** 1.8 * 255
    return Image.fromarray(a, "RGBA")


SCENES = {
    "christmas": (winter_back, lambda: winter_front(True)), "winter": (winter_back, lambda: winter_front(False)),
    "halloween": (halloween_back, halloween_front), "spring": (spring_back, spring_front),
    "summer": (summer_back, summer_front), "autumn": (autumn_back, autumn_front),
}
SPRITES = [santa, santa_arm, sleigh, hat_santa, hat_witch, bat, petal, leaf, snowcap, snowclump, rays, glow]


def save(im, name):
    im.save(OUT / f"{name}.png", optimize=True)
    (OUT / f"{name}.png.mcmeta").write_text(json.dumps({"texture": {"blur": True, "clamp": True}}))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    sheet = Image.new("RGB", (1920, 1080 + 560), (70, 90, 130))
    for i, (name, (back, front)) in enumerate(SCENES.items()):
        b, f = back().out().convert("RGB"), front().out()
        save(b, name + "_back")
        save(f, name + "_front")
        b.paste(f, (0, 0), f)
        sheet.paste(b.resize((960, 540) if i < 2 else (480, 270), Image.LANCZOS), (i * 960, 0) if i < 2 else ((i - 2) * 480, 540))
    x = 10
    y = 830
    for f in SPRITES:
        im = f()
        save(im, f.__name__)
        if x + im.width > 1900:
            x, y = 10, y + 390
        sheet.paste(im, (x, y), im)
        x += im.width + 16
    if len(sys.argv) > 1:
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
