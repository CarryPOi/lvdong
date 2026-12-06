# -*- coding: utf-8 -*-
"""律动 v1.9 设计稿：渲染手机界面效果图（输出 docs/mockups/v19-ui-board.png）。"""
import os
import random
from PIL import Image, ImageDraw, ImageFont

BASE = r"C:\Users\Administrator\Desktop\律动\docs\mockups"
OUT = os.path.join(BASE, "v19-ui-board.png")

W, H = 390, 844
GAP = 24
TITLE_H = 118
LABEL_H = 38
COLS, ROWS = 5, 2

SOFT = "#F3F4F6"
PAPER = "#FFFFFF"
LINE = "#E5E7EB"
INK = "#0A0A0A"
BLUE = "#2563EB"
BLUE_PALE = "#DBEAFE"
BLUE_SOFT = "#93C5FD"
BLUE_LINE = "#C9D9F8"
GRAY = "#6B7280"
MUTED = "#9CA3AF"
SOFT2 = "#F7F8FA"
GREEN = "#15803D"
GREEN_PALE = "#F0FDF4"
GREEN_LINE = "#DCFCE7"
RED = "#DC2626"
ORANGE = "#B45309"
ORANGE_PALE = "#FFFBEB"
ORANGE_LINE = "#FDE68A"

_fonts = {}


def F(size, bold=False):
    key = (size, bold)
    if key not in _fonts:
        path = r"C:\Windows\Fonts\msyhbd.ttc" if bold else r"C:\Windows\Fonts\msyh.ttc"
        _fonts[key] = ImageFont.truetype(path, size)
    return _fonts[key]


def T(d, x, y, s, size=12, color=GRAY, bold=False, anchor="la"):
    d.text((x, y), s, font=F(size, bold), fill=color, anchor=anchor)


def tw(d, s, size=12, bold=False):
    return d.textlength(s, font=F(size, bold))


def rr(d, box, r=14, fill=None, outline=None, width=1):
    d.rounded_rectangle(box, radius=r, fill=fill, outline=outline, width=width)


def card(d, x, y, w, h, r=16, fill=PAPER, outline=LINE):
    rr(d, [x, y, x + w, y + h], r, fill, outline, 1)


def chip(d, x, y, text, fg=GRAY, bg=SOFT2, outline=None, size=9, bold=False, padx=9, pady=5):
    w = tw(d, text, size, bold) + padx * 2
    h = size + pady * 2
    rr(d, [x, y, x + w, y + h], h / 2, bg, outline, 1)
    T(d, x + w / 2, y + pady - 1, text, size, fg, bold, "ma")
    return w


def new_frame():
    img = Image.new("RGB", (W, H), SOFT)
    d = ImageDraw.Draw(img)
    T(d, 20, 8, "22:23", 10, INK, True)
    T(d, W - 20, 8, "5G  ▮", 9, MUTED, False, "ra")
    return img, d


def header(d, kicker, title, right=None, back=False):
    y = 28
    if back:
        T(d, 20, y + 3, "‹ 返回", 10, GRAY)
        if kicker:
            T(d, W / 2, y + 2, kicker, 8, MUTED, False, "ma")
        T(d, W - 20, y + 3, right or "", 10, BLUE, True, "ra")
        y += 24
    else:
        T(d, 20, y, kicker, 9, GRAY, True)
        T(d, W - 20, y, right or "", 10, BLUE, False, "ra")
        y += 16
    T(d, 20, y, title, 26, INK, True)
    return y + 38


def nav(d, active):
    yb = H - 58
    d.rectangle([0, yb, W, H], fill=PAPER)
    d.line([0, yb, W, yb], fill=LINE)
    labels = [("00", "训练"), ("01", "计划"), ("02", "数据"), ("03", "历史"), ("04", "设置")]
    segw = W / 5
    for i, (n, l) in enumerate(labels):
        cx = segw * i + segw / 2
        col = BLUE if i == active else MUTED
        if i == active:
            rr(d, [cx - 7, yb + 9, cx + 7, yb + 11], 1, BLUE)
        T(d, cx, yb + 17, n, 8, col, False, "ma")
        T(d, cx, yb + 29, l, 10, col, i == active, "ma")


def field(d, x, y, w, label, value, h=40, placeholder=False):
    rr(d, [x, y, x + w, y + h], 10, PAPER, "#CBD5E1", 1)
    T(d, x + 10, y + 5, label, 8, MUTED)
    T(d, x + 10, y + 19, value, 11, MUTED if placeholder else INK)


def dashed(d, p1, p2, color, width=1, dash=5, gap=4):
    import math
    x1, y1 = p1
    x2, y2 = p2
    length = math.hypot(x2 - x1, y2 - y1)
    if length <= 0:
        return
    ux, uy = (x2 - x1) / length, (y2 - y1) / length
    pos = 0.0
    while pos < length:
        end = min(pos + dash, length)
        d.line([x1 + ux * pos, y1 + uy * pos, x1 + ux * end, y1 + uy * end], fill=color, width=width)
        pos = end + gap


