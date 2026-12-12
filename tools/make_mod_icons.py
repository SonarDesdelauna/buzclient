"""Disegna le icone originali delle mod di BuzClient: tratto bianco su trasparente, griglia 24x24.
Il colore viene applicato dal client. Uso: python tools/make_mod_icons.py [anteprima.png]"""
import json
import math
import os
import sys

from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "client/src/main/resources/assets/buzclient/textures")
SIZE, S = 48, 32  # pixel finali, pixel di disegno per unità
W = 2.0


class Pen:
    def __init__(self):
        self.im = Image.new("L", (24 * S, 24 * S), 0)
        self.d = ImageDraw.Draw(self.im)

    def dot(self, x, y, r=1.4, v=255):
        self.d.ellipse([(x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S], fill=v)

    def line(self, *p, w=W, close=False, v=255):
        pts = list(zip(p[::2], p[1::2]))
        if close:
            pts.append(pts[0])
        for (x1, y1), (x2, y2) in zip(pts, pts[1:]):
            n = math.hypot(x2 - x1, y2 - y1) or 1
            ox, oy = -(y2 - y1) / n * w / 2, (x2 - x1) / n * w / 2
            self.fill(x1 + ox, y1 + oy, x2 + ox, y2 + oy, x2 - ox, y2 - oy, x1 - ox, y1 - oy, v=v)
        for x, y in pts:
            self.dot(x, y, w / 2, v)

    def fill(self, *p, v=255):
        self.d.polygon([(a * S, b * S) for a, b in zip(p[::2], p[1::2])], fill=v)

    def arc(self, cx, cy, r, a=0, b=360, w=W):
        p = []
        for i in range(91):
            t = math.radians(a + (b - a) * i / 90)
            p += [cx + r * math.cos(t), cy + r * math.sin(t)]
        self.line(*p, w=w)

    def rect(self, x1, y1, x2, y2, r=2, w=W):
        h = w / 2
        self.d.rounded_rectangle([(x1 - h) * S, (y1 - h) * S, (x2 + h) * S, (y2 + h) * S], (r + h) * S,
                                 outline=255, width=int(w * S))

    def box(self, x1, y1, x2, y2, r=0.8, v=255):
        self.d.rounded_rectangle([x1 * S, y1 * S, x2 * S, y2 * S], r * S, fill=v)


def watermark(p):  # esagono con la B
    p.line(12, 2, 20.7, 7, 20.7, 17, 12, 22, 3.3, 17, 3.3, 7, close=True)
    p.line(9.5, 12, 9.5, 7.5, 12.5, 7.5)
    p.line(9.5, 12, 9.5, 16.5, 13, 16.5)
    p.line(9.5, 12, 13, 12)
    p.arc(12.5, 9.75, 2.25, -90, 90)
    p.arc(13, 14.25, 2.25, -90, 90)


def fps(p):  # schermo con grafico
    p.rect(2.5, 4, 21.5, 16.5)
    p.line(8, 21, 16, 21)
    p.line(12, 17, 12, 21)
    p.line(6, 11, 9, 11, 11, 7.5, 13.5, 13, 15, 10, 18, 10, w=1.7)


def cps(p):  # mouse con tasto premuto
    p.rect(5.5, 2.5, 18.5, 21.5, 6.5)
    p.line(12, 3, 12, 10)
    p.line(5.5, 10.5, 18.5, 10.5)
    p.fill(12, 3, 12, 10.5, 5.5, 10.5, 5.5, 8, 7.5, 4.2)


def keystrokes(p):  # WASD
    p.box(8.2, 3.5, 15.8, 11, 1.8)
    for x in (0.6, 8.2, 15.8):
        p.rect(x + 1.4, 14, x + 6.2, 19.5, 1, 1.8)


def ping(p):  # barre del segnale
    for i, h in enumerate((4, 8.5, 13, 18)):
        p.box(1.8 + i * 5.5, 21 - h, 5.6 + i * 5.5, 21, 1.2)


def coordinates(p):  # segnaposto
    p.arc(12, 9.5, 7, 152, 388)
    p.line(5.8, 12.8, 12, 21.5, 18.2, 12.8)
    p.dot(12, 9.5, 2.6)


def compass(p):
    p.arc(12, 12, 9.5)
    p.fill(16.8, 7.2, 13.6, 13.6, 10.4, 10.4)
    p.line(16.8, 7.2, 13.6, 13.6, 7.2, 16.8, 10.4, 10.4, close=True, w=1.5)


def armor(p):  # scudo
    p.line(12, 2.5, 20, 5.5, 20, 11.5, 18.5, 16, 15.5, 19.3, 12, 21.5, 8.5, 19.3, 5.5, 16, 4, 11.5, 4, 5.5, close=True)
    p.fill(12, 5, 17.8, 7.2, 17.8, 11.5, 16.5, 15, 14.5, 17.6, 12, 19)


def effects(p):  # ampolla
    p.line(8.5, 2.5, 15.5, 2.5)
    p.line(10, 3, 10, 9, 4.2, 18.5, 5.5, 21.5, 18.5, 21.5, 19.8, 18.5, 14, 9, 14, 3)
    p.fill(7.5, 15.2, 16.5, 15.2, 18.8, 19, 18, 21, 6, 21, 5.2, 19)


def item_counter(p):  # cassa
    p.line(12, 2.5, 20.5, 7, 20.5, 17, 12, 21.5, 3.5, 17, 3.5, 7, close=True)
    p.line(3.5, 7, 12, 11.5, 20.5, 7)
    p.line(12, 11.5, 12, 21.5)


def totem_pops(p):  # cuore spezzato
    p.arc(7.5, 8.5, 5, 140, 315)
    p.arc(16.5, 8.5, 5, 225, 400)
    p.line(3.7, 11.7, 12, 20.8, 20.3, 11.7)
    p.line(11, 5, 13.8, 9, 10.2, 12, 12.6, 15.5, w=1.8)


def crystal_pvp(p):  # gemma
    p.line(12, 1.8, 19, 8.5, 12, 22.2, 5, 8.5, close=True)
    p.line(5, 8.5, 12, 11.2, 19, 8.5)
    p.fill(12, 11.2, 19, 8.5, 12, 22.2)


def clock(p):
    p.arc(12, 12, 9.5)
    p.line(12, 6.3, 12, 12, 16, 14.3)


def server(p):
    for y in (3.5, 14):
        p.rect(3, y, 21, y + 6.5)
        p.dot(7, y + 3.25, 1.3)
        p.line(12, y + 3.25, 17, y + 3.25, w=1.7)


def combo(p):  # fulmine
    bolt = (13.3, 2.5, 4.5, 13.5, 11, 13.5, 10.3, 21.5, 19.5, 10.2, 13, 10.2)
    p.fill(*bolt)
    p.line(*bolt, close=True, w=1.4)


def reach(p):  # mirino
    p.arc(12, 12, 7.5)
    p.dot(12, 12, 2)
    for a in ((12, 1.5, 12, 6), (12, 18, 12, 22.5), (1.5, 12, 6, 12), (18, 12, 22.5, 12)):
        p.line(*a)


def speed(p):  # tachimetro
    p.arc(12, 14, 9.5, 155, 385)
    p.line(12, 14, 16.2, 8.8, w=2.2)
    p.dot(12, 14, 2.2)
    p.line(7.5, 20, 16.5, 20)


def memory(p):  # chip
    p.rect(5.5, 5.5, 18.5, 18.5)
    p.box(9, 9, 15, 15, 1)
    for t in (8.5, 12, 15.5):
        for a in ((t, 2, t, 5), (t, 19, t, 22), (2, t, 5, t), (19, t, 22, t)):
            p.line(*a, w=1.5)


def saturation(p):  # forchetta e coltello
    p.line(3.5, 2.5, 3.5, 8, 5, 10.5, 9, 10.5, 10.5, 8, 10.5, 2.5)
    p.line(7, 2.5, 7, 21.5)
    blade = (18.5, 2.5, 15.5, 5.5, 14.5, 10, 14.8, 14, 18.5, 14)
    p.fill(*blade)
    p.line(*blade)
    p.line(18.5, 2.5, 18.5, 21.5)


def scoreboard(p):  # podio
    p.line(2.5, 21, 2.5, 14, 8.7, 14)
    p.line(8.7, 21, 8.7, 9, 15.3, 9, 15.3, 21)
    p.line(15.3, 16.5, 21.5, 16.5, 21.5, 21)
    p.line(2.5, 21, 21.5, 21)
    p.dot(12, 4.3, 2.3)


def bossbar(p):  # corona sopra la barra
    crown = (5, 12.5, 4, 4, 8.5, 7.5, 12, 2.5, 15.5, 7.5, 20, 4, 19, 12.5)
    p.line(*crown, close=True)
    p.rect(2.5, 17, 21.5, 21, 2, 1.7)
    p.box(3, 17.5, 14, 20.5, 1.2)


def now_playing(p):  # doppia nota
    p.line(8.6, 18, 8.6, 5.5, 19.6, 3, 19.6, 15.8)
    p.line(8.6, 9, 19.6, 6.5)
    p.dot(6, 18, 3.6)
    p.dot(17, 15.8, 3.6)


def lyrics_karaoke(p):  # microfono
    p.box(8, 1.8, 16, 14.2, 4)
    p.arc(12, 10.5, 7.2, 0, 180)
    p.line(12, 17.7, 12, 21.5)
    p.line(8, 21.5, 16, 21.5)


def close(p):
    p.line(5, 5, 19, 19, w=2.8)
    p.line(19, 5, 5, 19, w=2.8)


def back(p):
    p.line(20, 12, 4, 12, w=2.8)
    p.line(11, 5, 4, 12, 11, 19, w=2.8)


def left(p):
    p.line(15.5, 4.5, 8.5, 12, 15.5, 19.5, w=3)


def right(p):
    p.line(8.5, 4.5, 15.5, 12, 8.5, 19.5, w=3)


def edit(p):  # matita
    p.line(3, 21, 4.3, 15.8, 16.5, 3.6, 20.4, 7.5, 8.2, 19.7, close=True)
    p.line(13.6, 6.5, 17.5, 10.4)


def settings(p):  # ingranaggio
    for i in range(8):
        a = math.radians(i * 45)
        c, s = math.cos(a), math.sin(a)
        p.line(12 + 7.5 * c, 12 + 7.5 * s, 12 + 9.6 * c, 12 + 9.6 * s, w=3.6)
    p.dot(12, 12, 8)
    p.dot(12, 12, 3.4, 0)


def language(p):  # globo
    p.arc(12, 12, 9.5)
    p.line(2.5, 12, 21.5, 12, w=1.8)
    e = []
    for i in range(91):
        t = math.radians(i * 4)
        e += [12 + 4.3 * math.cos(t), 12 + 9.5 * math.sin(t)]
    p.line(*e, w=1.8)


def theme(p):  # tavolozza
    e = []
    for i in range(76):
        t = math.radians(40 + i * 4)
        e += [12 + 9.5 * math.cos(t), 12 + 9.5 * math.sin(t)]
    p.line(*e)
    p.line(19.3, 18.1, 15.5, 15.2, 14.6, 17, 15, 21)
    for x, y in ((7, 12.5), (9, 7.7), (14, 6.8), (17.4, 10.6)):
        p.dot(x, y, 1.6)


def freelook(p):  # occhio con freccia che gira attorno
    e = []
    for i in range(61):
        x = -1 + 2 * i / 60
        e += [12 + 9.5 * x, 10 - 6 * (1 - x * x)]
    p.line(*e)
    e = []
    for i in range(61):
        x = -1 + 2 * i / 60
        e += [12 + 9.5 * x, 10 + 6 * (1 - x * x)]
    p.line(*e)
    p.dot(12, 10, 3)
    p.line(4, 17.5, 8, 20.3, 12, 21, 16, 20.3, 20, 17.5, w=1.8)
    p.line(20.4, 21, 20, 17.5, 16.4, 17.4, w=1.8)


def zoom(p):  # lente con il più
    p.arc(10, 10, 7)
    p.line(15.2, 15.2, 21, 21, w=2.8)
    p.line(10, 7, 10, 13)
    p.line(7, 10, 13, 10)


def flight_speed(p):  # ala con linee di velocità
    p.line(9, 18.5, 21.5, 3.5, 20.5, 10.5, 17, 12, 18, 14.5, 13.5, 15.2, 13.8, 18.5, close=True)
    p.line(2, 7, 11, 7)
    p.line(3.5, 12, 8.5, 12)
    p.line(2, 17, 5.5, 17)


def play(p):
    tri = (7.5, 4.5, 20, 12, 7.5, 19.5)
    p.fill(*tri)
    p.line(*tri, close=True, w=2.4)


def pause(p):
    p.box(5, 3.5, 10, 20.5, 1.6)
    p.box(14, 3.5, 19, 20.5, 1.6)


def next(p):
    tri = (4.5, 5, 15, 12, 4.5, 19)
    p.fill(*tri)
    p.line(*tri, close=True, w=2)
    p.box(17.5, 4, 20.7, 20, 1.4)


def previous(p):
    tri = (19.5, 5, 9, 12, 19.5, 19)
    p.fill(*tri)
    p.line(*tri, close=True, w=2)
    p.box(3.3, 4, 6.5, 20, 1.4)


def shuffle(p):
    p.line(2.5, 6.5, 6.5, 6.5, 14.5, 17.5, 20.5, 17.5, w=2.5)
    p.line(2.5, 17.5, 6.5, 17.5, 8.8, 14.4, w=2.5)
    p.line(12.2, 9.6, 14.5, 6.5, 20.5, 6.5, w=2.5)
    p.line(17.5, 3.2, 21, 6.5, 17.5, 9.8, w=2.5)
    p.line(17.5, 14.2, 21, 17.5, 17.5, 20.8, w=2.5)


def repeat(p):
    p.line(3.5, 11, 3.5, 6.5, 20, 6.5, w=2.5)
    p.line(16.8, 3, 20.5, 6.5, 16.8, 10, w=2.5)
    p.line(20.5, 13, 20.5, 17.5, 4, 17.5, w=2.5)
    p.line(7.2, 14, 3.5, 17.5, 7.2, 21, w=2.5)


def repeat_one(p):
    repeat(p)
    p.line(10.8, 10.6, 12.4, 9.8, 12.4, 14.4, w=1.9)


def disc(p):
    p.dot(12, 12, 11.6)


def ring(p):
    p.arc(12, 12, 10.6, w=1.8)


PLAYER = [play, pause, next, previous, shuffle, repeat, repeat_one]
UI = PLAYER + [disc, ring, close, back, left, right, edit, settings, language, theme]
ICONS = [watermark, fps, cps, keystrokes, ping, coordinates, compass, armor, effects, item_counter, totem_pops, crystal_pvp,
         clock, server, combo, reach, speed, memory, saturation, scoreboard, bossbar, now_playing, lyrics_karaoke,
         freelook, flight_speed, zoom]


def main():
    for folder in ("mods", "icons"):
        os.makedirs(os.path.join(OUT, folder), exist_ok=True)
    sheet = Image.new("RGB", (6 * 120, 8 * 100), (20, 24, 36))
    for i, f in enumerate(ICONS + UI):
        p = Pen()
        f(p)
        size = 32 if f in PLAYER else SIZE  # i pulsanti del lettore si disegnano piccoli
        a = p.im.resize((size, size), Image.LANCZOS)
        im = Image.new("RGBA", a.size, (255, 255, 255, 0))
        im.putalpha(a)
        path = os.path.join(OUT, "icons" if f in UI else "mods", f.__name__ + ".png")
        im.save(path)
        with open(path + ".mcmeta", "w") as m:
            json.dump({"texture": {"blur": True, "clamp": True}}, m)
        x, y = i % 6 * 120, i // 6 * 100
        sheet.paste((255, 255, 255), (x + 5, y + 14), p.im.resize((72, 72), Image.LANCZOS))
        sheet.paste((255, 255, 255), (x + 85, y + 36), p.im.resize((28, 28), Image.LANCZOS))
    if len(sys.argv) > 1:
        sheet.save(sys.argv[1])


main()
