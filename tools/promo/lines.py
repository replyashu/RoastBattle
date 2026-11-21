import subprocess, numpy as np, soundfile as sf, json
from kokoro_onnx import Kokoro
k = Kokoro("kokoro-v1.0.onnx", "voices-v1.0.bin")
LINES = {
  "hook":    ("bm_george", "Order! Order! Let's see whose roast is the hottest!", 1.0, "en-gb"),
  "priya":   ("af_heart",  "Leo's gym membership is so old, it's now a collectible antique!", 1.05, "en-us"),
  "rahul":   ("am_michael","Maya says she's five minutes away... and even Google Maps starts laughing!", 1.05, "en-us"),
  "verdict": ("bm_george", "Leo made even Google Maps laugh! Today's trophy goes to Leo!", 1.0, "en-gb"),
  "cta":     ("bm_george", "Roast Battle. Download it now!", 1.0, "en-gb"),
}
meta = {}
for name, (voice, text, speed, lang) in LINES.items():
    y, sr = k.create(text, voice=voice, speed=speed, lang=lang)
    a = np.abs(y); idx = np.where(a > 0.01)[0]
    y = y[max(idx[0]-240,0): idx[-1]+2400]
    (np.clip(y, -1, 1) * 32000).astype("<i2").tofile(f"raw_{name}.pcm")
    subprocess.run(["java","-cp","kt/out:/opt/kotlinc-dist/kotlinc/lib/kotlin-stdlib.jar","ToolKt",
                    f"raw_{name}.pcm", f"fx_{name}.pcm", f"mouth_{name}.txt", "ORIGINAL", str(sr)], check=True, capture_output=True)
    fx = np.fromfile(f"fx_{name}.pcm", "<i2")
    sf.write(f"line_{name}.wav", fx, sr)
    meta[name] = {"sr": sr, "dur": len(fx)/sr, "mouths": open(f"mouth_{name}.txt").read().split()}
    print(name, round(len(fx)/sr,2))
json.dump(meta, open("lines.json","w"))