# ----------------------------------------------------------------- frame 1
def f_history_overview():
    img, d = new_frame()
    y = header(d, "03 / HISTORY · 历史", "训练记录", right="导出")
    x, cw = 20, W - 40
    cy, ch = y + 6, 300
    card(d, x, cy, cw, ch)
    T(d, x + 16, cy + 14, "THIS WEEK · 本周", 9, GRAY, True)
    T(d, x + cw - 16, cy + 14, "第 49 周", 9, MUTED, False, "ra")
    T(d, x + 16, cy + 32, "3", 50, INK, True)
    T(d, x + 16 + tw(d, "3", 50, True) + 5, cy + 58, "次", 11, MUTED)
    c1, c2 = "+1 vs 上周", "连续 3 周"
    w1, w2 = tw(d, c1, 9) + 18, tw(d, c2, 9) + 18
    rx = x + cw - 16
    chip(d, rx - w1, cy + 38, c1, GREEN, GREEN_PALE, GREEN_LINE, 9)
    chip(d, rx - w1 - w2 - 6, cy + 38, c2, BLUE, BLUE_PALE, BLUE_LINE, 9)

    stats = [("总时长", "2h36m"), ("总容量", "4,820kg"), ("平均心率", "128")]
    for i, (k, v) in enumerate(stats):
        sx = x + 16 + i * (cw - 32) / 3
        T(d, sx, cy + 96, k, 9, MUTED)
        T(d, sx, cy + 110, v, 15, INK, True)

    bx, bw = x + 16, cw - 32
    base, top = cy + 212, cy + 146
    vals = [34, 0, 52, 0, 60, 0, 0]
    step = bw / 7
    for i, v in enumerate(vals):
        bwid = 18
        cxb = bx + step * i + (step - bwid) / 2
        if v > 0:
            hh = (v / 60.0) * (base - top)
            rr(d, [cxb, base - hh, cxb + bwid, base], 6, BLUE if i == 4 else BLUE_SOFT)
        else:
            rr(d, [cxb, base - 4, cxb + bwid, base], 2, "#EAECEF")
        T(d, bx + step * i + step / 2, base + 6, "一二三四五六日"[i], 9,
          BLUE if i == 4 else MUTED, i == 4, "ma")

    T(d, x + 16, cy + 244, "本周目标", 9, MUTED)
    T(d, x + cw - 16, cy + 244, "3 / 4 次", 9, INK, True, "ra")
    rr(d, [x + 16, cy + 262, x + cw - 16, cy + 268], 3, "#EDEFF2")
    rr(d, [x + 16, cy + 262, x + 16 + (cw - 32) * 0.75, cy + 268], 3, BLUE)

    y2 = cy + ch + 12
    card(d, x, y2, cw, 52)
    T(d, x + 16, y2 + 11, "本月", 9, MUTED)
    T(d, x + 16, y2 + 25, "11 次 · 9.4 小时 · 24,180kg", 12, INK, True)
    chip(d, x + cw - 16 - (tw(d, "+2 vs 上月", 9) + 18), y2 + 16, "+2 vs 上月", GREEN, GREEN_PALE, GREEN_LINE, 9)

    y3 = y2 + 64
    T(d, x, y3, "2026 年 12 月 · 5 次 · 4.2 小时", 10, MUTED, True)
    y3 += 18
    rows = [
        ("05", "周五", "增肌 · 上下一分化", "48:20", "14 组 · 4,820kg · 均 128", "PR"),
        ("03", "周三", "增肌 · 上下一分化", "46:05", "13 组 · 4,310kg · 均 125", ""),
    ]
    for day, wd, name, dur, sub, badge in rows:
        card(d, x, y3, cw, 62, r=14)
        rr(d, [x + 12, y3 + 11, x + 50, y3 + 51], 10, SOFT2)
        T(d, x + 31, y3 + 17, day, 14, INK, True, "ma")
        T(d, x + 31, y3 + 35, wd, 8, MUTED, False, "ma")
        T(d, x + 60, y3 + 13, name, 11, INK, True)
        T(d, x + 60, y3 + 31, sub, 9, MUTED)
        T(d, x + cw - 14, y3 + 14, dur, 15, INK, True, "ra")
        if badge:
            chip(d, x + cw - 14 - 32, y3 + 34, badge, ORANGE, ORANGE_PALE, ORANGE_LINE, 8)
        else:
            T(d, x + cw - 14, y3 + 37, "查看 ›", 8, MUTED, False, "ra")
        y3 += 70
    nav(d, 3)
    return img


