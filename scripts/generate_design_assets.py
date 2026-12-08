"""Generate original MEL optics and illustrations (Pillow + NumPy). No screenshots used."""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / "docs/design/assets"
RES = ROOT / "app/src/main/res/drawable-nodpi"
ART.mkdir(parents=True, exist_ok=True)
RES.mkdir(parents=True, exist_ok=True)
N = 1024
Y, X = np.mgrid[-1:1:complex(N), -1:1:complex(N)]
R = np.hypot(X, Y)
A = np.arctan2(Y, X)
light = np.clip(0.55 + 0.45 * np.cos(A + 2.2), 0, 1)

def rgba(rgb, alpha):
    return Image.fromarray(np.uint8(np.clip(np.dstack((rgb, alpha)), 0, 255)), "RGBA")

def gaussian(x, y, sx, sy):
    return np.exp(-((X-x)/sx)**2-((Y-y)/sy)**2)

def lens(active=False):
    # Precision-machined metal, concentric bevels and multi-coated optical glass.
    col = np.zeros((N, N, 3))
    bands = [
        (.96, .91, (12, 17, 18), 20), (.91, .885, (45, 54, 56), 70),
        (.885, .84, (17, 22, 23), 42), (.84, .73, (32, 42, 44), 100),
        (.73, .705, (14, 24, 25), 35), (.705, .683, (68, 105, 103), 96),
        (.683, .64, (9, 16, 17), 35), (.64, .56, (14, 29, 32), 42),
        (.56, .53, (5, 14, 14), 30), (.53, .40, (9, 25, 26), 35),
        (.40, .38, (24, 70, 67), 24), (.38, .29, (7, 16, 20), 20),
        (.29, 0, (2, 6, 8), 10),
    ]
    for upper, lower, base, shine in bands:
        mask = (R <= upper) & (R > lower)
        sheen = light * shine * (.65 + .35*np.cos((R-lower)/max(upper-lower,.01)*np.pi))
        rgb = np.array(base)[None,None,:] + sheen[:,:,None]*np.array([.83,.97,1])
        col[mask] = rgb[mask]
    glass = R < .64
    reflections = (gaussian(-.29,-.31,.13,.18)*.92 + gaussian(.30,.32,.16,.12)*.42 +
                   gaussian(-.10,-.11,.06,.045)*1.1 + gaussian(.16,.16,.039,.044)*.22)
    col += (reflections * glass)[:,:,None]*np.array([155, 225, 215])
    if active:
        glow = np.exp(-((R-.68)/.012)**2)
        col += glow[:,:,None]*np.array([95, 240, 199])
        col += (np.exp(-((R-.68)/.075)**2)*light)[:,:,None]*np.array([10, 50, 37])
    alpha = np.clip((.96-R)*N/2, 0, 1)*255
    return rgba(col, alpha)

def rings():
    col = np.zeros((N,N,3))
    for radius, power in [(.95,.85), (.72,.57), (.52,.4)]:
        edge = np.exp(-((R-radius)/.006)**2)
        field = np.exp(-((R-radius+.035)/.055)**2)
        taper = (.20+.8*light**2) * (1 - .7*np.clip(Y,0,1))
        col += ((edge*power*35 + field*power*16)*taper)[:,:,None]*np.array([.20,1,.79])
    col += (gaussian(-.48,-.55,.3,.26)*11)[:,:,None]*np.array([.1,.8,.65])
    return rgba(col, np.full_like(R,255))

def save(name, im, runtime=600, transparent=True):
    im.save(ART / f"{name}.png", optimize=True)
    thumb = im.copy()
    thumb.thumbnail((runtime,runtime))
    thumb.save(RES / f"{name}.webp", quality=93, method=6)

off, on = lens(), lens(True)
save("mel_lens_off", off, 720)
save("mel_lens_on", on, 720)
save("mel_optical_rings", rings(), 900)
mark = Image.new("RGBA", (1024,1024))
d = ImageDraw.Draw(mark)
d.rounded_rectangle((35,35,989,989),radius=255,fill=(12,17,18,255),outline=(68,82,83,255),width=8)
mark.alpha_composite(on.resize((760,760), Image.Resampling.LANCZOS),(132,132))
save("mel_mark", mark, 512)
# Two handset silhouettes and a wireless glyph, drawn at high resolution.
pair = Image.new("RGBA",(1200,740)); d=ImageDraw.Draw(pair)
for x in (68,812):
    d.rounded_rectangle((x,90,x+320,650),radius=58,fill=(10,17,20,255),outline=(132,161,162,255),width=6)
    d.rounded_rectangle((x+137,112,x+183,123),radius=5,fill=(91,118,121,255))
    d.rounded_rectangle((x+115,616,x+205,624),radius=4,fill=(91,118,121,255))
pair.alpha_composite(on.resize((245,245),Image.Resampling.LANCZOS),(105,247))
mint=(142,242,212,255)
d=ImageDraw.Draw(pair)
for r in (130,85,40):
    d.arc((600-r,377-r,600+r,377+r),220,320,fill=mint,width=15)
d.ellipse((590,375,610,395),fill=mint)
for x,y,dx,dy in [(869,255,1,1),(1058,255,-1,1),(869,455,1,-1),(1058,455,-1,-1)]:
    d.line([(x,y+dy*36),(x,y),(x+dx*36,y)],fill=mint,width=7,joint="curve")
d.polygon([(884,417),(940,344),(985,397),(1020,361),(1050,417)],fill=(65,140,126,255))
d.ellipse((1000,302,1030,332),fill=mint)
save("mel_pairing",pair,900)
# App icon and adaptive foreground preserve safe area.
mark.resize((512,512)).save(ROOT/"app/src/main/res/drawable/app_icon.png")
foreground=Image.new("RGBA",(432,432))
foreground.alpha_composite(mark.resize((265,265),Image.Resampling.LANCZOS),(83,83))
foreground.save(RES/"mel_adaptive_foreground.png")
