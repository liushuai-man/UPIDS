"""
生成管线缺陷测试图片
"""

import os
from PIL import Image, ImageDraw, ImageFont
import random

# 创建输出目录
output_dir = os.path.join(os.path.dirname(__file__), 'test_images')
os.makedirs(output_dir, exist_ok=True)

# 图片尺寸
WIDTH, HEIGHT = 400, 400

def draw_pipeline(draw, width, height, color='#8B7355'):
    """绘制管线"""
    # 绘制主管道（水平）
    pipe_y = height // 2
    pipe_height = 80
    draw.rectangle(
        [50, pipe_y - pipe_height//2, width - 50, pipe_y + pipe_height//2],
        fill=color,
        outline='#5C4033',
        width=3
    )
    # 管道高光
    draw.rectangle(
        [50, pipe_y - pipe_height//2 + 5, width - 50, pipe_y - pipe_height//2 + 15],
        fill='#A0926B'
    )
    return pipe_y, pipe_height

def generate_normal_pipeline():
    """生成正常管线图片"""
    img = Image.new('RGB', (WIDTH, HEIGHT), '#E8E8E8')
    draw = ImageDraw.Draw(img)
    
    # 背景纹理
    for i in range(0, WIDTH, 20):
        draw.line([(i, 0), (i, HEIGHT)], fill='#E0E0E0', width=1)
    for i in range(0, HEIGHT, 20):
        draw.line([(0, i), (WIDTH, i)], fill='#E0E0E0', width=1)
    
    # 绘制正常管线
    draw_pipeline(draw, WIDTH, HEIGHT, '#8B7355')
    
    # 添加文字标签
    try:
        font = ImageFont.truetype("arial.ttf", 20)
    except:
        font = ImageFont.load_default()
    draw.text((10, 10), "Normal Pipeline", fill='#333', font=font)
    
    filepath = os.path.join(output_dir, 'normal_pipeline_001.jpg')
    img.save(filepath, quality=95)
    print(f"Generated: {filepath}")
    return filepath

def generate_crack_defect():
    """生成裂缝缺陷图片"""
    img = Image.new('RGB', (WIDTH, HEIGHT), '#E8E8E8')
    draw = ImageDraw.Draw(img)
    
    # 背景纹理
    for i in range(0, WIDTH, 20):
        draw.line([(i, 0), (i, HEIGHT)], fill='#E0E0E0', width=1)
    for i in range(0, HEIGHT, 20):
        draw.line([(0, i), (WIDTH, i)], fill='#E0E0E0', width=1)
    
    pipe_y, pipe_height = draw_pipeline(draw, WIDTH, HEIGHT, '#8B7355')
    
    # 绘制裂缝
    crack_color = '#2C2C2C'
    # 纵向裂缝
    crack_x = random.randint(150, WIDTH - 150)
    points = []
    for y in range(pipe_y - pipe_height//2 + 10, pipe_y + pipe_height//2 - 10, 5):
        x_offset = random.randint(-3, 3)
        points.append((crack_x + x_offset, y))
    
    if len(points) > 1:
        draw.line(points, fill=crack_color, width=3)
        # 裂缝两侧的阴影
        for i in range(len(points) - 1):
            draw.line([points[i], points[i+1]], fill='#1A1A1A', width=1)
    
    # 添加文字标签
    try:
        font = ImageFont.truetype("arial.ttf", 20)
    except:
        font = ImageFont.load_default()
    draw.text((10, 10), "Crack Defect", fill='#F56C6C', font=font)
    
    filepath = os.path.join(output_dir, 'crack_defect_001.jpg')
    img.save(filepath, quality=95)
    print(f"Generated: {filepath}")
    return filepath

def generate_corrosion_defect():
    """生成腐蚀缺陷图片"""
    img = Image.new('RGB', (WIDTH, HEIGHT), '#E8E8E8')
    draw = ImageDraw.Draw(img)
    
    # 背景纹理
    for i in range(0, WIDTH, 20):
        draw.line([(i, 0), (i, HEIGHT)], fill='#E0E0E0', width=1)
    for i in range(0, HEIGHT, 20):
        draw.line([(0, i), (WIDTH, i)], fill='#E0E0E0', width=1)
    
    pipe_y, pipe_height = draw_pipeline(draw, WIDTH, HEIGHT, '#8B7355')
    
    # 绘制腐蚀区域
    corrosion_colors = ['#5C4033', '#6B4423', '#7B5B3A', '#8B6914']
    for _ in range(15):
        cx = random.randint(100, WIDTH - 100)
        cy = random.randint(pipe_y - pipe_height//2 + 10, pipe_y + pipe_height//2 - 10)
        size = random.randint(5, 20)
        color = random.choice(corrosion_colors)
        draw.ellipse([cx-size, cy-size, cx+size, cy+size], fill=color)
    
    # 添加锈迹
    for _ in range(8):
        cx = random.randint(100, WIDTH - 100)
        cy = random.randint(pipe_y - 5, pipe_y + 5)
        draw.ellipse([cx-3, cy-2, cx+3, cy+2], fill='#A0522D')
    
    # 添加文字标签
    try:
        font = ImageFont.truetype("arial.ttf", 20)
    except:
        font = ImageFont.load_default()
    draw.text((10, 10), "Corrosion Defect", fill='#E6A23C', font=font)
    
    filepath = os.path.join(output_dir, 'corrosion_defect_001.jpg')
    img.save(filepath, quality=95)
    print(f"Generated: {filepath}")
    return filepath

def generate_fracture_defect():
    """生成断裂缺陷图片"""
    img = Image.new('RGB', (WIDTH, HEIGHT), '#E8E8E8')
    draw = ImageDraw.Draw(img)
    
    # 背景纹理
    for i in range(0, WIDTH, 20):
        draw.line([(i, 0), (i, HEIGHT)], fill='#E0E0E0', width=1)
    for i in range(0, HEIGHT, 20):
        draw.line([(0, i), (WIDTH, i)], fill='#E0E0E0', width=1)
    
    # 绘制断裂的管道
    pipe_y = HEIGHT // 2
    pipe_height = 80
    
    # 左侧管道
    draw.rectangle(
        [50, pipe_y - pipe_height//2, 180, pipe_y + pipe_height//2],
        fill='#8B7355',
        outline='#5C4033',
        width=3
    )
    # 右侧管道（有偏移）
    draw.rectangle(
        [220, pipe_y - pipe_height//2 + 10, WIDTH - 50, pipe_y + pipe_height//2 + 10],
        fill='#8B7355',
        outline='#5C4033',
        width=3
    )
    
    # 断裂处
    draw.polygon(
        [(180, pipe_y - pipe_height//2), (220, pipe_y - pipe_height//2 + 10),
         (220, pipe_y + pipe_height//2 + 10), (180, pipe_y + pipe_height//2)],
        fill='#2C2C2C'
    )
    
    # 添加碎片
    for _ in range(5):
        fx = random.randint(185, 215)
        fy = random.randint(pipe_y - 20, pipe_y + 20)
        draw.rectangle([fx, fy, fx+8, fy+6], fill='#6B4423')
    
    # 添加文字标签
    try:
        font = ImageFont.truetype("arial.ttf", 20)
    except:
        font = ImageFont.load_default()
    draw.text((10, 10), "Fracture Defect", fill='#F56C6C', font=font)
    
    filepath = os.path.join(output_dir, 'fracture_defect_001.jpg')
    img.save(filepath, quality=95)
    print(f"Generated: {filepath}")
    return filepath

def generate_deformation_defect():
    """生成变形缺陷图片"""
    img = Image.new('RGB', (WIDTH, HEIGHT), '#E8E8E8')
    draw = ImageDraw.Draw(img)
    
    # 背景纹理
    for i in range(0, WIDTH, 20):
        draw.line([(i, 0), (i, HEIGHT)], fill='#E0E0E0', width=1)
    for i in range(0, HEIGHT, 20):
        draw.line([(0, i), (WIDTH, i)], fill='#E0E0E0', width=1)
    
    # 绘制变形的管道
    pipe_y = HEIGHT // 2
    pipe_height = 80
    
    # 绘制凹陷的管道
    points = []
    for x in range(50, WIDTH - 50, 5):
        # 计算凹陷
        if 150 < x < 250:
            indent = int(30 * ((x - 150) / 50) * ((250 - x) / 50) * 4)
        else:
            indent = 0
        points.append((x, pipe_y - pipe_height//2 + indent))
    
    for x in range(WIDTH - 50, 50, -5):
        if 150 < x < 250:
            indent = int(30 * ((x - 150) / 50) * ((250 - x) / 50) * 4)
        else:
            indent = 0
        points.append((x, pipe_y + pipe_height//2 - indent))
    
    draw.polygon(points, fill='#8B7355', outline='#5C4033')
    
    # 添加文字标签
    try:
        font = ImageFont.truetype("arial.ttf", 20)
    except:
        font = ImageFont.load_default()
    draw.text((10, 10), "Deformation Defect", fill='#E6A23C', font=font)
    
    filepath = os.path.join(output_dir, 'deformation_defect_001.jpg')
    img.save(filepath, quality=95)
    print(f"Generated: {filepath}")
    return filepath

def generate_leakage_defect():
    """生成泄漏缺陷图片"""
    img = Image.new('RGB', (WIDTH, HEIGHT), '#E8E8E8')
    draw = ImageDraw.Draw(img)
    
    # 背景纹理
    for i in range(0, WIDTH, 20):
        draw.line([(i, 0), (i, HEIGHT)], fill='#E0E0E0', width=1)
    for i in range(0, HEIGHT, 20):
        draw.line([(0, i), (WIDTH, i)], fill='#E0E0E0', width=1)
    
    pipe_y, pipe_height = draw_pipeline(draw, WIDTH, HEIGHT, '#8B7355')
    
    # 绘制泄漏孔
    leak_x = 200
    leak_y = pipe_y
    draw.ellipse([leak_x-8, leak_y-8, leak_x+8, leak_y+8], fill='#1A1A1A', outline='#000')
    
    # 绘制泄漏液体
    for i in range(10):
        drop_y = leak_y + 10 + i * 15
        drop_x = leak_x + random.randint(-10, 10)
        drop_size = random.randint(3, 8)
        draw.ellipse(
            [drop_x - drop_size, drop_y - drop_size//2, 
             drop_x + drop_size, drop_y + drop_size//2],
            fill='#4169E1'
        )
    
    # 添加文字标签
    try:
        font = ImageFont.truetype("arial.ttf", 20)
    except:
        font = ImageFont.load_default()
    draw.text((10, 10), "Leakage Defect", fill='#F56C6C', font=font)
    
    filepath = os.path.join(output_dir, 'leakage_defect_001.jpg')
    img.save(filepath, quality=95)
    print(f"Generated: {filepath}")
    return filepath

def generate_non_pipeline():
    """生成非管线图片（地面/墙壁）"""
    img = Image.new('RGB', (WIDTH, HEIGHT), '#808080')
    draw = ImageDraw.Draw(img)
    
    # 绘制地面纹理
    for _ in range(200):
        x = random.randint(0, WIDTH)
        y = random.randint(0, HEIGHT)
        size = random.randint(2, 8)
        color = random.choice(['#696969', '#778899', '#708090', '#5F6B6B'])
        draw.rectangle([x, y, x+size, y+size], fill=color)
    
    # 添加一些杂草
    for _ in range(5):
        x = random.randint(50, WIDTH - 50)
        y = random.randint(HEIGHT//2, HEIGHT - 50)
        for j in range(3):
            draw.line(
                [(x + j*5, y), (x + j*5 + random.randint(-10, 10), y - random.randint(20, 40))],
                fill='#228B22',
                width=2
            )
    
    # 添加文字标签
    try:
        font = ImageFont.truetype("arial.ttf", 20)
    except:
        font = ImageFont.load_default()
    draw.text((10, 10), "Non-Pipeline", fill='#333', font=font)
    
    filepath = os.path.join(output_dir, 'non_pipeline_001.jpg')
    img.save(filepath, quality=95)
    print(f"Generated: {filepath}")
    return filepath

def generate_blockage_defect():
    """生成堵塞缺陷图片"""
    img = Image.new('RGB', (WIDTH, HEIGHT), '#E8E8E8')
    draw = ImageDraw.Draw(img)
    
    # 背景纹理
    for i in range(0, WIDTH, 20):
        draw.line([(i, 0), (i, HEIGHT)], fill='#E0E0E0', width=1)
    for i in range(0, HEIGHT, 20):
        draw.line([(0, i), (WIDTH, i)], fill='#E0E0E0', width=1)
    
    pipe_y, pipe_height = draw_pipeline(draw, WIDTH, HEIGHT, '#8B7355')
    
    # 绘制堵塞物
    block_x = 180
    block_width = 60
    draw.rectangle(
        [block_x, pipe_y - pipe_height//2 + 5, block_x + block_width, pipe_y + pipe_height//2 - 5],
        fill='#654321',
        outline='#3E2723',
        width=2
    )
    
    # 添加堵塞物纹理
    for _ in range(20):
        bx = random.randint(block_x + 5, block_x + block_width - 5)
        by = random.randint(pipe_y - pipe_height//2 + 10, pipe_y + pipe_height//2 - 10)
        bs = random.randint(2, 6)
        draw.ellipse([bx, by, bx+bs, by+bs], fill='#4A3520')
    
    # 添加文字标签
    try:
        font = ImageFont.truetype("arial.ttf", 20)
    except:
        font = ImageFont.load_default()
    draw.text((10, 10), "Blockage Defect", fill='#E6A23C', font=font)
    
    filepath = os.path.join(output_dir, 'blockage_defect_001.jpg')
    img.save(filepath, quality=95)
    print(f"Generated: {filepath}")
    return filepath

if __name__ == '__main__':
    print("=" * 50)
    print("生成管线缺陷测试图片")
    print("=" * 50)
    
    # 生成各类图片
    generate_normal_pipeline()
    generate_crack_defect()
    generate_corrosion_defect()
    generate_fracture_defect()
    generate_deformation_defect()
    generate_leakage_defect()
    generate_blockage_defect()
    generate_non_pipeline()
    
    print("=" * 50)
    print(f"所有测试图片已生成到: {output_dir}")
    print("=" * 50)