# ----------------------------------------------------------------- frame 2
def f_heatmap():
    img, d = new_frame()
    y = header(d, "03 / HISTORY · 历史", "近 12 周", right="导出")
    x, cw = 20, W - 40
    card(d, x, y + 6, cw, 250)
    T(d, x + 16, y + 20, "训练热力图", 10, INK, True)
    T(d, x + cw - 16, y + 20, "每格一天", 8, MUTED, False, "ra")
    cell, gp = 19, 3
    gx, gy = x + 40, y + 42
    random.seed(11)
    days = ["一", "二", "三", "四", "五", "六", "日"]
    for r in range(7):
        T(d, x + 16, gy + r * (cell + gp) + 5, days[r], 7, MUTED)
    levels = ["#EFF1F4", "#DBEAFE", "#93C5FD", "#3B82F6", "#1D4ED8"]
    for c in range(12):
        for r in range(7):
            v = random.choice([0, 0, 1, 1, 2, 3, 4, 0, 2])
            rr(d, [gx + c * (cell + gp), gy + r * (cell + gp),
                   gx + c * (cell + gp) + cell, gy + r * (cell + gp) + cell], 3, levels[v])
    ly = gy + 7 * (cell + gp) + 10
    for i, lab in enumerate(["10月", "11月", "12月"]):
        T(d, gx + i * 4 * (cell + gp), ly, lab, 7, MUTED)
    leg_x = x + cw - 16 - (4 * 16)
    T(d, leg_x - 12, ly, "少", 7, MUTED, False, "ra")
    for i in range(4):
        rr(d, [leg_x + i * 16, ly, leg_x + i * 16 + 12, ly + 12], 2, levels[i + 1])
    T(d, leg_x + 4 * 16 + 3, ly, "多", 7, MUTED)

    fy = y + 268
    for i, (lab, sel) in enumerate([("全部", True), ("本月", False), ("计划训练", False)]):
        wch = tw(d, lab, 9) + 20
        if sel:
            chip(d, x + i * 74, fy, lab, BLUE, BLUE_PALE, BLUE_LINE, 9)
        else:
            chip(d, x + i * 74, fy, lab, GRAY, PAPER, LINE, 9)

    y3 = fy + 40
    T(d, x, y3, "2026 年 12 月 · 5 次 · 4.2 小时", 10, MUTED, True)
    y3 += 18
    rows = [
        ("05", "周五", "增肌 · 上下一分化", "48:20", "14 组 · 4,820kg · PR", True),
        ("03", "周三", "增肌 · 上下一分化", "46:05", "13 组 · 4,310kg", False),
        ("01", "周一", "自由训练", "32:40", "9 组 · 均 121", False),
    ]
    for day, wd, name, dur, sub, pr in rows:
        card(d, x, y3, cw, 58, r=14)
        rr(d, [x + 12, y3 + 9, x + 48, y3 + 49], 10, SOFT2)
        T(d, x + 30, y3 + 15, day, 13, INK, True, "ma")
        T(d, x + 30, y3 + 33, wd, 8, MUTED, False, "ma")
        T(d, x + 58, y3 + 12, name, 11, INK, True)
        T(d, x + 58, y3 + 30, sub, 9, MUTED)
        T(d, x + cw - 14, y3 + 13, dur, 14, INK, True, "ra")
        if pr:
            chip(d, x + cw - 14 - 32, y3 + 32, "PR", ORANGE, ORANGE_PALE, ORANGE_LINE, 8)
        y3 += 66
    nav(d, 3)
    return img


# ----------------------------------------------------------------- frame 3
def segmented(d, x, y, w, items, sel, h=32):
    rr(d, [x, y, x + w, y + h], h / 2, "#EAECEF")
    segw = (w - 4) / len(items)
    for i, it in enumerate(items):
        sx = x + 2 + i * segw
        if i == sel:
            rr(d, [sx, y + 2, sx + segw, y + h - 2], (h - 4) / 2, PAPER, "#DFE4EA", 1)
        T(d, sx + segw / 2, y + h / 2, it, 10, INK if i == sel else GRAY, i == sel, "mm")


def weight_chart(d, x, y, w, h, goal=70.0):
    vals = [78.4, 78.1, 78.3, 77.9, 77.6, 77.8, 77.4, 77.2, 77.5, 77.1,
            76.9, 77.0, 76.8, 76.6, 76.9, 76.5, 76.4]
    lo, hi = goal - 1.0, max(vals) + 0.8
    n = len(vals)

    def yof(v):
        return y + h - (v - lo) / (hi - lo) * h

    def xof(i):
        return x + i / (n - 1) * w

    for frac in (0.33, 0.66):
        d.line([x, y + h * frac, x + w, y + h * frac], fill="#F1F2F4")
    dashed(d, (x, yof(goal)), (x + w, yof(goal)), ORANGE, 1, 5, 4)
    T(d, x + w, yof(goal) - 12, f"目标 {goal:.1f}", 8, ORANGE, False, "ra")

    avg = []
    for i in range(n):
        win = vals[max(0, i - 2):i + 3]
        avg.append(sum(win) / len(win))
    pts = [(xof(i), yof(v)) for i, v in enumerate(vals)]
    apts = [(xof(i), yof(v)) for i, v in enumerate(avg)]
    d.line(pts, fill=BLUE_SOFT, width=2)
    d.line(apts, fill=BLUE, width=3)
    d.ellipse([pts[-1][0] - 3.5, pts[-1][1] - 3.5, pts[-1][0] + 3.5, pts[-1][1] + 3.5], fill=BLUE)


