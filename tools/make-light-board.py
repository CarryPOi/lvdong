from PIL import Image, ImageDraw, ImageFont
import os

base = r"C:\Users\Administrator\Desktop\律动\docs\mockups"
ui = os.path.join(base, "light", "final2")
files = ["01-home.png", "02-train.png", "03-plans.png", "04-editor.png",
         "05-history.png", "06-detail.png", "07-settings.png"]
labels = ["01 训练首页", "02 训练进行页", "03 计划列表", "04 计划编辑器",
          "05 历史", "06 训练详情", "07 设置"]

W, H = 390, 844
GAP = 26
TITLE_H = 112
LABEL_H = 38
COLS = 4
ROWS = 2
board_w = GAP + COLS * (W + GAP)
board_h = TITLE_H + ROWS * (H + LABEL_H + GAP) + GAP

board = Image.new("RGB", (board_w, board_h), "#E7E9ED")
d = ImageDraw.Draw(board)

font_title = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 32)
font_sub = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 16)
font_label = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 15)

d.text((GAP + 2, 24), "律动 v1.4 · 简约白 UI", font=font_title, fill="#0A0A0A")
d.text((GAP + 2, 70), "参考 小梦的词书 · 白底 / 细线 / 黑白大字 / 蓝色点缀 / 编号导航", font=font_sub, fill="#6B7280")

for i, name in enumerate(files):
    img = Image.open(os.path.join(ui, name)).convert("RGB").resize((W, H), Image.LANCZOS)
    col = i % COLS
    row = i // COLS
    x = GAP + col * (W + GAP)
    y = TITLE_H + row * (H + LABEL_H + GAP)
    d.rounded_rectangle([x - 1, y - 1, x + W, y + H], radius=10, outline="#D5D8DD", width=1)
    board.paste(img, (x, y))
    label = labels[i]
    tw = d.textlength(label, font=font_label)
    d.text((x + (W - tw) / 2, y + H + 9), label, font=font_label, fill="#4B5563")

out = os.path.join(base, "00-light-board-v2.png")
board.save(out, "PNG")
print(out, board.size)
