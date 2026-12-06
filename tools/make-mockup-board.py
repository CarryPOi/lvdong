from PIL import Image, ImageDraw, ImageFont
import os

base = r"C:\Users\Administrator\Desktop\律动\docs\mockups"
ui = os.path.join(base, "ui2")
files = ["01-home.png", "02-train.png", "03-plans.png", "04-editor.png",
         "05-history.png", "06-detail.png", "07-settings.png"]
labels = ["01 训练首页", "02 训练进行页", "03 计划列表", "04 计划编辑器",
          "05 历史", "06 训练详情", "07 设置"]

W, H = 390, 844
GAP = 26
TITLE_H = 110
LABEL_H = 40
COLS = 4
ROWS = 2
board_w = GAP + COLS * (W + GAP)
board_h = TITLE_H + ROWS * (H + LABEL_H + GAP) + GAP

board = Image.new("RGB", (board_w, board_h), "#05070A")
d = ImageDraw.Draw(board)

font_title = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 34)
font_sub = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 17)
font_label = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 16)

d.text((GAP + 2, 22), "律动 v1.4 · 手机 UI 视觉稿", font=font_title, fill="#F8FAFC")
d.text((GAP + 2, 70), "手机控制 · 心率广播  |  计划 / 训练 / 历史 / 设置", font=font_sub, fill="#64748B")

for i, name in enumerate(files):
    img = Image.open(os.path.join(ui, name)).convert("RGB").resize((W, H), Image.LANCZOS)
    col = i % COLS
    row = i // COLS
    x = GAP + col * (W + GAP)
    y = TITLE_H + row * (H + LABEL_H + GAP)
    d.rounded_rectangle([x - 1, y - 1, x + W, y + H], radius=18, outline="#1E293B", width=1)
    board.paste(img, (x, y))
    label = labels[i]
    tw = d.textlength(label, font=font_label)
    d.text((x + (W - tw) / 2, y + H + 10), label, font=font_label, fill="#94A3B8")

out = os.path.join(base, "00-board-v2.png")
board.save(out, "PNG")
print(out, board.size)