def f_body():
    img, d = new_frame()
    y = header(d, "02 / DATA · 数据", "身体与训练", right="AI 建议")
    x, cw = 20, W - 40
    segmented(d, x, y + 4, cw, ["身体", "训练"], 0)
    y0 = y + 48

    card(d, x, y0, cw, 74)
    T(d, x + 16, y0 + 12, "身体档案", 9, MUTED, True)
    T(d, x + cw - 16, y0 + 12, "编辑", 9, BLUE, False, "ra")
    T(d, x + 16, y0 + 28, "178cm · 28 岁 · 男", 12, INK, True)
    T(d, x + 16, y0 + 48, "目标体重 70kg · 每周 4 次 · 活动 1.375", 9, MUTED)

    y1 = y0 + 86
    card(d, x, y1, cw, 96)
    T(d, x + 16, y1 + 12, "最新体重", 9, MUTED, True)
    T(d, x + 16, y1 + 26, "76.4", 30, INK, True)
    T(d, x + 16 + tw(d, "76.4", 30, True) + 4, y1 + 44, "kg", 10, MUTED)
    chip(d, x + 16 + tw(d, "76.4", 30, True) + 26, y1 + 30, "-0.6kg 较上次", GREEN, GREEN_PALE, GREEN_LINE, 8)
    T(d, x + 16, y1 + 68, "体脂 18.2%   BMI 24.1   基础代谢 1,708 kcal", 9, GRAY)

    y2 = y1 + 108
    card(d, x, y2, cw, 200)
    T(d, x + 16, y2 + 12, "体重趋势", 10, INK, True)
    chip(d, x + cw - 16 - 96, y2 + 8, "30 天", BLUE, BLUE_PALE, BLUE_LINE, 8)
    chip(d, x + cw - 16 - 44, y2 + 8, "90 天", GRAY, PAPER, LINE, 8)
    weight_chart(d, x + 30, y2 + 44, cw - 50, 118)
    T(d, x + 16, y2 + 172, "7 日均线", 8, BLUE)
    T(d, x + 60, y2 + 172, "较 30 天前 -2.0kg", 8, GRAY)

    y3 = y2 + 212
    card(d, x, y3, cw, 82)
    T(d, x + 16, y3 + 12, "围度（最近一次）", 9, MUTED, True)
    T(d, x + cw - 16, y3 + 12, "记录", 9, BLUE, False, "ra")
    items = [("腰", "82"), ("胸", "98"), ("臂", "34"), ("腿", "56"), ("臀", "94")]
    for i, (k, v) in enumerate(items):
        sx = x + 16 + i * (cw - 32) / 5
        T(d, sx, y3 + 34, k, 8, MUTED)
        T(d, sx, y3 + 48, v, 15, INK, True)
    nav(d, 2)
    return img


# ----------------------------------------------------------------- frame 4
def f_body_training():
    img, d = new_frame()
    y = header(d, "02 / DATA · 数据", "身体与训练", right="AI 建议")
    x, cw = 20, W - 40
    segmented(d, x, y + 4, cw, ["身体", "训练"], 1)
    y0 = y + 48

    card(d, x, y0, cw, 96)
    T(d, x + 16, y0 + 12, "本周", 9, MUTED, True)
    T(d, x + cw - 16, y0 + 12, "连续 3 周", 9, BLUE, True, "ra")
    cells = [("次数", "3"), ("时长", "2h36"), ("容量", "4,820"), ("均心率", "128")]
    for i, (k, v) in enumerate(cells):
        sx = x + 16 + i * (cw - 32) / 4
        T(d, sx, y0 + 32, v, 20, INK, True)
        T(d, sx, y0 + 58, k, 8, MUTED)
    T(d, x + 16, y0 + 74, "目标 4 次 · 完成 75%", 8, MUTED)
    rr(d, [x + 16, y0 + 86, x + cw - 16, y0 + 90], 2, "#EDEFF2")
    rr(d, [x + 16, y0 + 86, x + 16 + (cw - 32) * 0.75, y0 + 90], 2, BLUE)

    y1 = y0 + 108
    card(d, x, y1, cw, 168)
    T(d, x + 16, y1 + 12, "近 8 周训练容量", 10, INK, True)
    T(d, x + cw - 16, y1 + 12, "kg", 8, MUTED, False, "ra")
    bx, bw = x + 16, cw - 32
    base, top = y1 + 138, y1 + 44
    vols = [3200, 4100, 3800, 4600, 4400, 5000, 4700, 4820]
    step = bw / 8
    for i, v in enumerate(vols):
        bwid = 20
        cxb = bx + step * i + (step - bwid) / 2
        hh = (v / 5200.0) * (base - top)
        rr(d, [cxb, base - hh, cxb + bwid, base], 5, BLUE if i == 7 else BLUE_SOFT)
        T(d, bx + step * i + step / 2, base + 6, f"W{i + 1}", 7, MUTED, False, "ma")

    y2 = y1 + 180
    card(d, x, y2, cw, 176)
    T(d, x + 16, y2 + 12, "PR 榜 · 估算 1RM", 10, INK, True)
    T(d, x + cw - 16, y2 + 12, "Top 5", 8, MUTED, False, "ra")
    rows = [
        ("卧推", "70kg × 8", "1RM 88.7", "12-05"),
        ("深蹲", "90kg × 6", "1RM 108.0", "12-05"),
        ("硬拉", "110kg × 5", "1RM 128.3", "11-28"),
        ("划船", "45kg × 10", "1RM 60.0", "12-03"),
    ]
    yy = y2 + 34
    for name, best, rm, date in rows:
        T(d, x + 16, yy, name, 10, INK, True)
        T(d, x + 90, yy, best, 9, GRAY)
        T(d, x + 190, yy, rm, 9, BLUE, True)
        T(d, x + cw - 16, yy, date, 8, MUTED, False, "ra")
        d.line([x + 16, yy + 18, x + cw - 16, yy + 18], fill="#F1F2F4")
        yy += 30
    T(d, x + 16, y2 + 156, "旧记录无实际重量时按计划目标估算", 7, MUTED)
    nav(d, 2)
    return img


