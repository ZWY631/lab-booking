
W, H = 1900, 1160
parts = []
parts.append(f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}" font-family="Noto Sans CJK SC, sans-serif">')
parts.append('<rect width="100%" height="100%" fill="white"/>')

boxes = {}
def box(name, x, y, w=250, h=78, fill="#f4f7fb"):
    boxes[name] = dict(x=x, y=y, w=w, h=h, cx=x+w/2, cy=y+h/2, l=x, r=x+w, t=y, b=y+h)
    parts.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="8" fill="{fill}" stroke="#2f528f" stroke-width="2.4"/>')
    parts.append(f'<text x="{x+w/2}" y="{y+h/2+10}" text-anchor="middle" font-size="30" fill="#1a1a1a">{name}</text>')

box("department", 1180, 30, 250, 76)
box("laboratory", 1580, 30, 250, 76)
box("sys_permission", 40, 200, 280, 76)
box("sys_role", 400, 200, 230, 76)
box("sys_user", 860, 250, 250, 80)
box("equipment", 1580, 250, 250, 76)
box("sys_role_permission", 200, 430, 340, 76)
box("reservation", 1120, 520, 270, 80)
box("consumable_category", 40, 680, 320, 76)
box("usage_record", 1560, 700, 280, 76)
box("consumable", 40, 900, 260, 76)
box("stock_alert", 40, 1060, 260, 72)
box("stock_transaction", 560, 980, 320, 80)
box("reservation_status_log", 1080, 980, 380, 76)

def poly(points):
    pts = " ".join(f"{x:.1f},{y:.1f}" for x, y in points)
    parts.append(f'<polyline points="{pts}" fill="none" stroke="#333" stroke-width="2.2" stroke-linejoin="round"/>')

def marker(kind, x, y, dx, dy):
    px, py = -dy, dx
    stroke = "#222"
    sw = 2.4
    if kind == "one":
        for dist in (10, 20):
            cx, cy = x + dx*dist, y + dy*dist
            parts.append(f'<line x1="{cx+px*12}" y1="{cy+py*12}" x2="{cx-px*12}" y2="{cy-py*12}" stroke="{stroke}" stroke-width="{sw}"/>')
    elif kind == "zero_one":
        cx, cy = x + dx*12, y + dy*12
        parts.append(f'<circle cx="{cx}" cy="{cy}" r="7.5" fill="white" stroke="{stroke}" stroke-width="{sw}"/>')
        bx, by = x + dx*28, y + dy*28
        parts.append(f'<line x1="{bx+px*12}" y1="{by+py*12}" x2="{bx-px*12}" y2="{by-py*12}" stroke="{stroke}" stroke-width="{sw}"/>')
    elif kind == "many":
        cx, cy = x + dx*36, y + dy*36
        parts.append(f'<circle cx="{cx}" cy="{cy}" r="7.5" fill="white" stroke="{stroke}" stroke-width="{sw}"/>')
        basex, basey = x + dx*22, y + dy*22
        parts.append(f'<line x1="{basex}" y1="{basey}" x2="{x+px*13}" y2="{y+py*13}" stroke="{stroke}" stroke-width="{sw}"/>')
        parts.append(f'<line x1="{basex}" y1="{basey}" x2="{x-px*13}" y2="{y-py*13}" stroke="{stroke}" stroke-width="{sw}"/>')
        parts.append(f'<line x1="{basex}" y1="{basey}" x2="{x}" y2="{y}" stroke="{stroke}" stroke-width="{sw}"/>')

def label(text, x, y):
    w = sum(24 if ord(ch) > 127 else 13 for ch in text) + 12
    parts.append(f'<rect x="{x-w/2}" y="{y-22}" width="{w}" height="32" fill="white" opacity="0.94"/>')
    parts.append(f'<text x="{x}" y="{y+4}" text-anchor="middle" font-size="24" fill="#1a1a1a">{text}</text>')

def unit(x1, y1, x2, y2):
    dx, dy = x2-x1, y2-y1
    n = (dx*dx+dy*dy) ** 0.5 or 1
    return dx/n, dy/n

def rel(points, start_kind, end_kind, text, lx, ly):
    poly(points)
    x0, y0 = points[0]
    x1, y1 = points[1]
    dx, dy = unit(x0, y0, x1, y1)
    marker(start_kind, x0, y0, dx, dy)
    xe, ye = points[-1]
    xp, yp = points[-2]
    dx2, dy2 = unit(xe, ye, xp, yp)
    marker(end_kind, xe, ye, dx2, dy2)
    if text:
        label(text, lx, ly)

B = boxes
rel([(B["department"]["r"], B["department"]["cy"]), (B["laboratory"]["l"], B["laboratory"]["cy"])],
    "zero_one", "many", "所属", 1490, 52)

rel([(B["department"]["cx"], B["department"]["b"]),
     (B["department"]["cx"], 180),
     (B["sys_user"]["cx"]+40, 180),
     (B["sys_user"]["cx"]+40, B["sys_user"]["t"])],
    "zero_one", "many", "所属", 1235, 168)

rel([(B["laboratory"]["cx"], B["laboratory"]["b"]), (B["equipment"]["cx"], B["equipment"]["t"])],
    "one", "many", "存放", 1745, 188)

