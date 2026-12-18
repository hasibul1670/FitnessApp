"""Verify the local ZenPulse source art, density exports and palette."""
import json
from pathlib import Path
from xml.etree import ElementTree
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
BRAND = ROOT / "branding"
ANDROID = ROOT / "app/src/mainline/res"
COLORS = json.loads((BRAND / "colours/palette.json").read_text())


def luminance(value):
    channels = [int(value[i:i+2], 16) / 255 for i in (1, 3, 5)]
    linear = [x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in channels]
    return sum(x * w for x, w in zip(linear, (.2126, .7152, .0722)))


for foreground, background in (
    ("on_dark","dark_surface"), ("muted_dark","dark_surface"), ("mint","dark_surface"),
    ("calories","dark_surface"), ("on_light","light_surface"), ("muted_light","light_surface"),
    ("mint_ink","light_surface"), ("calories_light","light_surface"),
):
    brightness = sorted(luminance(COLORS[key]) for key in (foreground, background))
    ratio = (brightness[1] + .05) / (brightness[0] + .05)
    assert ratio >= 4.5, (foreground, background, ratio)
    print(f"{foreground}/{background} {ratio:.2f}:1")

for name, size in (("mdpi",48), ("hdpi",72), ("xhdpi",96), ("xxhdpi",144), ("xxxhdpi",192)):
    for art in ("ic_launcher","ic_launcher_round"):
        with Image.open(ANDROID / f"mipmap-{name}/{art}.png") as icon:
            assert icon.size == (size,size) and icon.mode == "RGBA"
            assert icon.getpixel((0,0))[3] == 0 and icon.getpixel((size//2,size//2))[3] == 255

for file in (BRAND / "logo").glob("*.svg"):
    assert ElementTree.parse(file).getroot().tag.endswith("svg")
with Image.open(BRAND / "icons/zenpulse-1024.png") as icon:
    assert icon.size == (1024,1024)
namespace = "{http://schemas.android.com/apk/res/android}"
for name, mask in (("zenpulse_launcher_foreground",66), ("splash_icon",192)):
    drawable = ElementTree.parse(ANDROID / f"drawable/{name}.xml")
    group = drawable.getroot().find("group")
    scale = float(group.get(namespace + "scaleX"))
    assert 77.5 * scale <= mask
print("Safe zones, vector sources and launcher densities passed")