# ----------------------------------------------------------------- frame 5
def f_ai_form():
    img, d = new_frame()
    y = header(d, "AI 教练 · 实验性", "制定训练计划", right="设置", back=True)
    x, cw = 20, W - 40

    T(d, x, y, "目标", 9, MUTED, True)
    for i, (lab, sel) in enumerate([("增肌", True), ("减脂", False), ("力量", False), ("耐力", False), ("保持", False)]):
        wch = tw(d, lab, 9) + 22
        chip(d, x + i * (wch + 6), y + 14, lab, BLUE if sel else GRAY,
             BLUE_PALE if sel else PAPER, BLUE_LINE if sel else LINE, 9, sel)

    y1 = y + 50
    T(d, x, y1, "每周训练日", 9, MUTED, True)
    for i, day in enumerate(["一", "二", "三", "四", "五", "六", "日"]):
        sel = i in (0, 2, 4)
        cx = x + i * 44
        rr(d, [cx, y1 + 14, cx + 38, y1 + 46], 10, BLUE_PALE if sel else PAPER, BLUE_LINE if sel else LINE, 1)
        T(d, cx + 19, y1 + 22, day, 11, BLUE if sel else GRAY, sel)

    y2 = y1 + 58
    field(d, x, y2, (cw - 10) / 2, "开始时间", "19:00")
    field(d, x + (cw - 10) / 2 + 10, y2, (cw - 10) / 2, "单次时长", "60 分钟")

    y3 = y2 + 50
    T(d, x, y3, "器械", 9, MUTED, True)
    for i, (lab, sel) in enumerate([("健身房", True), ("哑铃", False), ("自重", False), ("其他", False)]):
        wch = tw(d, lab, 9) + 22
        chip(d, x + i * (wch + 6), y3 + 14, lab, BLUE if sel else GRAY,
             BLUE_PALE if sel else PAPER, BLUE_LINE if sel else LINE, 9, sel)

    y4 = y3 + 50
    T(d, x, y4, "经验", 9, MUTED, True)
    for i, (lab, sel) in enumerate([("新手", False), ("中级", True), ("进阶", False)]):
        wch = tw(d, lab, 9) + 22
        chip(d, x + i * (wch + 6), y4 + 14, lab, BLUE if sel else GRAY,
             BLUE_PALE if sel else PAPER, BLUE_LINE if sel else LINE, 9, sel)

    y5 = y4 + 50
    T(d, x, y5, "具体需求", 9, MUTED, True)
    rr(d, [x, y5 + 12, x + cw, y5 + 92], 12, PAPER, "#CBD5E1", 1)
    T(d, x + 12, y5 + 22, "每周一三五晚上 7 点，每次 1 小时，帮我增肌。", 10, INK)
    T(d, x + 12, y5 + 40, "膝盖轻微不适，深蹲换成箱式深蹲，不要跳跃。", 10, INK)

    y6 = y5 + 102
    T(d, x, y6, "同时加入周计划", 10, INK)
    T(d, x, y6 + 14, "AI 会给出一周安排，保存时一起写进周计划", 8, MUTED)
    rr(d, [x + cw - 44, y6 - 2, x + cw, y6 + 20], 11, BLUE)
    d.ellipse([x + cw - 22, y6, x + cw - 2, y6 + 18], fill=PAPER)

    rr(d, [x, y6 + 44, x + cw, y6 + 92], 23, INK)
    T(d, x + cw / 2, y6 + 58, "生成计划 →", 15, PAPER, True, "ma")
    T(d, x, y6 + 100, "实验性功能 · 结果需你确认后才会保存", 8, MUTED)
    return img


