
W, H = 2000, 1180
parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}" font-family="Noto Sans CJK SC, sans-serif">',
         '<rect width="100%" height="100%" fill="white"/>']
boxes = {}

def box(name, x, y, w=300, h=86):
    boxes[name] = dict(l=x, r=x+w, t=y, b=y+h, cx=x+w/2, cy=y+h/2)
    parts.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="6" fill="#f7f9fc" stroke="#2f528f" stroke-width="3"/>')
    parts.append(f'<text x="{x+w/2}" y="{y+h/2+12}" text-anchor="middle" font-size="34" fill="#111">{name}</text>')

box("consumable_category", 60, 40, 360, 86)
box("sys_user", 760, 40, 280, 86)
box("equipment", 1560, 40, 300, 86)
box("consumable", 60, 360, 300, 86)
box("reservation", 820, 400, 300, 90)
box("stock_alert", 60, 760, 280, 86)
box("stock_transaction", 520, 900, 360, 90)
box("reservation_status_log", 1040, 900, 430, 86)
box("usage_record", 1580, 760, 320, 86)

def poly(points):
    pts = " ".join(f"{x:.1f},{y:.1f}" for x, y in points)
    parts.append(f'<polyline points="{pts}" fill="none" stroke="#222" stroke-width="2.6" stroke-linejoin="round" stroke-linecap="round"/>')

def marker(kind, x, y, dx, dy):
    px, py = -dy, dx
    sw = 2.8
    stroke = "#111"
    if kind == "one":
        for dist in (12, 24):
            cx, cy = x + dx*dist, y + dy*dist
            parts.append(f'<line x1="{cx+px*14}" y1="{cy+py*14}" x2="{cx-px*14}" y2="{cy-py*14}" stroke="{stroke}" stroke-width="{sw}"/>')
    elif kind == "zero_one":
        cx, cy = x + dx*14, y + dy*14
        parts.append(f'<circle cx="{cx}" cy="{cy}" r="8" fill="white" stroke="{stroke}" stroke-width="{sw}"/>')
        bx, by = x + dx*32, y + dy*32
        parts.append(f'<line x1="{bx+px*14}" y1="{by+py*14}" x2="{bx-px*14}" y2="{by-py*14}" stroke="{stroke}" stroke-width="{sw}"/>')
    elif kind == "many":
        cx, cy = x + dx*42, y + dy*42
        parts.append(f'<circle cx="{cx}" cy="{cy}" r="8" fill="white" stroke="{stroke}" stroke-width="{sw}"/>')
        bx, by = x + dx*26, y + dy*26
        parts.append(f'<line x1="{bx}" y1="{by}" x2="{x+px*15}" y2="{y+py*15}" stroke="{stroke}" stroke-width="{sw}"/>')
        parts.append(f'<line x1="{bx}" y1="{by}" x2="{x-px*15}" y2="{y-py*15}" stroke="{stroke}" stroke-width="{sw}"/>')
        parts.append(f'<line x1="{bx}" y1="{by}" x2="{x}" y2="{y}" stroke="{stroke}" stroke-width="{sw}"/>')

def label(text, x, y):
    w = sum(30 if ord(ch) > 127 else 18 for ch in text) + 14
    parts.append(f'<rect x="{x-w/2:.1f}" y="{y-24}" width="{w:.1f}" height="36" fill="white"/>')
    parts.append(f'<text x="{x}" y="{y+5}" text-anchor="middle" font-size="28" fill="#111">{text}</text>')

def unit(x1, y1, x2, y2):
    dx, dy = x2-x1, y2-y1
    n = (dx*dx + dy*dy) ** 0.5 or 1
    return dx/n, dy/n

def rel(points, sk, ek, text, lx, ly):
    poly(points)
    dx, dy = unit(*points[0], *points[1])
    marker(sk, *points[0], dx, dy)
    dx2, dy2 = unit(*points[-1], *points[-2])
    marker(ek, *points[-1], dx2, dy2)
    if text:
        label(text, lx, ly)

B = boxes
# category to consumable
rel([(B["consumable_category"]["cx"], B["consumable_category"]["b"]),
     (B["consumable"]["cx"], B["consumable"]["t"])],
    "zero_one", "many", "分类", 250, 250)

# consumable to alert
rel([(B["consumable"]["cx"]-40, B["consumable"]["b"]),
     (B["stock_alert"]["cx"]-20, B["stock_alert"]["t"])],
    "one", "many", "预警记录", 250, 640)