rel([(B["sys_role"]["r"], B["sys_role"]["cy"]), (B["sys_user"]["l"], B["sys_user"]["cy"]-8)],
    "one", "many", "拥有角色", 748, 248)

rel([(B["sys_permission"]["cx"], B["sys_permission"]["b"]),
     (B["sys_permission"]["cx"], B["sys_role_permission"]["cy"]),
     (B["sys_role_permission"]["l"], B["sys_role_permission"]["cy"])],
    "one", "many", "被授予", 180, 392)

rel([(B["sys_role"]["cx"], B["sys_role"]["b"]),
     (B["sys_role"]["cx"], B["sys_role_permission"]["t"])],
    "one", "many", "配置", 560, 368)

rel([(B["sys_user"]["cx"]-40, B["sys_user"]["b"]),
     (B["sys_user"]["cx"]-40, 490),
     (B["reservation"]["l"], 490),
     (B["reservation"]["l"], B["reservation"]["cy"]-14)],
    "one", "many", "提交(学生/教师)", 960, 476)

rel([(B["sys_user"]["r"], B["sys_user"]["cy"]+8),
     (B["reservation"]["cx"]+20, B["sys_user"]["cy"]+8),
     (B["reservation"]["cx"]+20, B["reservation"]["t"])],
    "zero_one", "many", "审核/取消/登记爽约", 1288, 392)

rel([(B["equipment"]["l"], B["equipment"]["b"]-10),
     (1480, B["equipment"]["b"]-10),
     (1480, B["reservation"]["cy"]+16),
     (B["reservation"]["r"], B["reservation"]["cy"]+16)],
    "one", "many", "被预约", 1515, 470)

rel([(B["reservation"]["cx"]-50, B["reservation"]["b"]),
     (B["reservation"]["cx"]-50, B["reservation_status_log"]["t"])],
    "one", "many", "状态变化", 1205, 860)

rel([(B["reservation"]["r"], B["reservation"]["b"]-8),
     (1505, B["reservation"]["b"]-8),
     (1505, B["usage_record"]["cy"]),
     (B["usage_record"]["l"], B["usage_record"]["cy"])],
    "one", "zero_one", "产生", 1505, 650)

rel([(B["equipment"]["r"], B["equipment"]["cy"]),
     (1870, B["equipment"]["cy"]),
     (1870, B["usage_record"]["cy"]),
     (B["usage_record"]["r"], B["usage_record"]["cy"])],
    "one", "many", "被使用", 1868, 530)

rel([(B["sys_user"]["cx"]+70, B["sys_user"]["b"]),
     (B["sys_user"]["cx"]+70, 450),
     (1680, 450),
     (1680, B["usage_record"]["t"])],
    "one", "many", "实际使用", 1500, 438)

rel([(B["consumable_category"]["cx"]+30, B["consumable_category"]["b"]),
     (B["consumable_category"]["cx"]+30, B["consumable"]["t"])],
    "zero_one", "many", "分类", 250, 830)

rel([(B["consumable"]["r"], B["consumable"]["cy"]),
     (430, B["consumable"]["cy"]),
     (430, B["stock_transaction"]["cy"]),
     (B["stock_transaction"]["l"], B["stock_transaction"]["cy"])],
    "one", "many", "发生变动", 430, 900)

rel([(B["consumable"]["cx"]-50, B["consumable"]["b"]),
     (B["stock_alert"]["cx"]-50, B["stock_alert"]["t"])],
    "one", "many", "预警记录", 210, 1032)

rel([(B["sys_user"]["l"]+20, B["sys_user"]["b"]),
     (B["sys_user"]["l"]+20, 700),
     (640, 700),
     (640, B["stock_transaction"]["t"])],
    "one", "many", "操作(管理员)", 700, 688)

rel([(B["sys_user"]["cx"]+10, B["sys_user"]["b"]),
     (B["sys_user"]["cx"]+10, 900),
     (800, 900),
     (800, B["stock_transaction"]["t"])],
    "zero_one", "many", "领用(出库)", 900, 888)

rel([(B["reservation"]["l"], B["reservation"]["b"]-6),
     (1000, B["reservation"]["b"]-6),
     (1000, B["stock_transaction"]["t"]+20),
     (B["stock_transaction"]["r"], B["stock_transaction"]["t"]+20)],
    "zero_one", "many", "可选关联", 1000, 780)

sx = B["stock_transaction"]["cx"]
sy = B["stock_transaction"]["b"]
poly([(sx-40, sy), (sx-40, sy+48), (sx+50, sy+48), (sx+50, sy)])
marker("zero_one", sx-40, sy, 0, 1)
marker("zero_one", sx+50, sy, 0, 1)
label("冲销原流水", sx+150, sy+52)

parts.append('<text x="1280" y="1135" font-size="22" fill="#333">记号：双竖线表示恰好一个；圆圈加竖线表示零或一个；圆圈加鸦爪表示零或多个</text>')
parts.append("</svg>")
open("/workspace/lab-booking/thesis/figures/fig5-1-ER图-横版.svg", "w", encoding="utf-8").write("\n".join(parts))
print("svg written")