# ----------------------------------------------------------------- frame 6
def f_ai_preview():
    img, d = new_frame()
    y = header(d, "AI 预览", "生成结果", right="重新生成", back=True)
    x, cw = 20, W - 40

    card(d, x, y, cw, 62)
    T(d, x + 16, y + 12, "增肌 · 上下一分化", 14, INK, True)
    T(d, x + 16, y + 34, "4 个动作 · 14 组 · 默认休息 90s", 9, MUTED)
    chip(d, x + cw - 16 - 44, y + 12, "可编辑", BLUE, BLUE_PALE, BLUE_LINE, 8)

    y1 = y + 74
    card(d, x, y1, cw, 152)
    T(d, x + 16, y1 + 12, "动作", 9, MUTED, True)
    rows = [("深蹲（箱式）", "4 组 · 8 次 × 60kg"), ("卧推", "4 组 · 8 次 × 50kg"),
            ("划船", "3 组 · 10 次 × 40kg"), ("肩推", "3 组 · 10 次 × 25kg")]
    yy = y1 + 30
    for name, target in rows:
        T(d, x + 16, yy, name, 10, INK, True)
        T(d, x + cw - 16, yy, target, 9, GRAY, False, "ra")
        d.line([x + 16, yy + 18, x + cw - 16, yy + 18], fill="#F1F2F4")
        yy += 30

    y2 = y1 + 164
    card(d, x, y2, cw, 186)
    T(d, x + 16, y2 + 12, "安排到周计划", 10, INK, True)
    T(d, x + cw - 16, y2 + 12, "每周重复", 8, MUTED, False, "ra")
    slots = [("周一", "19:00–20:00", True), ("周三", "19:00–20:00", True), ("周五", "19:00–20:00", True)]
    yy = y2 + 34
    for day, time_text, checked in slots:
        rr(d, [x + 16, yy, x + 33, yy + 17], 5, BLUE if checked else PAPER, BLUE if checked else "#CBD5E1", 1)
        if checked:
            T(d, x + 24.5, yy + 2, "✓", 11, PAPER, True, "ma")
        T(d, x + 42, yy + 1, f"{day}  {time_text}", 10, INK)
        yy += 30
    rr(d, [x + 16, y2 + 130, x + cw - 16, y2 + 158], 8, ORANGE_PALE, ORANGE_LINE, 1)
    T(d, x + 24, y2 + 138, "周三与现有 18:30–19:30 时段重叠，仍要添加吗？", 8, ORANGE)
    T(d, x + 16, y2 + 168, "取消勾选可只保存计划", 8, MUTED)

    yb = y2 + 198
    rr(d, [x, yb, x + cw, yb + 46], 23, INK)
    T(d, x + cw / 2, yb + 14, "保存计划并安排", 14, PAPER, True, "ma")
    rr(d, [x, yb + 54, x + cw, yb + 94], 20, PAPER, LINE, 1)
    T(d, x + cw / 2, yb + 66, "仅保存计划", 12, INK, False, "ma")
    return img


# ----------------------------------------------------------------- frame 7
def f_schedule():
    img, d = new_frame()
    y = header(d, "WEEK · 周计划", "周计划", right="", back=True)
    T(d, 20, y, "每周重复 · 同一天可安排多个时段 · 时间可留空", 8, MUTED)
    x, cw = 20, W - 40
    y0 = y + 26

    blocks = [
        ("周一", "1 个时段", [("不限时间", "增肌 · 上下一分化")]),
        ("周二", "休息", []),
        ("周三", "1 个时段", [("19:00 起", "增肌 · 上下一分化")]),
        ("周五", "1 个时段", [("19:00–20:00", "增肌 · 上下一分化")]),
    ]
    for day, meta, items in blocks:
        card(d, x, y0, cw, 34 + (34 if items else 22))
        T(d, x + 14, y0 + 9, day, 11, INK, True)
        T(d, x + 14 + tw(d, day, 11, True) + 8, y0 + 11, meta, 8, MUTED)
        T(d, x + cw - 14, y0 + 9, "＋ 添加", 9, BLUE, False, "ra")
        yy = y0 + 28
        for time_text, plan in items:
            rr(d, [x + 12, yy, x + cw - 12, yy + 30], 9, SOFT2)
            T(d, x + 20, yy + 9, time_text, 8, BLUE, True)
            T(d, x + 118, yy + 8, plan, 9, INK, True)
            T(d, x + cw - 62, yy + 9, "编辑", 8, GRAY)
            T(d, x + cw - 32, yy + 9, "删除", 8, RED)
            yy += 34
        y0 += 34 + (34 if items else 22) + 8

    rr(d, [x, y0, x + cw, y0 + 42], 14, SOFT2, BLUE_LINE, 1)
    T(d, x + cw / 2, y0 + 13, "＋ 添加时段", 11, BLUE, True, "ma")
    nav(d, 1)
    return img


# ----------------------------------------------------------------- frame 8
def f_schedule_dialog():
    base = f_schedule()
    img = base.convert("RGB")
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, W, H], fill="#0A0A0A")
    overlay = Image.new("RGB", (W, H), "#0A0A0A")
    img = Image.blend(base.convert("RGB"), overlay, 0.55)
    d = ImageDraw.Draw(img)

    dx, dy, dw, dh = 22, 168, W - 44, 470
    rr(d, [dx, dy, dx + dw, dy + dh], 20, PAPER, "#DDE1E7", 1)
    T(d, dx + 18, dy + 16, "添加训练时段", 14, INK, True)

    T(d, dx + 18, dy + 46, "星期", 8, MUTED, True)
    for i, day in enumerate(["一", "二", "三", "四", "五", "六", "日"]):
        sel = i == 0
        cx = dx + 18 + i * 46
        rr(d, [cx, dy + 58, cx + 40, dy + 88], 9, BLUE_PALE if sel else SOFT2, BLUE_LINE if sel else LINE, 1)
        T(d, cx + 20, dy + 66, day, 10, BLUE if sel else GRAY, sel)

    T(d, dx + 18, dy + 102, "开始（可选）", 8, MUTED, True)
    T(d, dx + 138, dy + 102, "结束（可选）", 8, MUTED, True)
    for i, lab in enumerate(["留空 = 不限", "留空 = 不限"]):
        fx = dx + 18 + i * 120
        rr(d, [fx, dy + 114, fx + 110, dy + 150], 9, PAPER, "#CBD5E1", 1)
        T(d, fx + 10, dy + 122, "--:--", 11, MUTED)
        T(d, fx + 96, dy + 122, "清空", 8, BLUE, False, "ra")

    T(d, dx + 18, dy + 160, "常用时间", 8, MUTED, True)
    for i, t in enumerate(["07:00", "08:30", "12:00", "19:00"]):
        chip(d, dx + 18 + i * 56, dy + 172, t, GRAY, SOFT2, LINE, 8)

    T(d, dx + 18, dy + 206, "训练计划", 8, MUTED, True)
    rr(d, [dx + 18, dy + 218, dx + dw - 18, dy + 252], 9, BLUE_PALE, BLUE_LINE, 1)
    T(d, dx + 28, dy + 228, "增肌 · 上下一分化", 10, INK, True)
    T(d, dx + dw - 28, dy + 228, "✓", 10, BLUE, True, "ra")

    rr(d, [dx + 18, dy + 266, dx + dw - 18, dy + 326], 10, SOFT2)
    T(d, dx + 28, dy + 276, "时间可以留空：", 9, INK, True)
    T(d, dx + 28, dy + 292, "只填开始 = 从该时间起；只填结束 = 到该时间止；", 8, GRAY)
    T(d, dx + 28, dy + 306, "都不填 = 当天不限时间。", 8, GRAY)

    T(d, dx + dw - 18, dy + 400, "保存", 11, BLUE, True, "ra")
    T(d, dx + dw - 66, dy + 400, "取消", 11, GRAY, False, "ra")

    T(d, W / 2, H - 60, "v1.9 · 开始 / 结束改为非必填", 10, "#94A3B8", False, "ma")
    return img