# consumable to stock_transaction
rel([(B["consumable"]["r"], B["consumable"]["cy"]+16),
     (430, B["consumable"]["cy"]+16),
     (430, B["stock_transaction"]["cy"]),
     (B["stock_transaction"]["l"], B["stock_transaction"]["cy"])],
    "one", "many", "发生变动", 430, 700)

# sys_user to reservation submit
rel([(B["sys_user"]["cx"]-40, B["sys_user"]["b"]),
     (B["reservation"]["cx"]-40, B["reservation"]["t"])],
    "one", "many", "提交(学生/教师)", 860, 280)

# sys_user audit reservation
rel([(B["sys_user"]["cx"]+50, B["sys_user"]["b"]),
     (B["sys_user"]["cx"]+50, 300),
     (B["reservation"]["cx"]+60, 300),
     (B["reservation"]["cx"]+60, B["reservation"]["t"])],
    "zero_one", "many", "审核/取消/登记爽约", 1120, 286)

# equipment reserved
rel([(B["equipment"]["cx"], B["equipment"]["b"]),
     (B["equipment"]["cx"], 330),
     (B["reservation"]["r"], 330),
     (B["reservation"]["r"], B["reservation"]["cy"]-10)],
    "one", "many", "被预约", 1710, 318)

# reservation status log
rel([(B["reservation"]["cx"]+20, B["reservation"]["b"]),
     (B["reservation"]["cx"]+20, 760),
     (B["reservation_status_log"]["cx"], 760),
     (B["reservation_status_log"]["cx"], B["reservation_status_log"]["t"])],
    "one", "many", "状态变化", 1260, 748)

# reservation produces usage
rel([(B["reservation"]["r"], B["reservation"]["b"]-8),
     (1480, B["reservation"]["b"]-8),
     (1480, B["usage_record"]["cy"]),
     (B["usage_record"]["l"], B["usage_record"]["cy"])],
    "one", "zero_one", "产生", 1480, 620)

# equipment used
rel([(B["equipment"]["r"], B["equipment"]["cy"]),
     (1960, B["equipment"]["cy"]),
     (1960, B["usage_record"]["cy"]),
     (B["usage_record"]["r"], B["usage_record"]["cy"])],
    "one", "many", "被使用", 1960, 430)

# sys_user actual use
rel([(B["sys_user"]["r"], B["sys_user"]["cy"]),
     (1400, B["sys_user"]["cy"]),
     (1400, 700),
     (B["usage_record"]["cx"], 700),
     (B["usage_record"]["cx"], B["usage_record"]["t"])],
    "one", "many", "实际使用", 1400, 520)

# sys_user operates stock
rel([(B["sys_user"]["l"], B["sys_user"]["cy"]+10),
     (560, B["sys_user"]["cy"]+10),
     (560, B["stock_transaction"]["t"])],
    "one", "many", "操作(管理员)", 620, 250)

# sys_user receives stock
rel([(B["sys_user"]["l"]+30, B["sys_user"]["b"]),
     (B["sys_user"]["l"]+30, 820),
     (700, 820),
     (700, B["stock_transaction"]["t"])],
    "zero_one", "many", "领用(出库)", 700, 800)

# reservation optional stock
rel([(B["reservation"]["l"], B["reservation"]["b"]-6),
     (760, B["reservation"]["b"]-6),
     (760, 860),
     (B["stock_transaction"]["cx"]+80, 860),
     (B["stock_transaction"]["cx"]+80, B["stock_transaction"]["t"])],
    "zero_one", "many", "可选关联", 760, 700)

# self
sx = B["stock_transaction"]["cx"]
sy = B["stock_transaction"]["b"]
poly([(sx-50, sy), (sx-50, sy+55), (sx+60, sy+55), (sx+60, sy)])
marker("zero_one", sx-50, sy, 0, 1)
marker("zero_one", sx+60, sy, 0, 1)
label("冲销原流水", sx+10, sy+100)

parts.append('<text x="1180" y="1145" font-size="26" fill="#222">记号：双竖线表示恰好一个；圆圈加竖线表示零或一个；圆圈加鸦爪表示零或多个</text>')
parts.append("</svg>")
open("/workspace/lab-booking/thesis/figures/fig5-1b.svg", "w", encoding="utf-8").write("\n".join(parts))
print("ok")
