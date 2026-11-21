"""Roast Battle launch promo, 1080x1920 @30fps. Key content stays inside y 300..1620 so a 1080x1350 (4:5)
centre crop works for feeds. Judge Tadka uses the app's geometry; mouths from the app's LipSyncAnalyzer."""
import json, math, random, subprocess, sys
import cairo, numpy as np
from PIL import Image, ImageDraw, ImageFont

W, H, FPS = 1080, 1920, 60
MFPS = 30  # mouth shapes were analysed at 30 fps
DUR = 29.2
OUT = sys.argv[1] if len(sys.argv) > 1 else "video_noaudio.mp4"
ONLY = float(sys.argv[2]) if len(sys.argv) > 2 else None
LINES = json.load(open("lines.json"))

def C(h): return (((h >> 16) & 255) / 255, ((h >> 8) & 255) / 255, (h & 255) / 255, ((h >> 24) & 255) / 255)
STAGE = C(0xFF16101F); PANEL = C(0xFF221A30); PANEL_HI = C(0xFF2A1F3D); BRAND = C(0xFFFF3D57)
GOLD = C(0xFFFFC93C); MUTED = C(0xFFB8AFC9); PURPLE = C(0xFF7C4DFF); WA = C(0xFF25D366); WHITE = (1, 1, 1, 1)

CUES = {"hook": 0.35, "priya": 4.75, "rahul": 9.55, "verdict": 15.55, "cta": 25.95}
SCENES_T = [0, 4.4, 15.2, 20.6, 23.4, 25.4]
json.dump({"cues": CUES, "cuts": SCENES_T[1:], "dur": DUR}, open("timeline.json", "w"))

# ------------------------------------------------------------ easing
def clamp(v, a=0.0, b=1.0): return max(a, min(b, v))
def prog(t, t0, d): return clamp((t - t0) / d)
def ease_out(p): return 1 - (1 - p) ** 3
def ease_in_out(p): return 3 * p * p - 2 * p * p * p
def back(p, k=1.70158):
    if p <= 0: return 0.0
    if p >= 1: return 1.0
    p -= 1; return p * p * ((k + 1) * p + k) + 1

# ------------------------------------------------------------ text
FONTS = {"bold": "/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf",
         "semi": "/usr/share/fonts/truetype/google-fonts/Poppins-Medium.ttf",
         "reg": "/usr/share/fonts/truetype/google-fonts/Poppins-Regular.ttf",
         "deva": "fonts/NotoSansDevanagari.ttf", "bn": "fonts/NotoSansBengali.ttf", "te": "fonts/NotoSansTelugu.ttf",
         "ta": "/usr/share/fonts/truetype/noto/NotoSansTamil-Bold.ttf",
         "ko": "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
         "emoji": "/usr/share/fonts/truetype/noto/NotoColorEmoji.ttf"}
_fc, _tc = {}, {}

def font(name, size):
    if (name, size) not in _fc:
        path = FONTS[name]
        kw = {"index": 1} if name == "ko" else {}
        f = ImageFont.truetype(path, size, layout_engine=ImageFont.Layout.RAQM, **kw)
        if name in ("deva", "bn", "te"):
            try: f.set_variation_by_name("Bold")
            except Exception: pass
        _fc[(name, size)] = f
    return _fc[(name, size)]

def script_font(text, weight):
    for ch in text:
        o = ord(ch)
        if 0x0900 <= o <= 0x097F: return "deva"
        if 0x0980 <= o <= 0x09FF: return "bn"
        if 0x0B80 <= o <= 0x0BFF: return "ta"
        if 0x0C00 <= o <= 0x0C7F: return "te"
        if 0xAC00 <= o <= 0xD7AF: return "ko"
    return weight

