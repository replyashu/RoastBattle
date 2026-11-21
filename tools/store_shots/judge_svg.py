"""Judge Tadka as SVG: a port of judge/JudgeView.kt drawJudge(), for store screenshots."""
import math

INK = "#2B2B2B"; MOUTH_DARK = "#5A1A1A"; TONGUE = "#FF7A8A"; LIP = "#D9636E"
BLUSH = "rgba(255,111,145,0.35)"; SKIN = "#C98A5A"; NOSE = "#AB7550"; WIG = "#F5F5F5"
WIG_SHADE = "#D9D9D9"; ROBE = "#1E1B2E"; WOOD = "#8D5524"; WOOD_DARK = "#714420"; GOLD = "#FFB300"

_uid = [0]


def judge_svg(size, mouth="REST", mood="NEUTRAL", gavel=True, bg="#2A1F3D"):
    _uid[0] += 1
    uid = f"j{_uid[0]}"
    W = size
    s = W * 0.95
    cx = W / 2
    cy = W / 2 - s * 0.03
    o = []
    a = o.append
    if bg:
        a(f'<circle cx="{W/2}" cy="{W/2}" r="{W/2}" fill="{bg}"/>')
    a(f'<clipPath id="{uid}c"><circle cx="{W/2}" cy="{W/2}" r="{W/2}"/></clipPath><g clip-path="url(#{uid}c)">')
    # robe
    a(f'<path d="M{cx-0.46*s},{cy+0.62*s} C{cx-0.44*s},{cy+0.32*s} {cx-0.20*s},{cy+0.30*s} {cx},{cy+0.30*s} '
      f'C{cx+0.20*s},{cy+0.30*s} {cx+0.44*s},{cy+0.32*s} {cx+0.46*s},{cy+0.62*s} Z" fill="{ROBE}"/>')
    a(f'<path d="M{cx-0.07*s},{cy+0.32*s} L{cx+0.07*s},{cy+0.32*s} L{cx+0.05*s},{cy+0.52*s} L{cx-0.05*s},{cy+0.52*s} Z" fill="#fff"/>')
    a(f'<line x1="{cx}" y1="{cy+0.34*s}" x2="{cx}" y2="{cy+0.51*s}" stroke="{WIG_SHADE}" stroke-width="{0.008*s}"/>')

    def curl(x, y):
        a(f'<circle cx="{x}" cy="{y}" r="{0.085*s}" fill="{WIG_SHADE}"/><circle cx="{x}" cy="{y}" r="{0.075*s}" fill="{WIG}"/>')

    for side in (-1, 1):
        for i in range(4):
            curl(cx + side * 0.33 * s, cy - 0.10 * s + i * 0.11 * s)
    a(f'<circle cx="{cx}" cy="{cy+0.04*s}" r="{0.30*s}" fill="{SKIN}"/>')
    for i in range(7):
        ang = math.pi + (i + 0.5) * math.pi / 7
        curl(cx + math.cos(ang) * 0.30 * s, cy - 0.06 * s + math.sin(ang) * 0.24 * s)
    # brows
    for side in (-1, 1):
        lift = {"SHOCKED": 0.045 * s, "IMPRESSED": 0.03 * s}.get(mood, 0.03 * s if side > 0 else 0)
        inner = lift * 0.6 if side < 0 else lift
        a(f'<line x1="{cx+side*0.06*s}" y1="{cy-0.12*s-inner}" x2="{cx+side*0.17*s}" y2="{cy-0.14*s-lift}" '
          f'stroke="{INK}" stroke-width="{0.022*s}" stroke-linecap="round"/>')
    # eyes + specs
    for side in (-1, 1):
        ex, ey = cx + side * 0.11 * s, cy - 0.03 * s
        r = (0.065 if mood == "SHOCKED" else 0.055) * s
        a(f'<circle cx="{ex}" cy="{ey}" r="{r}" fill="#fff"/>')
        a(f'<circle cx="{ex+0.006*s}" cy="{ey+0.004*s}" r="{0.03*s}" fill="{INK}"/>')
        a(f'<circle cx="{ex+0.016*s}" cy="{ey-0.01*s}" r="{0.01*s}" fill="#fff"/>')
        a(f'<circle cx="{ex}" cy="{ey}" r="{0.085*s}" fill="none" stroke="{INK}" stroke-width="{0.014*s}"/>')
    a(f'<line x1="{cx-0.025*s}" y1="{cy-0.03*s}" x2="{cx+0.025*s}" y2="{cy-0.03*s}" stroke="{INK}" stroke-width="{0.014*s}"/>')
    a(f'<ellipse cx="{cx}" cy="{cy+0.0825*s}" rx="{0.03*s}" ry="{0.0225*s}" fill="{NOSE}"/>')
    for side in (-1, 1):
        a(f'<circle cx="{cx+side*0.19*s}" cy="{cy+0.11*s}" r="{0.04*s}" fill="{BLUSH}"/>')
    _mouth(a, mouth, cx, cy + 0.19 * s, s * 0.95, uid)
    if gavel:
        gx, gy = cx + 0.33 * s, cy + 0.30 * s
        a(f'<g transform="rotate(-30 {gx} {gy})">'
          f'<rect x="{gx-0.02*s}" y="{gy-0.02*s}" width="{0.30*s}" height="{0.04*s}" rx="{0.02*s}" fill="{WOOD}"/>'
          f'<rect x="{gx-0.08*s}" y="{gy-0.07*s}" width="{0.10*s}" height="{0.14*s}" rx="{0.03*s}" fill="{WOOD_DARK}"/>'
          f'<rect x="{gx-0.075*s}" y="{gy-0.07*s}" width="{0.015*s}" height="{0.14*s}" fill="{GOLD}"/></g>')
    a("</g>")
    return f'<svg width="{W}" height="{W}" viewBox="0 0 {W} {W}" xmlns="http://www.w3.org/2000/svg">{"".join(o)}</svg>'


