#!/usr/bin/env python3
"""全部 launcher 图标直接由 H5 原图 icon-512.png 一步缩放生成（无二次合成、无杂色）。

产物：
  mipmap-{mdpi..xxxhdpi}/ic_launcher.png          直接缩放 48/72/96/144/192
  mipmap-{mdpi..xxxhdpi}/ic_launcher_round.png   圆形遮罩（4x 超采样）
  drawable/ic_launcher_foreground.png            432px 自适应前景（直接缩放）
  drawable/ic_launcher_monochrome.png            白字形 alpha 轮廓（主题图标用）
"""
from PIL import Image, ImageDraw

SRC = '/Users/mac/Documents/code/QR-helper/public/icons/icon-512.png'
RES = '/Users/mac/Documents/code/QR-helper-Android/app/src/main/res'

base = Image.open(SRC).convert('RGBA')
assert base.size == (512, 512), base.size

for dpi, size in [('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)]:
    base.resize((size, size), Image.LANCZOS).save(f'{RES}/mipmap-{dpi}/ic_launcher.png')
    s4 = size * 4
    big = base.resize((s4, s4), Image.LANCZOS)
    mask = Image.new('L', (s4, s4), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, s4, s4), fill=255)
    big.putalpha(mask)
    big.resize((size, size), Image.LANCZOS).save(f'{RES}/mipmap-{dpi}/ic_launcher_round.png')
    print(f'  {dpi}: {size}px + round')

# 自适应图标前景：直接缩放到 432（icon 自带深色圆角底与干净边缘）
base.resize((432, 432), Image.LANCZOS).save(f'{RES}/drawable/ic_launcher_foreground.png')

# monochrome：亮字形（白 QR 框）转 alpha 轮廓，供 Android 13+ 主题图标
alpha = base.convert('L').point(lambda v: 255 if v >= 128 else 0)
mono = Image.new('RGBA', base.size, (255, 255, 255, 255))
mono.putalpha(alpha)
mono.resize((432, 432), Image.LANCZOS).save(f'{RES}/drawable/ic_launcher_monochrome.png')
print('  foreground 432px + monochrome 432px')
print('done')
