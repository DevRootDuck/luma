#!/usr/bin/env python3
"""Gera os recursos de ícone do Luma a partir de design/icon_reference.png.

Uso: python3 tools/make_icons.py
Saída: app/src/main/res/mipmap-*/ic_launcher_foreground.png, drawable-nodpi/splash_icon.png,
       drawable/ic_launcher_monochrome.xml, design/luma_icon_512.png
"""
import os
import numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")

src = Image.open(os.path.join(ROOT, "design", "icon_reference.png")).convert("RGB")
arr = np.asarray(src).astype(np.int16)

# 1. Máscara da placa (tudo que não é o fundo preto puro).
mask = arr.max(axis=2) > 9
mask = ndimage.binary_closing(mask, structure=np.ones((5, 5)), iterations=2)
mask = ndimage.binary_fill_holes(mask)
labels, n = ndimage.label(mask)
sizes = ndimage.sum(mask, labels, range(1, n + 1))
mask = labels == (1 + int(np.argmax(sizes)))
ys, xs = np.where(mask)
x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
print("bbox placa:", x0, y0, x1, y1, "->", x1 - x0, "x", y1 - y0)

# Alfa suave nas bordas.
alpha = Image.fromarray((mask * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.2))
rgba = src.copy().convert("RGBA")
rgba.putalpha(alpha)
plate = rgba.crop((x0, y0, x1, y1))
side = max(plate.size)
square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
square.paste(plate, ((side - plate.width) // 2, (side - plate.height) // 2))
plate = square


def place(canvas_px, plate_px):
    canvas = Image.new("RGBA", (canvas_px, canvas_px), (0, 0, 0, 0))
    p = plate.resize((plate_px, plate_px), Image.LANCZOS)
    canvas.paste(p, ((canvas_px - plate_px) // 2, (canvas_px - plate_px) // 2), p)
    return canvas


# 2. Camada de primeiro plano adaptativa (108dp; placa de 68dp dentro da zona segura).
for folder, d in (("mdpi", 1.0), ("hdpi", 1.5), ("xhdpi", 2.0), ("xxhdpi", 3.0), ("xxxhdpi", 4.0)):
    out_dir = os.path.join(RES, f"mipmap-{folder}")
    os.makedirs(out_dir, exist_ok=True)
    place(round(108 * d), round(68 * d)).save(os.path.join(out_dir, "ic_launcher_foreground.png"), optimize=True)

# 3. Ícone da splash (288dp, placa de 192dp).
os.makedirs(os.path.join(RES, "drawable-nodpi"), exist_ok=True)
place(576, 384).save(os.path.join(RES, "drawable-nodpi", "splash_icon.png"), optimize=True)

# 4. Logo para a tela "Sobre" e Play Store (512).
plate.resize((512, 512), Image.LANCZOS).save(os.path.join(RES, "drawable-nodpi", "luma_logo.png"), optimize=True)
bg = Image.new("RGBA", (512, 512), (0, 0, 0, 255))
bg.alpha_composite(place(512, 480))
bg.convert("RGB").save(os.path.join(ROOT, "design", "luma_icon_512.png"), optimize=True)


# 5. Ícone monocromático (vetor 108x108, símbolos dentro da zona segura).
def circle(cx, cy, r):
    return f"M{cx - r},{cy} a{r},{r} 0 1,0 {2 * r},0 a{r},{r} 0 1,0 {-2 * r},0 z"


paths = [
    # anel externo da lente
    ('stroke', circle(54, 58, 19), 3.4),
    # lente interna
    ('stroke', circle(54, 58, 10.5), 2.4),
    ('fill', circle(54, 58, 3.6), None),
    # símbolo Live Photo
    ('stroke', circle(37, 38, 5.2), 1.8),
    ('fill', circle(37, 38, 2.1), None),
    # ponto do sensor
    ('fill', circle(73, 37, 2.7), None),
    # raio
    ('fill', "M75,63 L68.5,72.5 L72.4,72.5 L70.2,81 L77.5,70.8 L73.4,70.8 Z", None),
]
body = []
for kind, d, w in paths:
    if kind == 'fill':
        body.append(f'    <path android:fillColor="#FFFFFFFF" android:pathData="{d}"/>')
    else:
        body.append(f'    <path android:strokeColor="#FFFFFFFF" android:strokeWidth="{w}" android:fillColor="#00000000" android:pathData="{d}"/>')
xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
       '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
       '    android:width="108dp" android:height="108dp"\n'
       '    android:viewportWidth="108" android:viewportHeight="108">\n' + "\n".join(body) + "\n</vector>\n")
os.makedirs(os.path.join(RES, "drawable"), exist_ok=True)
with open(os.path.join(RES, "drawable", "ic_launcher_monochrome.xml"), "w") as f:
    f.write(xml)

# Pré-visualização para conferência (máscara circular e squircle simulados).
prev = Image.new("RGBA", (432 * 2, 432), (20, 20, 24, 255))
fg = place(432, 272)
bgl = Image.new("RGBA", (432, 432), (10, 10, 14, 255))
bgl.alpha_composite(fg)
circ = Image.new("L", (432, 432), 0)
from PIL import ImageDraw
ImageDraw.Draw(circ).ellipse((36, 36, 396, 396), fill=255)
a = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
a.paste(bgl, (0, 0), circ)
prev.alpha_composite(a, (0, 0))
sq = Image.new("L", (432, 432), 0)
ImageDraw.Draw(sq).rounded_rectangle((36, 36, 396, 396), radius=100, fill=255)
b = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
b.paste(bgl, (0, 0), sq)
prev.alpha_composite(b, (432, 0))
prev.convert("RGB").save("/tmp/icon_preview.png")
print("ok")