def _mouth(a, shape, mx, my, s, uid):
    def open_mouth(w, h, top=0.0, bottom=0.0, tongue=0.0, tongue_up=False):
        W, H = w * s, h * s
        x0, y0 = mx - W / 2, my - H / 2
        cid = f"{uid}m"
        a(f'<clipPath id="{cid}"><ellipse cx="{mx}" cy="{my}" rx="{W/2}" ry="{H/2}"/></clipPath>')
        a(f'<ellipse cx="{mx}" cy="{my}" rx="{W/2}" ry="{H/2}" fill="{MOUTH_DARK}"/><g clip-path="url(#{cid})">')
        if top:
            a(f'<rect x="{x0}" y="{y0}" width="{W}" height="{H*top}" fill="#fff"/>')
        if bottom:
            a(f'<rect x="{x0}" y="{y0+H-H*bottom}" width="{W}" height="{H*bottom}" fill="#fff"/>')
        if tongue:
            ty = y0 + H * 0.25 if tongue_up else y0 + H
            a(f'<circle cx="{mx}" cy="{ty}" r="{W*tongue}" fill="{TONGUE}"/>')
        a("</g>")

    if shape == "REST":
        rx, ry = 0.08 * s, 0.05 * s
        ecx, ecy = mx, my - 0.07 * s + ry
        p1 = (ecx + rx * math.cos(math.radians(20)), ecy + ry * math.sin(math.radians(20)))
        p2 = (ecx + rx * math.cos(math.radians(160)), ecy + ry * math.sin(math.radians(160)))
        a(f'<path d="M{p1[0]},{p1[1]} A{rx},{ry} 0 0 1 {p2[0]},{p2[1]}" fill="none" stroke="{INK}" '
          f'stroke-width="{0.02*s}" stroke-linecap="round"/>')
    elif shape == "WIDE":
        open_mouth(0.20, 0.17, top=0.2, tongue=0.35)
    elif shape == "OPEN":
        open_mouth(0.16, 0.10, top=0.22, tongue=0.33)
    elif shape == "TEETH":
        open_mouth(0.17, 0.06, top=0.5, bottom=0.3)
    elif shape == "ROUND":
        open_mouth(0.12, 0.10, tongue=0.3)