# ----------------------------------------------------------------- frame 9
def f_plan_editor():
    img, d = new_frame()
    y = header(d, "02 / EDIT · 编辑计划", "编辑计划", right="保存", back=True)
    x, cw = 20, W - 40

    T(d, x, y, "计划名称", 8, MUTED, True)
    field(d, x, y + 10, cw, "", "增肌 · 上下一分化", h=42)

    y1 = y + 64
    T(d, x, y1, "默认组间休息", 8, MUTED, True)
    T(d, x + cw - 2, y1 + 2, "10–600 秒", 8, MUTED, False, "ra")
    for i, (lab, sel) in enumerate([("60", False), ("90", False), ("75", True), ("120", False), ("自定义…", False)]):
        wch = tw(d, lab, 9) + 22
        chip(d, x + i * (wch + 6), y1 + 14, lab, BLUE if sel else GRAY,
             BLUE_PALE if sel else PAPER, BLUE_LINE if sel else LINE, 9, sel)

    y2 = y1 + 62
    card(d, x, y2, cw, 196)
    T(d, x + 14, y2 + 12, "深蹲", 13, INK, True)
    T(d, x + cw - 14, y2 + 13, "删除", 8, MUTED, False, "ra")
    for i in range(2):
        yy = y2 + 40 + i * 44
        T(d, x + 14, yy + 12, f"第 {i + 1} 组", 8, MUTED)
        rr(d, [x + 66, yy, x + 146, yy + 34], 8, PAPER, "#CBD5E1", 1)
        T(d, x + 106, yy + 10, "8", 10, INK, False, "ma")
        T(d, x + 152, yy + 11, "次", 8, MUTED)
        rr(d, [x + 172, yy, x + 258, yy + 34], 8, PAPER, "#CBD5E1", 1)
        T(d, x + 215, yy + 10, "60.0", 10, INK, False, "ma")
        T(d, x + 264, yy + 11, "kg", 8, MUTED)
    T(d, x + 14, y2 + 132, "＋ 添加一组", 9, BLUE, True)

    T(d, x + 14, y2 + 156, "动作休息", 8, MUTED, True)
    for i, (lab, sel) in enumerate([("继承默认", False), ("30", False), ("45", True), ("60", False), ("自定义…", False)]):
        wch = tw(d, lab, 8) + 18
        chip(d, x + 14 + i * (wch + 5), y2 + 168, lab, BLUE if sel else GRAY,
             BLUE_PALE if sel else PAPER, BLUE_LINE if sel else LINE, 8, sel)

    y3 = y2 + 208
    card(d, x, y3, cw, 120)
    T(d, x + 14, y3 + 12, "卧推", 13, INK, True)
    T(d, x + cw - 14, y3 + 13, "删除", 8, MUTED, False, "ra")
    for i in range(1):
        yy = y3 + 40
        T(d, x + 14, yy + 12, "第 1 组", 8, MUTED)
        rr(d, [x + 66, yy, x + 146, yy + 34], 8, PAPER, "#CBD5E1", 1)
        T(d, x + 106, yy + 10, "8", 10, INK, False, "ma")
        T(d, x + 152, yy + 11, "次", 8, MUTED)
        rr(d, [x + 172, yy, x + 258, yy + 34], 8, PAPER, "#CBD5E1", 1)
        T(d, x + 215, yy + 10, "50.0", 10, INK, False, "ma")
        T(d, x + 264, yy + 11, "kg", 8, MUTED)
    T(d, x + 14, y3 + 80, "动作休息  继承默认  ▾", 8, BLUE)

    y4 = y3 + 132
    rr(d, [x, y4, x + cw, y4 + 42], 14, SOFT2, BLUE_LINE, 1)
    T(d, x + cw / 2, y4 + 13, "＋ 添加动作", 11, BLUE, True, "ma")
    return img