def text_surface(text, size, color=WHITE, weight="bold"):
    key = (text, size, color, weight)
    if key in _tc: return _tc[key]
    if weight == "emoji":
        f = ImageFont.truetype(FONTS["emoji"], 109)
        im = Image.new("RGBA", (180, 180), (0, 0, 0, 0)); ImageDraw.Draw(im).text((10, 10), text, font=f, embedded_color=True)
        im = im.crop(im.getbbox()); sc = size / im.height
        im = im.resize((max(1, int(im.width * sc)), size), Image.LANCZOS)
    else:
        f = font(script_font(text, weight), size)
        l, t, r, b = f.getbbox(text); asc, desc = f.getmetrics(); pad = int(size * 0.25)
        im = Image.new("RGBA", (r - l + 2 * pad, asc + desc + 2 * pad), (0, 0, 0, 0))
        ImageDraw.Draw(im).text((pad - l, pad), text, font=f, fill=tuple(int(v * 255) for v in color))
    arr = np.asarray(im).astype(np.float32); a = arr[..., 3:4] / 255.0
    bgra = np.dstack([arr[..., 2:3] * a, arr[..., 1:2] * a, arr[..., 0:1] * a, arr[..., 3:4]]).astype(np.uint8)
    h, w = bgra.shape[:2]
    stride = cairo.ImageSurface.format_stride_for_width(cairo.FORMAT_ARGB32, w)
    buf = np.zeros((h, stride // 4, 4), np.uint8); buf[:, :w] = bgra
    surf = cairo.ImageSurface.create_for_data(memoryview(buf).cast("B"), cairo.FORMAT_ARGB32, w, h, stride)
    _tc[key] = (surf, w, h, buf)
    return _tc[key]

def draw_text(x, text, cx, cy, size, color=WHITE, weight="bold", alpha=1.0, scale=1.0, anchor="c"):
    surf, w, h, _ = text_surface(text, size, color, weight)
    x.save(); x.translate(cx, cy); x.scale(scale, scale)
    ox = -w / 2 if anchor == "c" else (-size * 0.25 if anchor == "l" else -w)
    x.set_source_surface(surf, ox, -h / 2); x.paint_with_alpha(alpha); x.restore()

def text_width(text, size, weight="bold"):
    return text_surface(text, size, WHITE, weight)[1] - int(size * 0.5)

def wrap(text, size, maxw, weight="semi"):
    words, lines, cur = text.split(), [], ""
    for wd in words:
        trial = (cur + " " + wd).strip()
        if text_width(trial, size, weight) <= maxw or not cur: cur = trial
        else: lines.append(cur); cur = wd
    if cur: lines.append(cur)
    return lines

# ------------------------------------------------------------ shapes
def rrect_path(x, l, t, w, h, r):
    r = min(r, w / 2, h / 2)
    x.new_path(); x.arc(l + w - r, t + r, r, -math.pi / 2, 0); x.arc(l + w - r, t + h - r, r, 0, math.pi / 2)
    x.arc(l + r, t + h - r, r, math.pi / 2, math.pi); x.arc(l + r, t + r, r, math.pi, 1.5 * math.pi); x.close_path()

def rrect(x, c, l, t, w, h, r, alpha=1.0):
    rrect_path(x, l, t, w, h, r); x.set_source_rgba(c[0], c[1], c[2], c[3] * alpha); x.fill()

def stage_bg(x, glow=BRAND, gy=980):
    x.rectangle(0, 0, W, H); x.set_source_rgba(*STAGE); x.fill()
    g = cairo.RadialGradient(W / 2, gy, 40, W / 2, gy, 900)
    g.add_color_stop_rgba(0, glow[0], glow[1], glow[2], 0.30); g.add_color_stop_rgba(1, glow[0], glow[1], glow[2], 0)
    x.set_source(g); x.paint()
    embers(x, glow)

T_GLOBAL = [0.0]
def embers(x, glow):
    t = T_GLOBAL[0]; rnd = random.Random(11)
    for i in range(28):
        bx = rnd.uniform(0, W); sp = rnd.uniform(40, 110); r = rnd.uniform(3, 9); ph = rnd.uniform(0, 50)
        y = H + 40 - ((t + ph) * sp) % (H + 80)
        xx = bx + math.sin((t + ph) * 0.7 + i) * 30
        a = 0.10 + 0.12 * (0.5 + 0.5 * math.sin((t + ph) * 1.3))
        c = glow if i % 3 else GOLD
        gr = cairo.RadialGradient(xx, y, 0, xx, y, r * 3)
        gr.add_color_stop_rgba(0, c[0], c[1], c[2], a); gr.add_color_stop_rgba(1, c[0], c[1], c[2], 0)
        x.set_source(gr); x.arc(xx, y, r * 3, 0, 2 * math.pi); x.fill()

def confetti(x, t, seed, colors, n=40, alpha=0.9, t0=0.0):
    rnd = random.Random(seed)
    for i in range(n):
        px = rnd.uniform(0, W); vy = rnd.uniform(380, 820); vx = rnd.uniform(-180, 180); sz = rnd.uniform(10, 22)
        dt = t - t0 - rnd.uniform(0, 0.25)
        if dt < 0: continue
        py = 250 + rnd.uniform(-60, 60) - 900 * math.exp(-dt * 2.2) * 0 + (-700 + vy * dt * 1.0 + 900 * dt * dt)
        px2 = px + vx * dt + math.sin(dt * 5 + i) * 20
        c = colors[i % len(colors)]
        x.save(); x.translate(px2, py); x.rotate(dt * 4 + i)
        x.rectangle(-sz / 2, -sz / 4, sz, sz / 2); x.set_source_rgba(c[0], c[1], c[2], alpha); x.fill(); x.restore()

def pill(x, text, cx, cy, size, bg, fg, alpha=1.0, scale=1.0, weight="bold"):
    tw = text_width(text, size, weight); padx = size * 0.8; pady = size * 0.42
    w, h = tw + 2 * padx, size * 1.0 + 2 * pady
    x.save(); x.translate(cx, cy); x.scale(scale, scale)
    rrect(x, bg, -w / 2, -h / 2, w, h, h / 2, alpha); draw_text(x, text, 0, 0, size, fg, weight, alpha)
    x.restore()

# ------------------------------------------------------------ Judge Tadka (port of judge/JudgeView.kt)
INK = C(0xFF2B2B2B); MOUTH_DARK = C(0xFF5A1A1A); TONGUE = C(0xFFFF7A8A); LIP = C(0xFFD9636E)
BLUSH = (1, 0.435, 0.57, 0.35); SKIN = C(0xFFC98A5A); NOSE = C(0xFFAB7550); WIG = C(0xFFF5F5F5)
WIG_SHADE = C(0xFFD9D9D9); ROBE = C(0xFF1E1B2E); WOOD = C(0xFF8D5524); WOOD_DARK = C(0xFF714420); GAVEL_GOLD = C(0xFFFFB300)

def circle(x, cx, cy, r, c):
    x.new_path(); x.arc(cx, cy, r, 0, 2 * math.pi); x.set_source_rgba(*c); x.fill()

def line(x, x1, y1, x2, y2, w, c, cap=cairo.LINE_CAP_ROUND):
    x.new_path(); x.move_to(x1, y1); x.line_to(x2, y2); x.set_line_width(w); x.set_line_cap(cap); x.set_source_rgba(*c); x.stroke()

def ellipse(x, cx, cy, rx, ry):
    x.save(); x.translate(cx, cy); x.scale(rx, ry); x.new_path(); x.arc(0, 0, 1, 0, 2 * math.pi); x.restore()

def judge(x, cx0, cy0, size, mouth="REST", mood="NEUTRAL", blink=False, bobv=0.5, gavel=True, disc=PANEL_HI, gavel_angle=-30):
    """Judge in a disc of diameter `size`, centred at (cx0, cy0)."""
    x.save()
    if disc:
        circle(x, cx0, cy0, size / 2, disc)
    x.new_path(); x.arc(cx0, cy0, size / 2, 0, 2 * math.pi); x.clip()
    s = size * 0.95; cx = cx0; cy = cy0 - s * 0.03 + (bobv - 0.5) * s * 0.02
    x.new_path(); x.move_to(cx - 0.46 * s, cy + 0.62 * s)
    x.curve_to(cx - 0.44 * s, cy + 0.32 * s, cx - 0.20 * s, cy + 0.30 * s, cx, cy + 0.30 * s)
    x.curve_to(cx + 0.20 * s, cy + 0.30 * s, cx + 0.44 * s, cy + 0.32 * s, cx + 0.46 * s, cy + 0.62 * s)
    x.close_path(); x.set_source_rgba(*ROBE); x.fill()
    x.new_path(); x.move_to(cx - 0.07 * s, cy + 0.32 * s); x.line_to(cx + 0.07 * s, cy + 0.32 * s)
    x.line_to(cx + 0.05 * s, cy + 0.52 * s); x.line_to(cx - 0.05 * s, cy + 0.52 * s); x.close_path(); x.set_source_rgba(1, 1, 1, 1); x.fill()
    line(x, cx, cy + 0.34 * s, cx, cy + 0.51 * s, 0.008 * s, WIG_SHADE, cairo.LINE_CAP_BUTT)
    def curl(px, py): circle(x, px, py, 0.085 * s, WIG_SHADE); circle(x, px, py, 0.075 * s, WIG)
    for side in (-1, 1):
        for i in range(4): curl(cx + side * 0.33 * s, cy - 0.10 * s + i * 0.11 * s)
    circle(x, cx, cy + 0.04 * s, 0.30 * s, SKIN)
    for i in range(7):
        a = math.pi + (i + 0.5) * math.pi / 7
        curl(cx + math.cos(a) * 0.30 * s, cy - 0.06 * s + math.sin(a) * 0.24 * s)
    for side in (-1, 1):
        lift = {"SHOCKED": 0.045 * s, "IMPRESSED": 0.03 * s}.get(mood, 0.03 * s if side > 0 else 0)
        inner = lift * 0.6 if side < 0 else lift
        line(x, cx + side * 0.06 * s, cy - 0.12 * s - inner, cx + side * 0.17 * s, cy - 0.14 * s - lift, 0.022 * s, INK)
    for side in (-1, 1):
        ex, ey = cx + side * 0.11 * s, cy - 0.03 * s
        if blink:
            line(x, ex - 0.05 * s, ey, ex + 0.05 * s, ey, 0.02 * s, INK)
        else:
            circle(x, ex, ey, (0.065 if mood == "SHOCKED" else 0.055) * s, WHITE)
            circle(x, ex + 0.006 * s, ey + 0.004 * s, 0.03 * s, INK)
            circle(x, ex + 0.016 * s, ey - 0.01 * s, 0.01 * s, WHITE)
        x.new_path(); x.arc(ex, ey, 0.085 * s, 0, 2 * math.pi); x.set_line_width(0.014 * s); x.set_source_rgba(*INK); x.stroke()
    line(x, cx - 0.025 * s, cy - 0.03 * s, cx + 0.025 * s, cy - 0.03 * s, 0.014 * s, INK, cairo.LINE_CAP_BUTT)
    ellipse(x, cx, cy + 0.0825 * s, 0.03 * s, 0.0225 * s); x.set_source_rgba(*NOSE); x.fill()
    for side in (-1, 1): circle(x, cx + side * 0.19 * s, cy + 0.11 * s, 0.04 * s, BLUSH)
    draw_mouth(x, mouth, cx, cy + 0.19 * s, s * 0.95)
    if gavel:
        gx, gy = cx + 0.33 * s, cy + 0.30 * s
        x.save(); x.translate(gx, gy); x.rotate(math.radians(gavel_angle))
        rrect(x, WOOD, -0.02 * s, -0.02 * s, 0.30 * s, 0.04 * s, 0.02 * s)
        rrect(x, WOOD_DARK, -0.08 * s, -0.07 * s, 0.10 * s, 0.14 * s, 0.03 * s)
        x.rectangle(-0.075 * s, -0.07 * s, 0.015 * s, 0.14 * s); x.set_source_rgba(*GAVEL_GOLD); x.fill()
        x.restore()
    x.restore()

def draw_mouth(x, shape, mx, my, s):
    def open_mouth(w, h, top=0.0, bottom=0.0, tongue=0.0, tongue_up=False):
        Wd, Hd = w * s, h * s; x0, y0 = mx - Wd / 2, my - Hd / 2
        x.save(); ellipse(x, mx, my, Wd / 2, Hd / 2); x.set_source_rgba(*MOUTH_DARK); x.fill_preserve(); x.clip()
        if top: x.rectangle(x0, y0, Wd, Hd * top); x.set_source_rgba(1, 1, 1, 1); x.fill()
        if bottom: x.rectangle(x0, y0 + Hd - Hd * bottom, Wd, Hd * bottom); x.set_source_rgba(1, 1, 1, 1); x.fill()
        if tongue:
            ty = y0 + Hd * 0.25 if tongue_up else y0 + Hd
            circle(x, mx, ty, Wd * tongue, TONGUE)
        x.restore()
        return x0, y0, Wd, Hd
    if shape == "REST":
        rx, ry = 0.08 * s, 0.05 * s; ecy = my - 0.07 * s + ry
        x.save(); x.translate(mx, ecy); x.scale(rx, ry); x.new_path(); x.arc(0, 0, 1, math.radians(20), math.radians(160)); x.restore()
        x.set_line_width(0.02 * s); x.set_line_cap(cairo.LINE_CAP_ROUND); x.set_source_rgba(*INK); x.stroke()
    elif shape == "CLOSED":
        line(x, mx - 0.07 * s, my, mx + 0.07 * s, my, 0.04 * s, LIP); line(x, mx - 0.07 * s, my, mx + 0.07 * s, my, 0.014 * s, INK)
    elif shape == "TEETH": open_mouth(0.17, 0.06, top=0.5, bottom=0.3)
    elif shape == "OPEN": open_mouth(0.16, 0.10, top=0.22, tongue=0.33)
    elif shape == "WIDE": open_mouth(0.20, 0.17, top=0.2, tongue=0.35)
    elif shape == "ROUND": open_mouth(0.12, 0.10, tongue=0.3)
    elif shape == "PUCKER":
        ellipse(x, mx, my, 0.035 * s + 0.018 * s, 0.0375 * s + 0.018 * s); x.set_source_rgba(*LIP); x.fill()
        ellipse(x, mx, my, 0.035 * s, 0.0375 * s); x.set_source_rgba(*MOUTH_DARK); x.fill()
    elif shape == "FV":
        x0, y0, Wd, Hd = open_mouth(0.15, 0.06, top=0.6)
        line(x, x0 + 0.01 * s, y0 + Hd, x0 + Wd - 0.01 * s, y0 + Hd, 0.025 * s, LIP)
    elif shape == "TONGUE": open_mouth(0.15, 0.10, top=0.15, tongue=0.3, tongue_up=True)

def mouth_at(line_, t):
    t0 = CUES[line_]; m = LINES[line_]["mouths"]; i = int((t - t0) * MFPS)
    return m[i] if 0 <= i < len(m) else "REST"

def blinking(t):
    rnd = random.Random(5); bt = rnd.uniform(0.8, 1.8)
    while bt < DUR + 1:
        if bt <= t < bt + 0.12: return True
        bt += rnd.uniform(2.2, 4.0)
    return False

def bobv(t):
    p = (t % 2.8) / 1.4; p = p if p <= 1 else 2 - p
    return ease_in_out(p)

def gavel_hit(t, t_hit):
    """Gavel angle: raised, then slams at t_hit."""
    d = t - t_hit
    if d < -0.35: return -30
    if d < 0: return -30 - 45 * ease_out(prog(t, t_hit - 0.35, 0.25))
    return -75 + 45 * ease_out(prog(t, t_hit, 0.12))

# ------------------------------------------------------------ subtitles (judge lines)
SUBS = {"hook": "Order! Order! Let's see whose roast is the hottest!",
        "verdict": "Leo made even Google Maps laugh! Today's trophy goes to Leo!",
        "cta": "Roast Battle. Download it now!"}

def subtitle(x, key, t, y):
    t0 = CUES[key]; t1 = t0 + LINES[key]["dur"] + 0.2
    if not (t0 - 0.1 <= t <= t1): return
    a = min(prog(t, t0 - 0.1, 0.15), 1 - prog(t, t1 - 0.15, 0.15))
    lines = wrap(SUBS[key], 44, 860, "semi")
    h = 70 * len(lines) + 40; w = max(text_width(l, 44, "semi") for l in lines) + 80
    rrect(x, (0, 0, 0, 0.6), W / 2 - w / 2, y - h / 2, w, h, 32, a)
    for i, l in enumerate(lines):
        draw_text(x, l, W / 2, y - h / 2 + 20 + 35 + i * 70, 44, WHITE, "semi", alpha=a)

def word_pop(x, words, t, t0, cx, cy, size, colors=None, stagger=0.09):
    widths = [text_width(w_, size) for w_ in words]; gap = 0.28 * size
    total = sum(widths) + gap * (len(words) - 1); px = cx - total / 2
    for i, (w_, ww) in enumerate(zip(words, widths)):
        p = prog(t, t0 + i * stagger, 0.32)
        if p > 0.02:
            draw_text(x, w_, px + ww / 2, cy + (1 - ease_out(p)) * 40, size, colors[i] if colors else WHITE,
                      alpha=clamp(p * 2), scale=0.7 + 0.3 * back(p))
        px += ww + gap

# ------------------------------------------------------------ scenes
def scene_hook(x, t):
    stage_bg(x)
    word_pop(x, ["Think", "you're", "funny?"], t, -0.25, W / 2, 400, 96)
    p = back(prog(t, -0.2, 0.5))
    if p > 0.01:
        judge(x, W / 2, 960, 640 * p, mouth_at("hook", t), "NEUTRAL", blinking(t), bobv(t),
              gavel_angle=gavel_hit(t, 0.75) if t < 2.0 else gavel_hit(t, 1.25))
    # "BANG" on gavel hits
    for th in (0.75, 1.25):
        d = t - th
        if 0 <= d < 0.35:
            draw_text(x, "BANG!", W / 2 + 270, 1180 - d * 80, 64, GOLD, alpha=1 - d / 0.35, scale=0.8 + d)
    subtitle(x, "hook", t, 1470)

def bubble(x, name, avatar_c, text, t, t0, top, left_side, typing_until):
    p = back(prog(t, t0, 0.4))
    if p <= 0.01: return
    lines = wrap(text, 42, 640, "semi")
    bw = 760; bh = 92 + 62 * len(lines)
    l = 150 if left_side else W - 150 - bw
    x.save(); ax = 90 if left_side else W - 90; x.translate(ax, top + 40); x.scale(p, p); x.translate(-ax, -top - 40)
    circle(x, ax, top + 40, 42, avatar_c); draw_text(x, name[0], ax, top + 40, 44, WHITE)
    rrect(x, PANEL_HI if left_side else PANEL, l, top, bw, bh, 34)
    draw_text(x, name, l + 40, top + 44, 32, avatar_c, anchor="l")
    if t < typing_until:
        for i in range(3):
            o = 0.5 + 0.5 * math.sin(t * 9 - i * 0.9)
            circle(x, l + 60 + i * 34, top + 110, 10, (1, 1, 1, 0.35 + 0.5 * o))
    else:
        # reveal words progressively with the voice
        dur = LINES[{"Maya": "priya", "Leo": "rahul"}.get(name, name.lower())]["dur"]; frac = clamp((t - typing_until) / (dur * 0.85))
        words_total = sum(len(l_.split()) for l_ in lines); shown = max(1, int(round(frac * words_total)))
        k = 0
        for i, l_ in enumerate(lines):
            ws = l_.split(); vis = ws[:max(0, shown - k)]; k += len(ws)
            if vis: draw_text(x, " ".join(vis), l + 40, top + 108 + i * 62, 42, WHITE, "semi", anchor="l")
    x.restore()

PRIYA_TXT = "Leo's gym membership is so old, it's now a collectible antique 🏋️"
RAHUL_TXT = "Maya says she's '5 minutes away'... and even Google Maps starts laughing 😂"

def scene_battle(x, t):
    T0 = SCENES_T[1]
    stage_bg(x, PURPLE, 1000)
    a = ease_out(prog(t, T0, 0.3))
    draw_text(x, "Maya  vs  Leo", W / 2, 360, 64, WHITE, alpha=a)
    pill(x, "Round 1", W / 2, 450, 32, (1, 1, 1, 0.1), MUTED, alpha=a, weight="semi")
    bubble(x, "Maya", BRAND, PRIYA_TXT.replace(" 🏋️", ""), t, CUES["priya"] - 0.3, 560, True, CUES["priya"] + 0.05)
    bubble(x, "Leo", GOLD, RAHUL_TXT.replace(" 😂", ""), t, CUES["rahul"] - 0.3, 880, False, CUES["rahul"] + 0.05)
    # judge watches from the bottom, reacting
    mood = "SHOCKED" if t > CUES["rahul"] + 3.6 else ("IMPRESSED" if t > CUES["priya"] + 3.2 else "NEUTRAL")
    jp = ease_out(prog(t, T0, 0.4))
    judge(x, W / 2, 1400 + (1 - jp) * 300, 380, "WIDE" if mood == "SHOCKED" else "REST", mood, blinking(t), bobv(t), gavel=False)
    if mood != "NEUTRAL":
        tag = "Ooh! 🔥" if mood == "IMPRESSED" else "OHHH! 💀"
        t_tag = CUES["priya"] + 3.2 if mood == "IMPRESSED" else CUES["rahul"] + 3.6
        p = back(prog(t, t_tag, 0.3))
        pill(x, tag.split()[0], W / 2 + 270, 1260, 40, GOLD, STAGE, scale=p)

SCORES = [("Wit", 9, 7), ("Burn", 9, 6), ("Originality", 8, 7), ("Comeback", 9, 6)]

def scene_verdict(x, t):
    T0 = SCENES_T[2]
    stage_bg(x, GOLD, 700)
    win_t = CUES["verdict"] + 3.3
    mood = "IMPRESSED"
    judge(x, W / 2, 570, 420, mouth_at("verdict", t), mood, blinking(t), bobv(t), gavel_angle=gavel_hit(t, win_t))
    # score card
    card_p = ease_out(prog(t, T0 + 0.4, 0.4))
    top = 820 + (1 - card_p) * 60
    rrect(x, PANEL_HI, 110, top, 860, 450, 40, card_p)
    draw_text(x, "Leo", 700, top + 60, 38, GOLD, alpha=card_p); draw_text(x, "Maya", 860, top + 60, 38, WHITE, alpha=card_p)
    for i, (lab, a_, b_) in enumerate(SCORES):
        y = top + 140 + i * 78
        p = ease_out(prog(t, T0 + 0.8 + i * 0.35, 0.5))
        draw_text(x, lab, 160, y, 38, MUTED, "semi", alpha=card_p, anchor="l")
        # bars
        rrect(x, (1, 1, 1, 0.08), 470, y - 9, 150, 18, 9, card_p)
        rrect(x, GOLD, 470, y - 9, 150 * a_ / 10 * p, 18, 9, card_p)
        if p > 0.05: draw_text(x, str(round(a_ * p)), 700, y, 40, GOLD, alpha=card_p)
        if p > 0.05: draw_text(x, str(round(b_ * p)), 860, y, 40, WHITE, alpha=card_p)
    tp = back(prog(t, win_t, 0.45))
    if tp > 0.01:
        tw = text_width("Leo wins!", 92)
        x.save(); x.translate(W / 2, 1345); x.scale(tp, tp)
        draw_text(x, "🏆", -tw / 2 - 20, 0, 90, weight="emoji")
        draw_text(x, "Leo wins!", 50, 0, 92, GOLD)
        x.restore()
        confetti(x, t, 3, [GOLD, BRAND, WHITE, PURPLE], n=60, t0=win_t)
    subtitle(x, "verdict", t, 1490)

MODES = [("Challenge friends on WhatsApp", "Send a link, they roast back", WA, "💬"),
         ("Pass the phone", "2 players · up to 3 rounds", GOLD, "📱"),
         ("Roast the AI", "Battle Roastbot solo", PURPLE, "🤖")]

def scene_modes(x, t):
    T0 = SCENES_T[3]
    stage_bg(x)
    word_pop(x, ["3", "ways", "to", "battle"], t, T0, W / 2, 420, 88, colors=[BRAND, WHITE, WHITE, WHITE])
    for i, (title, sub, col, emo) in enumerate(MODES):
        p = back(prog(t, T0 + 0.35 + i * 0.25, 0.45))
        if p <= 0.01: continue
        y = 640 + i * 270
        x.save(); x.translate(W / 2, y); x.scale(p, p); x.translate(-W / 2, -y)
        rrect(x, PANEL_HI, 110, y - 105, 860, 210, 40)
        rrect(x, col, 150, y - 65, 130, 130, 32)
        draw_text(x, emo, 215, y, 70, weight="emoji")
        draw_text(x, title if len(title) < 22 else "Challenge on WhatsApp", 320, y - 30, 46, WHITE, anchor="l")
        draw_text(x, sub, 320, y + 35, 34, MUTED, "semi", anchor="l")
        x.restore()

LANGS = ["English", "Español", "Français", "Deutsch", "Italiano", "한국어", "हिन्दी", "Hinglish", "বাংলা", "தமிழ்", "తెలుగు", "मराठी"]

def scene_langs(x, t):
    T0 = SCENES_T[4]
    stage_bg(x, PURPLE)
    draw_text(x, "Roast in 12 languages", W / 2, 420, 76, WHITE, alpha=ease_out(prog(t, T0, 0.25)))
    for i, lg in enumerate(LANGS):
        r, c = divmod(i, 3)
        p = back(prog(t, T0 + 0.15 + i * 0.06, 0.35))
        if p <= 0.01: continue
        col = [BRAND, GOLD, WHITE][(i + r) % 3]
        pill(x, lg, W / 2 + (c - 1) * 320, 640 + r * 190, 46, PANEL_HI, col, scale=p)

ICON = None
def scene_cta(x, t):
    global ICON
    T0 = SCENES_T[5]
    stage_bg(x, BRAND, 900)
    if ICON is None: ICON = cairo.ImageSurface.create_from_png("/home/claude/RoastBattle/store/icon-512.png")
    p = back(prog(t, T0, 0.45))
    if p > 0.02:
        sz = 280 * p
        x.save(); x.translate(W / 2, 520); rrect_path(x, -sz / 2, -sz / 2, sz, sz, sz * 0.22); x.clip()
        x.scale(sz / 512, sz / 512); x.set_source_surface(ICON, -256, -256); x.paint(); x.restore()
    a = ease_out(prog(t, T0 + 0.2, 0.3))
    draw_text(x, "ROAST", W / 2, 790 + (1 - a) * 30, 130, BRAND, alpha=a)
    draw_text(x, "BATTLE", W / 2, 920 + (1 - a) * 30, 130, WHITE, alpha=a)
    draw_text(x, "AI judges your roasts", W / 2, 1035, 48, GOLD, "semi", alpha=ease_out(prog(t, T0 + 0.35, 0.3)))
    p3 = back(prog(t, T0 + 0.55, 0.35)); pulse = 1 + 0.035 * math.sin(max(0, t - T0 - 1.2) * 6)
    if p3 > 0: pill(x, "Free on Google Play", W / 2, 1170, 52, BRAND, WHITE, scale=p3 * pulse)
    draw_text(x, "Search “Roast Battle” on Play Store", W / 2, 1275, 36, MUTED, "semi", alpha=ease_out(prog(t, T0 + 0.8, 0.3)))
    jp = ease_out(prog(t, T0 + 0.3, 0.45))
    judge(x, W / 2, 1480 + (1 - jp) * 400, 260, mouth_at("cta", t), "IMPRESSED", blinking(t), bobv(t), gavel=False)

SCENES = [scene_hook, scene_battle, scene_verdict, scene_modes, scene_langs, scene_cta]

TRANS = 0.42
_layers = {}
def layer(k):
    if k not in _layers: _layers[k] = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H)
    return _layers[k]

def draw_scene(i, t, surf):
    x = cairo.Context(surf); x.set_operator(cairo.OPERATOR_CLEAR); x.paint(); x.set_operator(cairo.OPERATOR_OVER)
    t0 = SCENES_T[i]; t1 = SCENES_T[i + 1] if i + 1 < len(SCENES_T) else DUR
    z = 1 + 0.03 * ease_in_out(prog(t, t0, t1 - t0 + TRANS))   # slow push-in for the whole scene
    x.translate(W / 2, H / 2); x.scale(z, z); x.translate(-W / 2, -H / 2)
    SCENES[i](x, t)

def render(t, surf):
    T_GLOBAL[0] = t
    x = cairo.Context(surf)
    i = max(k for k, s in enumerate(SCENES_T) if t >= s)
    d = t - SCENES_T[i]
    if i > 0 and d < TRANS:
        e = ease_in_out(d / TRANS)
        a, b = layer("a"), layer("b")
        draw_scene(i - 1, t, a); draw_scene(i, t, b)
        x.set_source_rgba(*STAGE); x.paint()
        # outgoing: drifts up, shrinks a touch, fades
        x.save(); x.translate(W / 2, H / 2 - e * 220); s_ = 1 - 0.06 * e; x.scale(s_, s_); x.translate(-W / 2, -H / 2)
        x.set_source_surface(a, 0, 0); x.paint_with_alpha(1 - e); x.restore()
        # incoming: rises from below, settles at full size
        x.save(); x.translate(W / 2, H / 2 + (1 - e) * 260); s_ = 1.05 - 0.05 * e; x.scale(s_, s_); x.translate(-W / 2, -H / 2)
        x.set_source_surface(b, 0, 0); x.paint_with_alpha(e); x.restore()
    else:
        draw_scene(i, t, surf)

if __name__ == "__main__":
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H)
    if ONLY is not None:
        render(ONLY, surf); surf.write_to_png(OUT); sys.exit()
    ff = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", f"{W}x{H}", "-r", str(FPS),
                           "-i", "-", "-c:v", "libx264", "-preset", "slow", "-crf", "16", "-pix_fmt", "yuv420p", OUT], stdin=subprocess.PIPE)
    n = int(DUR * FPS)
    for f in range(n):
        x = cairo.Context(surf); x.set_operator(cairo.OPERATOR_CLEAR); x.paint()
        render(f / FPS, surf); surf.flush(); ff.stdin.write(bytes(surf.get_data()))
        if f % 150 == 0: print("frame", f, "/", n, flush=True)
    ff.stdin.close(); ff.wait()
