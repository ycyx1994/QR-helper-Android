#!/usr/bin/env python3
"""生成 Android 启动图标：
- mipmap-{mdpi..xxxhdpi}/ic_launcher.png（圆角方块原图）
- mipmap-*/ic_launcher_round.png（圆形裁切）
- drawable/ic_launcher_foreground.png（自适应图标前景：字形置于 108dp 画布安全区）
- values/ic_launcher_background.xml（背景色）
来源：/Users/mac/Documents/code/QR-helper/public/icons/icon-512.png（深底白字圆角方块）
"""
from PIL import Image, ImageDraw
import os

SRC = '/Users/mac/Documents/code/QR-helper/public/icons/icon-512.png'
RES = '/Users/mac/Documents/code/QR-helper-Android/app/src/main/res'

src = Image.open(SRC).convert('RGBA')

# legacy：直接缩放（图标自带圆角方块 + 透明四角）
for dpi, size in [('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)]:
    d = os.path.join(RES, f'mipmap-{dpi}')
    os.makedirs(d, exist_ok=True)
    img = src.resize((size, size), Image.LANCZOS)
    img.save(os.path.join(d, 'ic_launcher.png'))

    # round：圆形遮罩（外扩到四角透明区，让圆尽量大）
    circle = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    mask = Image.new('L', (size * 4, size * 4), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
    mask = mask.resize((size, size), Image.LANCZOS)
    circle.paste(img, (0, 0), mask)
    circle.save(os.path.join(d, 'ic_launcher_round.png'))

# 自适应前景：108dp 画布 @4x = 432px；内容缩到 66dp 安全区（264px）
FG = 432
fg = Image.new('RGBA', (FG, FG), (0, 0, 0, 0))
inner = src.resize((264, 264), Image.LANCZOS)
fg.paste(inner, ((FG - 264) // 2, (FG - 264) // 2), inner)
dd = os.path.join(RES, 'drawable')
os.makedirs(dd, exist_ok=True)
fg.save(os.path.join(dd, 'ic_launcher_foreground.png'))

# 背景色：取图标主底色
print('bg sample:', src.getpixel((256, 100)))
