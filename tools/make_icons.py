"""生成「白底淡蓝框」launcher 图标（做法参照 md3music 的 build_icon_v2.py B 方案）。

- 源图 assets/sticker.webp：透明底猫娘贴纸，裁到内容 bbox 后居中放进自适应图标 108dp 画布
- 背景层 drawable/ic_launcher_background.xml：纯白满版 + 淡蓝圆角细框 #B0D4FF，
  画在 72/108 可见区内（4% 内缩、22% 圆角、1.4% 线宽），不会被系统遮罩裁掉
- 前景层 mipmap-*/ic_launcher_foreground.png：透明底角色，最长边占画布 60%
- 兼容层 ic_launcher.png（圆角方形）/ ic_launcher_round.png（圆形）：取自适应可见区
  （中间 72/108）合成后烘焙白底蓝框 + 角色
- 不生成 monochrome 单色层：旧版把整张彩色贴纸当 monochrome 声明，系统主题图标会把它
  重绘成黑底白剪影；去掉 monochrome 后桌面始终显示白底蓝框原图
- 预览图 design/app-icon-preview.png：新旧对比 + 圆角/圆形 + 小尺寸 + 图层拆解
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT.parent / "assets" / "sticker.webp"
RES = ROOT / "app" / "src" / "main" / "res"
PREVIEW = ROOT / "design" / "app-icon-preview.png"

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
S = 1024  # 108dp 画布主尺寸
VIS = int(S * 72 / 108)  # 自适应图标可见区 72/108
FRAME_INSET = (S - VIS) // 2 + round(VIS * 0.04)
FRAME_RADIUS = round(VIS * 0.22)
FRAME_WIDTH = round(S * 0.014)
FRAME_COLOR = (176, 212, 255, 255)  # #B0D4FF 淡蓝细框
BG_COLOR = (255, 255, 255, 255)  # 纯白满版
CONTENT_FILL = 0.60  # 角色最长边占 108dp 画布的比例（留在 66dp 安全区内）
OLD_BG = (26, 58, 107, 255)  # 旧版深海蓝底，仅用于预览对比


def rounded_mask(size: int, radius: float, circle: bool = False) -> Image.Image:
    """4x 超采样圆角/圆形遮罩，抗锯齿。"""
    m = Image.new("L", (size * 4, size * 4), 0)
    d = ImageDraw.Draw(m)
    if circle:
        d.ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
    else:
        d.rounded_rectangle((0, 0, size * 4 - 1, size * 4 - 1), radius=radius * 4, fill=255)
    return m.resize((size, size), Image.LANCZOS)


def build_masters():
    """按 108dp 画布主尺寸生成背景 / 前景两层。"""
    src = Image.open(SRC).convert("RGBA")
    arr = np.array(src)
    ys, xs = np.where(arr[..., 3] > 8)
    body = src.crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))
    bw, bh = body.size
    scale = S * CONTENT_FILL / max(bw, bh)
    tw, th = round(bw * scale), round(bh * scale)
    body = body.resize((tw, th), Image.LANCZOS)

    fg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    fg.alpha_composite(body, ((S - tw) // 2, (S - th) // 2))

    bg = Image.new("RGBA", (S, S), BG_COLOR)
    d = ImageDraw.Draw(bg)
    d.rounded_rectangle(
        [FRAME_INSET, FRAME_INSET, S - FRAME_INSET, S - FRAME_INSET],
        radius=FRAME_RADIUS,
        outline=FRAME_COLOR,
        width=FRAME_WIDTH,
    )
    return bg, fg


def compose_visible(bg: Image.Image, fg: Image.Image, size: int) -> Image.Image:
    """合成 108dp 画布后取中间可见区，缩到 size 并套圆角遮罩（兼容层与预览用）。"""
    comp = bg.copy()
    comp.alpha_composite(fg)
    ox = (S - VIS) // 2
    crop = comp.crop((ox, ox, ox + VIS, ox + VIS)).resize((size, size), Image.LANCZOS)
    crop.putalpha(rounded_mask(size, round(size * 0.22)))
    return crop


def compose_round(fg: Image.Image, size: int) -> Image.Image:
    """圆形兼容层：白底圆 + 圆形淡蓝细环 + 角色，避免圆角方框被圆形遮罩切出断角。"""
    ss = 4
    big = Image.new("RGBA", (size * ss, size * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    d.ellipse((0, 0, size * ss - 1, size * ss - 1), fill=BG_COLOR)
    inset = round(size * ss * 0.04)
    d.ellipse(
        (inset, inset, size * ss - 1 - inset, size * ss - 1 - inset),
        outline=FRAME_COLOR,
        width=round(size * ss * 0.014),
    )
    canvas = big.resize((size, size), Image.LANCZOS)
    ox = (S - VIS) // 2
    fg_vis = fg.crop((ox, ox, ox + VIS, ox + VIS)).resize((size, size), Image.LANCZOS)
    canvas.alpha_composite(fg_vis)
    canvas.putalpha(rounded_mask(size, 0, circle=True))
    return canvas


def old_icon(size: int) -> Image.Image:
    """旧版：深海蓝底 + 同款贴纸（仅预览对比）。"""
    src = Image.open(SRC).convert("RGBA")
    canvas = Image.new("RGBA", (size, size), OLD_BG)
    target = int(size * 0.78)
    art = src.resize((target, target), Image.LANCZOS)
    canvas.alpha_composite(art, ((size - target) // 2, (size - target) // 2 - int(size * 0.04)))
    canvas.putalpha(rounded_mask(size, round(size * 0.22)))
    return canvas


def main():
    bg, fg = build_masters()

    for density, size in DENSITIES.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        # 兼容层：圆角方形 + 圆形
        compose_visible(bg, fg, size).save(folder / "ic_launcher.png", optimize=True)
        compose_round(fg, size).save(folder / "ic_launcher_round.png", optimize=True)
        # 自适应层：108/48 倍的前景
        layer = int(size * 108 / 48)
        fg.resize((layer, layer), Image.LANCZOS).save(folder / "ic_launcher_foreground.png", optimize=True)
        # 旧版遗留的单色层文件不再使用，顺手清掉
        stale = folder / "ic_launcher_monochrome.png"
        if stale.exists():
            stale.unlink()

    # 预览图：新旧对比 + 圆角/圆形 + 小尺寸 + 图层拆解
    try:
        font = ImageFont.truetype("C:/Windows/Fonts/msyh.ttc", 20)
    except OSError:
        font = ImageFont.load_default()

    cell = 300
    pad = 44
    sheet = Image.new("RGB", (cell * 4 + pad * 5, 780), (238, 242, 248))
    d = ImageDraw.Draw(sheet)

    def label(x, y, text):
        d.text((x, y), text, fill=(40, 50, 70), font=font)

    new_round = compose_visible(bg, fg, cell)
    new_circle = compose_round(fg, cell)
    old = old_icon(cell)

    # 第一行：旧版 / 新版圆角 / 新版圆形 / 小尺寸模拟
    row1 = 56
    for i, (title, img) in enumerate([
        ("旧版 · 深海蓝底", old),
        ("新版 · 白底淡蓝框", new_round),
        ("新版 · 圆形遮罩", new_circle),
    ]):
        x = pad + i * (cell + pad)
        label(x, 18, title)
        sheet.paste(img.convert("RGB"), (x, row1), img)

    x4 = pad + 3 * (cell + pad)
    label(x4, 18, "桌面小尺寸（48 / 72 / 96 px）")
    for j, s in enumerate((48, 72, 96)):
        small = compose_visible(bg, fg, s)
        sheet.paste(small.convert("RGB"), (x4 + j * 86, row1 + 90), small)

    # 第二行：图层拆解 + 深色壁纸效果
    row2 = 430
    for i, (title, layer) in enumerate([
        ("背景层（矢量白底 + 淡蓝框）", bg),
        ("前景层（透明底角色）", fg),
        ("合成后（桌面看到的整图）", new_round),
    ]):
        x = pad + i * (cell + pad)
        label(x, row2, title)
        thumb = layer.resize((cell, cell), Image.LANCZOS)
        tile = Image.new("RGB", (cell, cell), (255, 255, 255))
        tile.paste(thumb.convert("RGB"), (0, 0), thumb)
        sheet.paste(tile, (x, row2 + 38))
        d.rectangle([x, row2 + 38, x + cell - 1, row2 + 38 + cell - 1], outline=(200, 208, 220), width=2)

    x = pad + 3 * (cell + pad)
    label(x, row2, "深色壁纸上的效果")
    dark = Image.new("RGB", (cell, cell), (28, 32, 40))
    big = new_round.resize((round(cell * 0.72), round(cell * 0.72)), Image.LANCZOS)
    dark.paste(big.convert("RGB"), ((cell - big.width) // 2, (cell - big.height) // 2), big)
    sheet.paste(dark, (x, row2 + 38))

    sheet.save(PREVIEW)
    print("icons generated; preview ->", PREVIEW)


if __name__ == "__main__":
    main()
