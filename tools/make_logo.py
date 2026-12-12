"""Ricava tutte le versioni del logo da branding/logo-source.png: toglie lo sfondo scuro e crea PNG, ICO e icone del client.

Uso:  python tools/make_logo.py
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "branding"
ASSETS = ROOT / "client/src/main/resources/assets/buzclient"


def cut_out():
    """Il logo è ambra e crema su blu notte: il canale rosso dice quanto ogni pixel è logo e quanto è sfondo."""
    px = np.asarray(Image.open(OUT / "logo-source.png").convert("RGB")).astype(float)
    bg = np.median(px[:60, :60].reshape(-1, 3), axis=0)
    alpha = np.clip(((px[..., 0] - bg[0]) / (247 - bg[0]) - 0.12) / 0.80, 0, 1)
    # toglie dai bordi sfumati la parte di colore che viene dallo sfondo
    a = np.maximum(alpha, 0.05)[..., None]
    rgb = np.clip((px - (1 - a) * bg) / a, 0, 255)
    img = Image.fromarray(np.dstack([rgb, alpha * 255]).round().astype(np.uint8), "RGBA")
    # quadrato aderente al disegno
    x0, y0, x1, y1 = img.getchannel("A").point(lambda v: 255 if v > 40 else 0).getbbox()
    side = max(x1 - x0, y1 - y0) + 8
    out = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    out.paste(img.crop((x0, y0, x1, y1)), ((side - x1 + x0) // 2, (side - y1 + y0) // 2))
    return out


def main():
    master = cut_out().resize((1024, 1024), Image.LANCZOS)
    master.save(OUT / "logo-1024.png")
    for size in (512, 256, 128, 64):
        master.resize((size, size), Image.LANCZOS).save(OUT / f"logo-{size}.png")
    master.save(OUT / "buzclient.ico", sizes=[(s, s) for s in (16, 24, 32, 48, 64, 128, 256)])
    blur = json.dumps({"texture": {"blur": True, "clamp": True}})
    for target, size in ((ASSETS / "icon.png", 256), (ASSETS / "textures/icons/logo.png", 48)):
        master.resize((size, size), Image.LANCZOS).save(target)
        Path(str(target) + ".mcmeta").write_text(blur)
    print("logo generato in", OUT)


if __name__ == "__main__":
    main()
