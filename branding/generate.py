"""Build original ZenPulse artwork and Android drawable sources."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = Path(__file__).resolve().parents[1]
BRAND = ROOT / "branding"
MAIN = ROOT / "app/src/main/res"
FLAVOR = ROOT / "app/src/mainline/res"
MINT = "#43E6BA"
MIDNIGHT = "#080E15"
INK = "#142129"
WHITE = "#F4F8F8"
TEAL = "#006B57"
RING = "M50 14 A36 36 0 1 0 50 86 A36 36 0 1 0 50 14"
PULSE = [(16,50),(34,50),(42,34),(51,65),(58,46),(65,50),(84,50)]
PULSE_PATH = "M" + " L".join(f"{x} {y}" for x,y in PULSE)
SVG = "http://www.w3.org/2000/svg"
ANDROID = "http://schemas.android.com/apk/res/android"
FONT = BRAND / "typography/Manrope.ttf"


def save(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(value + "\n", encoding="utf-8")


def svg(width, height, content):
    return f'<svg xmlns="{SVG}" width="{width}" height="{height}" viewBox="0 0 {width} {height}">{content}</svg>'


def mark(color, transform=""):
    return (f'<g transform="{transform}" fill="none" stroke="{color}" stroke-linecap="round" '
            f'stroke-linejoin="round"><path stroke-width="5.5" d="{RING}"/>'
            f'<path stroke-width="5" d="{PULSE_PATH}"/></g>')


def text_paths(font, text, x, baseline, size, fill):
    glyphs = font.getGlyphSet()
    cmap = font.getBestCmap()
    scale = size / font["head"].unitsPerEm
    paths = []
    for letter in text:
        glyph = glyphs[cmap[ord(letter)]]
        pen = SVGPathPen(glyphs)
        glyph.draw(pen)
        if pen.getCommands():
            paths.append(f'<path fill="{fill}" transform="translate({x:.3f} {baseline}) scale({scale} {-scale})" d="{pen.getCommands()}"/>')
        x += glyph.width * scale
    return "".join(paths), x


def lockup(font, ink, accent, stacked=False, background=None):
    width,height = (420,260) if stacked else (460,140)
    base = f'<rect width="{width}" height="{height}" rx="22" fill="{background}"/>' if background else ""
    x, baseline = (80,221) if stacked else (133,91)
    zen, end = text_paths(font, "Zen", x, baseline, 65, ink)
    pulse, _ = text_paths(font, "Pulse", end, baseline, 65, accent)
    icon = mark(accent, "translate(148 12) scale(1.24)" if stacked else "translate(17 19)")
    return svg(width, height, base + icon + zen + pulse)


def raster_mark(draw, cx, cy, unit, color):
    radius = 36 * unit / 100
    sw = round(5.5 * unit / 100)
    draw.ellipse((cx-radius-sw/2,cy-radius-sw/2,cx+radius+sw/2,cy+radius+sw/2),outline=color,width=sw)
    points = [(cx + (x-50)*unit/100, cy + (y-50)*unit/100) for x,y in PULSE]
    thick = round(5 * unit / 100)
    draw.line(points, fill=color, width=thick, joint="curve")
    for x,y in points:
        draw.ellipse((x-thick/2,y-thick/2,x+thick/2,y+thick/2),fill=color)


def tile(size, shape, background=MIDNIGHT):
    scale = 4
    n = size * scale
    result = Image.new("RGBA", (n,n))
    draw = ImageDraw.Draw(result)
    if shape == "round":
        draw.ellipse((0,0,n-1,n-1),fill=background)
    elif shape == "square":
        draw.rounded_rectangle((0,0,n-1,n-1),radius=n*.24,fill=background)
    raster_mark(draw, n/2,n/2,n*(.69 if shape else .94),MINT)
    return result.resize((size,size),Image.Resampling.LANCZOS)


def drawable(name, viewport, scale, color, directory, dp=None):
    dp = dp or viewport
    offset = viewport / 2 - 50 * scale
    save(directory / f"{name}.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="{ANDROID}" android:width="{dp}dp" android:height="{dp}dp"
    android:viewportWidth="{viewport}" android:viewportHeight="{viewport}">
    <group android:scaleX="{scale}" android:scaleY="{scale}" android:translateX="{offset}" android:translateY="{offset}">
        <path android:pathData="{RING}" android:strokeColor="{color}" android:strokeWidth="5.5" android:strokeLineCap="round"/>
        <path android:pathData="{PULSE_PATH}" android:strokeColor="{color}" android:strokeWidth="5" android:strokeLineCap="round" android:strokeLineJoin="round"/>
    </group>
</vector>''')


def concept_sheet():
    img = Image.new("RGB",(900,330),MIDNIGHT)
    draw = ImageDraw.Draw(img)
    face = ImageFont.truetype(str(FONT),24)
    face.set_variation_by_axes([700])
    small = ImageFont.truetype(str(FONT),15)
    centers = [150,450,750]
    for x,title in zip(centers,("Continuum","Orbit","Stillpoint")):
        draw.rounded_rectangle((x-129,26,x+129,275),radius=22,fill="#111E27")
        draw.text((x,224),title,font=face,fill=WHITE,anchor="mm")
    raster_mark(draw,150,121,166,MINT)
    draw.arc((384,55,516,187),48,315,fill=MINT,width=8)
    draw.line([(501,95),(501,126),(478,126),(465,104),(447,147),(430,119),(408,119)],
              fill=MINT,width=8,joint="curve")
    draw.ellipse((689,60,811,182),outline=MINT,width=8)
    path = [(711,121),(722,120),(734,115),(745,112),(754,119),(763,130),(774,126),(785,119),(789,120)]
    draw.line(path,fill=MINT,width=8,joint="curve")
    draw.text((150,250),"Selected for launcher and UI",font=small,fill=MINT,anchor="mm")
    draw.text((450,250),"Open ring and stepped signal",font=small,fill="#A6B9BF",anchor="mm")
    draw.text((750,250),"Closed ring and soft waveform",font=small,fill="#A6B9BF",anchor="mm")
    img.save(BRAND / "previews/logo-concepts.png",optimize=True)


def main():
    concept_sheet()
    font = instantiateVariableFont(TTFont(FONT), {"wght": 700}, inplace=False)
    for suffix, ink, accent, bg in (
        ("primary", INK, TEAL, None), ("horizontal", INK, TEAL, None),
        ("light", INK, TEAL, "#F7FAFA"), ("dark", WHITE, MINT, MIDNIGHT),
        ("black", "#000000", "#000000", None), ("white", "#FFFFFF", "#FFFFFF", None),
    ):
        save(BRAND / "logo" / f"zenpulse-{suffix}.svg", lockup(font, ink, accent, background=bg))
    save(BRAND / "logo/zenpulse-stacked.svg", lockup(font, INK, TEAL, stacked=True))
    save(BRAND / "logo/zenpulse-symbol.svg", svg(100,100,mark(MINT)))
    save(BRAND / "logo/concept-01-continuum.svg", svg(100,100,mark(MINT)))
    save(BRAND / "logo/concept-02-orbit.svg", svg(100,100,
        '<path d="M77 24 A37 37 0 1 0 75 79 M82 34 L82 53 L68 53 L60 40 L49 64 L39 48 L25 48" fill="none" stroke="#43E6BA" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>'))
    save(BRAND / "logo/concept-03-stillpoint.svg", svg(100,100,
        '<path d="M50 14 A36 36 0 1 0 50 86 A36 36 0 1 0 50 14 M27 50 Q38 50 43 43 T52 57 T64 49 T73 50" fill="none" stroke="#43E6BA" stroke-width="5" stroke-linecap="round"/>'))
    tile(1024,"square").save(BRAND / "icons/zenpulse-1024.png", optimize=True)
    tile(1024,None).save(BRAND / "logo/zenpulse-symbol.png", optimize=True)
    logo_font = ImageFont.truetype(str(FONT), 173)
    logo_font.set_variation_by_axes([700])
    for name, ink, accent in (("light",INK,TEAL),("dark",WHITE,MINT)):
        img = Image.new("RGBA",(1216,370))
        draw=ImageDraw.Draw(img)
        raster_mark(draw,175,185,264,accent)
        draw.text((350,238),"Zen",font=logo_font,fill=ink,anchor="ls")
        draw.text((350+draw.textlength("Zen",font=logo_font),238),"Pulse",font=logo_font,fill=accent,anchor="ls")
        img.save(BRAND / "logo" / f"zenpulse-{name}-transparent.png", optimize=True)
    for density, size in (("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)):
        for name, shape in (("ic_launcher","square"),("ic_launcher_round","round")):
            path = FLAVOR / f"mipmap-{density}" / f"{name}.png"
            path.parent.mkdir(parents=True, exist_ok=True)
            tile(size,shape).save(path, optimize=True)
    adaptive = f'''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="{ANDROID}">
    <background android:drawable="@color/zenpulse_midnight"/>
    <foreground android:drawable="@drawable/zenpulse_launcher_foreground"/>
    <monochrome android:drawable="@drawable/zenpulse_launcher_monochrome"/>
</adaptive-icon>'''
    for name in ("ic_launcher","ic_launcher_round"):
        save(FLAVOR / f"mipmap-anydpi-v26/{name}.xml", adaptive)
    drawable("zenpulse_launcher_foreground",108,.77,"@color/zenpulse_mint",FLAVOR / "drawable")
    drawable("zenpulse_launcher_monochrome",108,.77,"#FFFFFF",FLAVOR / "drawable")
    drawable("zenpulse_mark",100,1,"?attr/colorPrimary",MAIN / "drawable",48)
    drawable("splash_icon",288,2.36,"@color/zenpulse_mint",FLAVOR/"drawable")
    drawable("ic_notification",24,.26,"#FFFFFF",FLAVOR/"drawable")
    drawable("ic_notification_disconnected",24,.26,"#FFFFFF",FLAVOR/"drawable")
    fonts = MAIN / "font"
    fonts.mkdir(parents=True, exist_ok=True)
    for label, weight in (("regular",400),("semibold",600),("bold",700)):
        instance = instantiateVariableFont(TTFont(FONT),{"wght":weight},inplace=True,updateFontNames=True)
        instance.save(fonts / f"zenpulse_manrope_{label}.ttf")


if __name__ == "__main__":
    main()