# ----------------------------------------------------------------- frame 10
def f_ai_settings():
    img, d = new_frame()
    y = header(d, "AI 教练 · 实验性", "AI 设置", right="", back=True)
    x, cw = 20, W - 40

    T(d, x, y, "服务商", 8, MUTED, True)
    labels = [("OpenAI", False), ("DeepSeek", True), ("Kimi", False), ("自定义", False)]
    for i, (lab, sel) in enumerate(labels):
        wch = tw(d, lab, 9) + 20
        chip(d, x + i * (wch + 6), y + 14, lab, BLUE if sel else GRAY,
             BLUE_PALE if sel else PAPER, BLUE_LINE if sel else LINE, 9, sel)

    y1 = y + 54
    T(d, x, y1, "Base URL", 8, MUTED, True)
    field(d, x, y1 + 10, cw, "", "https://api.deepseek.com/v1", h=42)
    y2 = y1 + 62
    T(d, x, y2, "模型", 8, MUTED, True)
    field(d, x, y2 + 10, cw, "", "deepseek-chat", h=42)
    y3 = y2 + 62
    T(d, x, y3, "API Key", 8, MUTED, True)
    T(d, x + cw, y3, "已保存 · 重新输入可更换", 8, MUTED, False, "ra")
    rr(d, [x, y3 + 10, x + cw, y3 + 52], 10, PAPER, "#CBD5E1", 1)
    T(d, x + 10, y3 + 25, "••••••••••••••••••••", 11, INK)
    T(d, x + cw - 10, y3 + 25, "显示", 9, BLUE, False, "ra")

    y4 = y3 + 68
    rr(d, [x, y4, x + cw, y4 + 40], 20, PAPER, LINE, 1)
    T(d, x + cw / 2, y4 + 12, "测试连接", 11, INK, True, "ma")
    chip(d, x + 16, y4 + 50, "连接成功 · deepseek-chat 可用", GREEN, GREEN_PALE, GREEN_LINE, 8)

    y5 = y4 + 92
    card(d, x, y5, cw, 84)
    T(d, x + 14, y5 + 12, "隐私说明", 9, INK, True)
    T(d, x + 14, y5 + 30, "Key 仅存本机并用系统 Keystore 加密；", 8, GRAY)
    T(d, x + 14, y5 + 46, "训练与身体数据只发送到你填写的地址。", 8, GRAY)
    T(d, x + 14, y5 + 62, "请勿使用公共或不可信的 Key。", 8, ORANGE)

    y6 = y5 + 96
    T(d, x, y6, "允许 AI 读取我的训练与身体数据", 9, INK)
    rr(d, [x + cw - 44, y6 - 4, x + cw, y6 + 18], 11, BLUE)
    d.ellipse([x + cw - 22, y6 - 2, x + cw - 2, y6 + 16], fill=PAPER)

    y7 = y6 + 40
    rr(d, [x, y7, x + cw, y7 + 46], 23, INK)
    T(d, x + cw / 2, y7 + 14, "保存配置", 14, PAPER, True, "ma")
    T(d, x + cw / 2, y7 + 60, "清除密钥", 10, RED, False, "ma")
    return img


def main():
    frames = [
        (f_history_overview(), "01 历史 · 周总览"),
        (f_heatmap(), "02 历史 · 热力图与分组"),
        (f_body(), "03 数据 · 身体"),
        (f_body_training(), "04 数据 · 训练与 PR"),
        (f_ai_form(), "05 AI · 提需求建计划"),
        (f_ai_preview(), "06 AI · 预览并自动排期"),
        (f_schedule(), "07 周计划 · 时间可留空"),
        (f_schedule_dialog(), "08 时段编辑 · 开始/结束可选"),
        (f_plan_editor(), "09 计划编辑 · 休息自定义"),
        (f_ai_settings(), "10 AI 设置 · 密钥与授权"),
    ]

    board_w = GAP + COLS * (W + GAP)
    board_h = TITLE_H + ROWS * (H + LABEL_H + GAP) + GAP
    board = Image.new("RGB", (board_w, board_h), "#0B0F14")
    d = ImageDraw.Draw(board)
    T(d, GAP + 2, 26, "律动 v1.9 · 手机界面设计稿", 30, "#F8FAFC", True)
    T(d, GAP + 2, 72, "周计划时段可留空  ·  历史页总览  ·  数据页（身体 / PR）  ·  AI 建计划并自动排期  ·  组间休息自定义",
      13, "#64748B")

    for i, (img, label) in enumerate(frames):
        col, row = i % COLS, i // COLS
        x = GAP + col * (W + GAP)
        ypos = TITLE_H + row * (H + LABEL_H + GAP)
        mask = Image.new("L", (W, H), 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, W - 1, H - 1], radius=22, fill=255)
        board.paste(img, (x, ypos), mask)
        d.rounded_rectangle([x - 1, ypos - 1, x + W, ypos + H], radius=23, outline="#1E293B", width=1)
        T(d, x + W / 2, ypos + H + 12, label, 13, "#94A3B8", False, "ma")

    sep = os.path.join(BASE, "v19")
    os.makedirs(sep, exist_ok=True)
    for i, (img, _) in enumerate(frames):
        img.save(os.path.join(sep, f"frame-{i + 1:02d}.png"), "PNG")

    board.save(OUT, "PNG")
    print(OUT, board.size)


if __name__ == "__main__":
    main()
