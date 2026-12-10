"""把用户给的猫娘贴纸转成 Android 自适应图标前景 + 各密度 launcher 图标。

前景按 adaptive icon 的安全区（中心 66dp / 108dp）缩放，背景色由 XML 定义，
这样桌面图标能跟随 Material You 取色/主题切换。
"""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT.parent / "assets" / "sticker.webp"
RES = ROOT / "app" / "src" / "main" / "res"

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
# adaptive icon foreground canvas is 108dp; scale the artwork so the face stays
# inside the 66dp safe circle while the laptop/l ears can be gently cropped.
FOREGROUND_SCALE = 0.78
BG = (26, 58, 107, 255)  # 深海蓝，配合主题

src = Image.open(SRC).convert("RGBA")
assert src.size == (512, 512), src.size


def make_foreground(size: int) -> Image.Image:
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    target = int(size * FOREGROUND_SCALE)
    art = src.resize((target, target), Image.LANCZOS)
    # 轻微上移，让脸落在安全区中心
    x = (size - target) // 2
    y = (size - target) // 2 - int(size * 0.04)
    canvas.alpha_composite(art, (x, y))
    return canvas


def make_legacy(size: int) -> Image.Image:
    fg = make_foreground(size)
    bg = Image.new("RGBA", (size, size), BG)
    bg.alpha_composite(fg)
    return bg


for density, size in DENSITIES.items():
    folder = RES / f"mipmap-{density}"
    folder.mkdir(parents=True, exist_ok=True)
    make_legacy(size).save(folder / "ic_launcher.png")
    make_legacy(size).save(folder / "ic_launcher_round.png")
    fg_size = int(size * 108 / 48)
    make_foreground(fg_size).save(folder / "ic_launcher_foreground.png")

print("icons generated")
