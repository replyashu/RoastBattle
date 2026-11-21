"""Play Store phone screenshots (1080x1920, 9:16) for Roast Battle.

Each shot = a caption on the stage background + a phone showing a mock of the real screen
(same colours, shapes and Judge Tadka drawing as the app). Run: python3 tools/store_shots/make.py
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from judge_svg import judge_svg  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "store" / "phone"
OUT.mkdir(parents=True, exist_ok=True)

# ---------- icons (Material-style, inline) ----------
def icon(name, size=24, color="currentColor"):
    paths = {
        "back": "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
        "send": "M2.01 21 23 12 2.01 3 2 10l15 2-15 2z",
        "groups": "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5s-3 1.34-3 3 1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5C15 14.17 10.33 13 8 13zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z",
        "robot": "M20 9V7c0-1.1-.9-2-2-2h-3c0-1.66-1.34-3-3-3S9 3.34 9 5H6c-1.1 0-2 .9-2 2v2c-1.66 0-3 1.34-3 3s1.34 3 3 3v4c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2v-4c1.66 0 3-1.34 3-3s-1.34-3-3-3zM7.5 11.5c0-.83.67-1.5 1.5-1.5s1.5.67 1.5 1.5S9.83 13 9 13s-1.5-.67-1.5-1.5zM16 17H8v-2h8v2zm-1-4c-.83 0-1.5-.67-1.5-1.5S14.17 10 15 10s1.5.67 1.5 1.5S15.83 13 15 13z",
        "mic": "M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z",
        "stop": "M6 6h12v12H6z",
        "share": "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z",
        "trophy": "M19 5h-2V3H7v2H5c-1.1 0-2 .9-2 2v1c0 2.55 1.92 4.63 4.39 4.94.63 1.5 1.98 2.63 3.61 2.96V19H7v2h10v-2h-4v-3.1c1.63-.33 2.98-1.46 3.61-2.96C19.08 12.63 21 10.55 21 8V7c0-1.1-.9-2-2-2zM5 8V7h2v3.82C5.84 10.4 5 9.3 5 8zm14 0c0 1.3-.84 2.4-2 2.82V7h2v1z",
        "settings": "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z",
        "keyboard": "M20 5H4c-1.1 0-1.99.9-1.99 2L2 17c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm-9 3h2v2h-2V8zm0 3h2v2h-2v-2zM8 8h2v2H8V8zm0 3h2v2H8v-2zm-1 2H5v-2h2v2zm0-3H5V8h2v2zm9 7H8v-2h8v2zm0-4h-2v-2h2v2zm0-3h-2V8h2v2zm3 3h-2v-2h2v2zm0-3h-2V8h2v2z",
        "check": "M9 16.17 4.83 12l-1.42 1.42L9 19 21 7l-1.41-1.41z",
        "volume": "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z",
        "flag": "M14.4 6 14 4H5v17h2v-7h5.6l.4 2h7V6z",
    }
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24"><path fill="{color}" d="{paths[name]}"/></svg>'


CSS = """
* { box-sizing: border-box; margin: 0; padding: 0; }
html, body { width: 1080px; height: 1920px; overflow: hidden; }
body { font-family: 'Poppins', 'Noto Sans Bengali', 'Noto Sans Devanagari', 'Noto Sans Tamil', 'Noto Sans Telugu', 'Noto Sans CJK KR', sans-serif;
  background: radial-gradient(1200px 900px at 50% 38%, #3A1F45 0%, #1E1428 45%, #120C19 100%); color: #fff; position: relative; }
.spot { position: absolute; left: 50%; top: 520px; width: 1100px; height: 1500px; transform: translateX(-50%);
  background: radial-gradient(closest-side, rgba(255,61,87,0.20), rgba(255,61,87,0) 70%); }
.cap { position: absolute; top: 96px; left: 0; right: 0; text-align: center; padding: 0 70px; }
.cap h1 { font-size: 82px; line-height: 1.08; font-weight: 700; letter-spacing: -1px; }
.cap h1 em { font-style: normal; color: #FF3D57; }
.cap p { margin-top: 22px; font-size: 38px; color: #FFC93C; font-weight: 500; }
.phone { position: absolute; left: 50%; top: 400px; width: 860px; height: 1620px; transform: translateX(-50%);
  background: #0B0810; border-radius: 96px; padding: 22px; box-shadow: 0 40px 120px rgba(0,0,0,0.6), 0 0 0 3px #3a3046 inset; }
.screen { width: 816px; height: 1576px; border-radius: 76px; overflow: hidden; position: relative; background: #16101F; }
.ui { width: 360px; transform: scale(2.2667); transform-origin: 0 0; position: absolute; top: 0; left: 0; }
.status { height: 30px; display: flex; justify-content: space-between; align-items: center; padding: 6px 22px 0; font-size: 10px; color: #ddd; font-weight: 500; }
.punch { position: absolute; top: 8px; left: 50%; width: 11px; height: 11px; margin-left: -5px; border-radius: 50%; background: #000; }
.bar { height: 52px; display: flex; align-items: center; gap: 14px; padding: 0 14px; font-size: 18px; font-weight: 600; }
.wrap { padding: 4px 20px; display: flex; flex-direction: column; gap: 12px; }
.panel { background: #221A30; border-radius: 18px; padding: 14px; }
.hi { background: #2A1F3D; }
.muted { color: #B8AFC9; }
.gold { color: #FFC93C; }
.brand { color: #FF3D57; }
.judge { display: flex; flex-direction: column; align-items: center; }
.bubble { margin-top: 10px; background: #221A30; border-radius: 16px; padding: 10px 14px; font-size: 13px; line-height: 1.45; text-align: center; }
.btn { border-radius: 24px; height: 44px; display: flex; align-items: center; justify-content: center; gap: 8px; font-weight: 600; font-size: 14px; }
.primary { background: #FF3D57; color: #fff; }
.outline { border: 1px solid #4A3E5E; color: #FF3D57; }
.wa { background: #25D366; color: #fff; }
.label { font-size: 11px; font-weight: 600; color: #FF3D57; }
.roast { font-size: 14px; line-height: 1.45; margin-top: 4px; }
"""


def page(caption, accent, sub, ui_html):
    title = caption.replace(accent, f"<em>{accent}</em>", 1) if accent else caption
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>{CSS}</style></head><body>
<div class="spot"></div>
<div class="cap"><h1>{title}</h1><p>{sub}</p></div>
<div class="phone"><div class="screen"><div class="punch"></div><div class="ui">
<div class="status"><span>9:41</span><span>▲ ◼ 100%</span></div>
{ui_html}
</div></div></div></body></html>"""


def topbar(title):
    return f'<div class="bar">{icon("back", 22, "#fff")}<span>{title}</span></div>'


def roast_card(name, text, hi=False):
    return f'<div class="panel{" hi" if hi else ""}"><div class="label">{name}</div><div class="roast">“{text}”</div></div>'


# ---------- 1. Verdict ----------
def score_row(label, a, b):
    return (f'<div style="display:flex;justify-content:space-between;font-size:13px;padding:3px 0">'
            f'<span class="muted">{label}</span><span><b class="gold">{a}</b>'
            f'<span class="muted" style="margin:0 10px">·</span><b>{b}</b></span></div>')


verdict = f"""
{topbar("Verdict")}
<div class="wrap">
  <div class="judge">{judge_svg(118, "WIDE", "IMPRESSED")}
  <div class="bubble">Rahul ne Google Maps ko bhi hasa diya! Aaj ki trophy Rahul ki!</div></div>
  <div style="display:flex;align-items:center;justify-content:center;gap:8px;margin-top:2px">{icon("trophy", 30, "#FFC93C")}
    <span style="font-size:26px;font-weight:700" class="gold">Rahul wins!</span></div>
  <div class="panel hi">
    <div style="display:flex;justify-content:space-between;font-size:13px;font-weight:600;padding-bottom:4px">
      <span></span><span><span class="gold">Rahul</span><span class="muted" style="margin:0 10px">vs</span>Priya</span></div>
    {score_row("Wit", 9, 7)}{score_row("Burn", 9, 6)}{score_row("Originality", 8, 7)}{score_row("Comeback", 9, 6)}
    <div style="border-top:1px solid #4A3E5E;margin-top:6px;padding-top:8px;display:flex;justify-content:space-between;font-size:15px;font-weight:700">
      <span>Total</span><span><span class="gold">35</span><span class="muted" style="margin:0 10px">·</span>26</span></div>
  </div>
  <div class="panel"><div class="label" style="color:#FFC93C">★ Best line</div>
    <div class="roast">“Priya '5 minute mein aa rahi hoon' bolti hai, aur Google Maps bhi hasne lagta hai.”</div></div>
</div>"""

# ---------- 2. Home ----------
def mode(ic, color, title, body):
    return (f'<div class="panel" style="display:flex;align-items:center;gap:14px;padding:16px">'
            f'<div style="background:{color};border-radius:14px;padding:10px;display:flex">{icon(ic, 28, "#fff")}</div>'
            f'<div><div style="font-size:16px;font-weight:700">{title}</div><div class="muted" style="font-size:12.5px;margin-top:2px">{body}</div></div></div>')


home = f"""
<div style="display:flex;justify-content:space-between;align-items:flex-start;padding:14px 20px 0">
  <div><div style="font-size:28px;font-weight:800" class="brand">Roast Battle</div>
  <div class="muted" style="font-size:13.5px">Roast your friends. Let the AI judge.</div></div>
  <div style="padding-top:8px">{icon("settings", 22, "#B8AFC9")}</div></div>
<div class="wrap" style="padding-top:10px">
  <div class="judge">{judge_svg(124, "REST")}</div>
  {mode("send", "#FF3D57", "Challenge a friend", "Roast first, send a link, they reply on their phone")}
  {mode("groups", "#FFC93C", "Pass the phone", "Two players, one phone, up to 3 rounds")}
  {mode("robot", "#7C4DFF", "Roast the AI", "Battle Roastbot, solo")}
  <div style="font-size:15px;font-weight:700;margin-top:6px">Your battles</div>
  <div class="panel" style="display:flex;justify-content:space-between;align-items:center">
    <div><div style="font-weight:600;font-size:14px">You vs Rahul</div><div class="muted" style="font-size:11px">Hinglish</div></div>
    <div class="gold" style="font-weight:600;font-size:13px">You won</div></div>
</div>"""

# ---------- 3. Challenge ----------
challenge = f"""
{topbar("Challenge a friend")}
<div class="wrap">
  <div class="judge" style="margin-top:2px">{judge_svg(150, "WIDE")}<div class="bubble" style="font-size:15px;font-weight:600">Challenge ready!</div></div>
  <div class="panel" style="text-align:center;padding:20px">
    <div style="font-size:13px;font-weight:500">Challenge code</div>
    <div class="gold" style="font-size:40px;font-weight:800;letter-spacing:7px">K7QX2M</div></div>
  <div class="btn wa">{icon("share", 18, "#fff")}Send on WhatsApp</div>
  <div class="panel" style="background:#0B141A;border-radius:14px;padding:12px">
    <div style="background:#005C4B;border-radius:10px 10px 2px 10px;padding:10px 12px;font-size:12.5px;line-height:1.45;margin-left:28px">
      🔥 Arjun challenged you to a Roast Battle! Roast back and let the AI judge:
      <span style="color:#53BDEB">roast-battle-b439e.web.app/b/K7QX2M</span>
      <div style="text-align:right;font-size:10px;color:#9fc3ba;margin-top:2px">9:41 ✓✓</div></div></div>
</div>"""

# ---------- 4. Voice (pass the phone) ----------
voice = f"""
{topbar("Pass the phone")}
<div class="wrap">
  <div style="text-align:center;font-size:13px" class="muted">Round 2 of 3</div>
  {roast_card("Priya", "Rahul ka gym membership itna purana hai ki ab woh antique ban gaya hai.")}
  <div style="font-size:18px;font-weight:700;margin-top:4px">Rahul, your roast</div>
  <div style="display:flex;flex-direction:column;align-items:center;gap:12px;padding:10px 0 4px">
    <div style="position:relative;width:130px;height:130px;display:flex;align-items:center;justify-content:center">
      <div style="position:absolute;inset:0;border-radius:50%;background:rgba(229,57,53,0.18)"></div>
      <div style="position:absolute;inset:16px;border-radius:50%;background:rgba(229,57,53,0.28)"></div>
      <div style="width:92px;height:92px;border-radius:50%;background:#E53935;display:flex;align-items:center;justify-content:center;position:relative">{icon("stop", 40, "#fff")}</div></div>
    <div style="display:flex;gap:3px;align-items:center;height:30px">
      {"".join(f'<div style="width:4px;border-radius:2px;background:#FF3D57;height:{h}px"></div>' for h in [8,14,22,12,28,18,9,24,30,16,10,20,26,12,8,18,22,10])}</div>
    <div style="font-size:14px;font-weight:600">Recording… tap to stop</div>
    <div class="btn outline" style="padding:0 18px;height:38px;font-size:13px">{icon("keyboard", 18, "#FF3D57")}Type instead</div>
  </div>
  <div class="panel hi" style="font-size:12.5px;line-height:1.45" class="muted">
    <span class="muted">Speak in any of 12 languages. Judge Tadka turns it into text you can check before sending.</span></div>
</div>"""

# ---------- 5. Roast the AI ----------
ai = f"""
{topbar("Roast the AI")}
<div class="wrap">
  <div style="display:flex;align-items:center;gap:12px">
    <div style="background:#7C4DFF;border-radius:14px;padding:8px;display:flex">{icon("robot", 30, "#fff")}</div>
    <div><div style="font-weight:700;font-size:16px">Roastbot</div><div class="muted" style="font-size:12px">Round 2 of 3 · Hinglish</div></div></div>
  <div class="panel hi" style="border-top-left-radius:4px"><div class="label" style="color:#B39DFF">Roastbot</div>
    <div class="roast">“Arjun, tumhari cricket predictions sun ke toss wala coin bhi khud ko lucky mehsoos karta hai.”</div></div>
  <div class="panel" style="border-top-right-radius:4px;margin-left:30px"><div class="label">Arjun</div>
    <div class="roast">“Roastbot, tum itne smart ho ki CAPTCHA bhi tumhe dekh ke bolta hai: pakka robot.”</div></div>
  <div class="panel hi" style="border-top-left-radius:4px"><div class="label" style="color:#B39DFF">Roastbot</div>
    <div class="roast">“Bold words from a man whose alarm has snooze ka season pass.”</div></div>
  <div class="judge" style="flex-direction:row;gap:12px;align-items:center">{judge_svg(84, "OPEN", "IMPRESSED", gavel=False)}
    <div class="bubble" style="margin:0;text-align:left;flex:1">Ooh, Roastbot ne garmi badha di! Arjun, your turn.</div></div>
  <div style="display:flex;gap:10px;align-items:center;margin-top:2px">
    <div class="panel" style="flex:1;padding:12px 14px;font-size:13px" class="muted"><span class="muted">Roast Roastbot back…</span></div>
    <div style="width:48px;height:48px;border-radius:50%;background:#FF3D57;display:flex;align-items:center;justify-content:center">{icon("mic", 24, "#fff")}</div></div>
</div>"""

# ---------- 6. Languages ----------
langs = ["Hinglish", "English", "हिन्दी", "বাংলা", "தமிழ்", "తెలుగు", "मराठी", "Deutsch", "Français", "Italiano", "한국어", "Español"]
chips = "".join(
    f'<div style="border-radius:14px;padding:10px 0;text-align:center;font-size:14px;font-weight:600;'
    f'{"background:#FF3D57;color:#fff" if l == "বাংলা" else "background:#221A30"}">{l}</div>'
    for l in langs)
languages = f"""
{topbar("Battle language")}
<div class="wrap">
  <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:8px">{chips}</div>
  <div style="font-size:15px;font-weight:700;margin-top:6px">Sneha vs Ananya</div>
  {roast_card("Sneha", "তোর রান্না দেখে Swiggy-ও বলে, ‘দিদি, আমাদেরই ডাকো।’")}
  {roast_card("Ananya", "তুই এত দেরিতে আসিস, তোর ঘড়িও এখন অফিস টাইমে চলে না।", hi=True)}
  <div class="judge" style="flex-direction:row;gap:12px;align-items:center;justify-content:center">{judge_svg(96, "TEETH", "IMPRESSED", gavel=False)}
    <div class="bubble" style="margin:0;text-align:left;flex:1">দারুণ! দুজনেই জমিয়ে দিয়েছ, কিন্তু আজ জিতল অনন্যা!</div></div>
</div>"""

SHOTS = [
    ("01-verdict", "AI judges your roasts", "AI", "Judge Tadka scores every burn", verdict),
    ("02-modes", "Roast your friends", "Roast", "3 ways to battle", home),
    ("03-whatsapp", "Challenge friends on WhatsApp", "WhatsApp", "Send a link, they roast back", challenge),
    ("04-voice", "Speak your roast", "Speak", "Or type it. Pass the phone, up to 3 rounds", voice),
    ("05-roastbot", "Out-roast the AI", "AI", "Battle Roastbot solo", ai),
    ("06-languages", "Roast in 12 languages", "12 languages", "Hinglish, বাংলা, தமிழ், 한국어 and more", languages),
]

if __name__ == "__main__":
    from playwright.sync_api import sync_playwright

    html_dir = Path("/tmp/rb_shots"); html_dir.mkdir(exist_ok=True)
    with sync_playwright() as p:
        b = p.chromium.launch()
        pg = b.new_page(viewport={"width": 1080, "height": 1920}, device_scale_factor=1)
        for name, cap, accent, sub, ui in SHOTS:
            f = html_dir / f"{name}.html"
            f.write_text(page(cap, accent, sub, ui), encoding="utf-8")
            pg.goto(f"file://{f}")
            pg.wait_for_timeout(300)
            pg.screenshot(path=str(OUT / f"{name}.png"))
            print("wrote", name)
        b.close()
