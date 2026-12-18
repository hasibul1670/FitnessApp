"""Render the offline CN gallery previews and review sheet."""
from functools import lru_cache
import hashlib
import json
from pathlib import Path

from PIL import Image, ImageColor, ImageDraw, ImageFont

STUDIO = Path(__file__).resolve().parents[1]
ROOT = STUDIO.parent
ASSETS = ROOT / "app/src/main/assets/watchfaces"
SIZE = (212, 520)
SCALE = 2
COLLECTIONS = {"D": "dark", "W": "white", "F": "fitness"}
LABELS = dict(steps="STEPS", calories="KCAL", heart="HEART RATE",
              oxygen="SpO2", battery="BATTERY", distance="DISTANCE")


@lru_cache(maxsize=300)
def font(size, bold=False):
    loaded = ImageFont.truetype(str(STUDIO / "fonts/RobotoMono.ttf"), size)
    loaded.set_variation_by_axes([700 if bold else 500])
    return loaded


def render(background, foreground, accent, layout, metrics, time="10:08", values=None, fields=None,
           fill_panels=True):
    converted = [ImageColor.getrgb("#" + value) for value in (background, foreground, accent)]
    bg, fg, ink = converted
    line = tuple(round(a * .74 + b * .26) for a, b in zip(bg, fg))
    image = Image.new("RGB", tuple(v * SCALE for v in SIZE), bg)
    draw = ImageDraw.Draw(image)
    values = values or {}
    text_boxes = []

    def box(*coords):
        return tuple(round(v * SCALE) for v in coords)

    def text(position, value, size, color=fg, weight=False, anchor="mm", width=174, source=None):
        f = font(size * SCALE, weight)
        while draw.textlength(value, font=f) > width * SCALE:
            size -= 1
            assert size >= 9, (value, width)
            f = font(size * SCALE, weight)
        bounds = draw.textbbox(box(*position), value, font=f, anchor=anchor)
        assert 0 <= bounds[0] <= bounds[2] <= SIZE[0] * SCALE, (value, bounds)
        assert 0 <= bounds[1] <= bounds[3] <= SIZE[1] * SCALE, (value, bounds)
        for other in text_boxes:
            assert bounds[0] >= other[2] or bounds[2] <= other[0] or bounds[1] >= other[3] or bounds[3] <= other[1], (value, bounds, other)
        text_boxes.append(bounds)
        if fields is not None and source is not None:
            fields.append((source, position, size, color, weight, anchor))
            return
        draw.text(box(*position), value, fill=color, font=f, anchor=anchor)

    def rule(x, y, right, color=line):
        draw.line(box(x, y, right, y), fill=color, width=SCALE)

    def metric(key, x, y, width=78, centered=True, big=False):
        anchor = "mm" if centered else "lm"
        text((x, y), LABELS[key], 11, ink, True, anchor, width)
        text((x, y+25), values.get(key, "—"), 38 if big else 24, fg, True, anchor, width, key)

    time_y = 137
    if layout.startswith("sport"):
        variant = int(layout.removeprefix("sport"))
        dark = sum(bg) < 384
        panel = tuple(round(a * .91 + b * .09) for a, b in zip(bg, ink))
        clock_size = 27 if dark else 26
        text((93, 84), time, clock_size, fg, True, width=105, source="time")
        text((156, 85), "AM", 15, ink, True, width=24, source="period")

        def frame(x0, y0, x1, y1, filled=False, radius=15):
            draw.rounded_rectangle(box(x0, y0, x1, y1), radius=radius*SCALE,
                                   fill=panel if filled and fill_panels else None, outline=line, width=SCALE)

        def data(key, y, x=106, width=160, size=48, anchor="mm"):
            text((x, y), LABELS[key], 15, ink, True, anchor, width)
            text((x, y+34), values.get(key, "—"), size, fg, True, anchor, width, key)

        if variant in (1, 3, 4, 7, 10):
            if variant in (1, 7):
                frame(23, 111, 189, 221, True, 22 if variant == 1 else 8)
            elif variant == 3:
                rule(32, 115, 180, ink)
                rule(32, 213, 180, ink)
            elif variant == 4:
                draw.arc(box(26, 109, 186, 223), 198, 342, fill=ink, width=3*SCALE)
            else:
                frame(22, 111, 190, 221, False, 29)
            data(metrics[0], 136, size=55)
            for index, key in enumerate(metrics[1:]):
                x, y = (63, 149)[index % 2], 247 + (index // 2) * 93
                if variant in (1, 10):
                    frame(x-39, y-13, x+39, y+58, variant == 10)
                elif variant == 7:
                    rule(x-34, y-13, x+34, ink)
                data(key, y, x, 77, 36)
        elif variant in (2, 5, 8):
            for index, key in enumerate(metrics[:2]):
                y = 130 + index * 101
                if variant == 2:
                    frame(25, y-17, 187, y+63, True)
                elif variant == 5:
                    rule(29, y+62, 183, ink)
                else:
                    frame(23, y-16, 189, y+64, False, 7)
                data(key, y, size=50)
            for index, key in enumerate(metrics[2:]):
                y = 333 + index * 40
                text((28, y), LABELS[key], 14, ink, True, "lm", 92)
                text((183, y), values.get(key, "—"), 26, fg, True, "rm", 83, key)
        else:
            for index, key in enumerate(metrics):
                y = 129 + index * 59
                if variant == 6:
                    frame(23, y-25, 189, y+24, index % 2 == 0, 9)
                else:
                    rule(32, y+26, 180)
                text((30, y), LABELS[key], 14, ink, True, "lm", 85)
                text((182, y), values.get(key, "—"), 30, fg, True, "rm", 91, key)
    elif layout == "stack":
        text((106, 119), time[:2], 82, fg, True, source="hour")
        text((106, 207), time[3:], 82, ink, True, source="minute")
        rule(37, 269, 175)
        for i, key in enumerate(metrics[:4]):
            metric(key, (62,150)[i % 2], 298 + (i // 2) * 61)
        metric(metrics[4], 106, 421)
    elif layout == "focus":
        text((106, time_y), time, 61, fg, True, source="time")
        draw.rounded_rectangle(box(25, 193, 187, 273), radius=16*SCALE, outline=ink, width=SCALE)
        metric(metrics[0], 106, 217, 148, big=True)
        for i, key in enumerate(metrics[1:]):
            metric(key, (63,149)[i % 2], 307 + i // 2 * 76)
    elif layout == "rings":
        for radius, tone in [(81,line),(73,ink),(65,line)]:
            draw.ellipse(box(106-radius,165-radius,106+radius,165+radius), outline=tone, width=2*SCALE)
        text((106,165), time, 43, fg, True, width=117, source="time")
        for i, key in enumerate(metrics[:4]):
            metric(key, (60,152)[i % 2], 287 + (i // 2)*66)
        metric(metrics[4],106,418)
    elif layout == "split":
        text((32, 111), time[:2], 72, fg, True, "lm", 97, "hour")
        text((180, 181), time[3:], 72, ink, True, "rm", 97, "minute")
        rule(30, 150, 182)
        for i, key in enumerate(metrics):
            metric(key, (63,149)[i % 2] if i < 4 or len(metrics) == 6 else 106, 254+i//2*72)
    elif layout == "compact":
        text((106, 166), time, 55, fg, True, source="time")
        for i, key in enumerate(metrics):
            y = 244 + i*36
            text((33,y), LABELS[key], 12, ink, True, "lm", 91)
            text((178,y), values.get(key, "—"), 20, fg, True, "rm", 54, key)
    else:
        text((106, time_y), time, 60, fg, True, source="time")
        rule(29, 185, 183, ink)
        if layout == "stripe":
            for i, key in enumerate(metrics):
                y = 222 + i*47
                text((32,y), LABELS[key], 12, ink, True, "lm", 88)
                text((180,y), values.get(key, "—"), 24, fg, True, "rm", 58, key)
                if i < 4:
                    rule(32,y+22,180)
        elif layout == "panel":
            draw.rounded_rectangle(box(25,204,187,422),radius=20*SCALE,outline=line,width=2*SCALE)
            metric(metrics[0],106,228,143,big=True)
            for i,key in enumerate(metrics[1:]):
                metric(key,(65,147)[i%2],293+i//2*64,74)
        else:
            for i, key in enumerate(metrics):
                x = (65,147)[i%2] if i < 4 else 106
                y = 226 + i//2*72
                if layout == "grid" and i < 4:
                    draw.rounded_rectangle(box(x-39,y-17,x+39,y+45),radius=9*SCALE,outline=line,width=SCALE)
                metric(key,x,y,72)
            if layout == "goals":
                for y in (274, 346):
                    for x in (31,113):
                        draw.rounded_rectangle(box(x,y,x+68,y+4),radius=2*SCALE,outline=ink,width=SCALE)

    mask = Image.new("L", image.size)
    ImageDraw.Draw(mask).rounded_rectangle(box(0,0,211,519),radius=85*SCALE, fill=255)
    image.putalpha(mask)
    return image


def main():
    ASSETS.mkdir(parents=True, exist_ok=True)
    entries = []
    rows = (STUDIO / "designs/collections.txt").read_text(encoding="utf-8-sig").splitlines()
    review = Image.new("RGB", (1460, 8 + ((len(rows) + 9) // 10) * 342), "#252a34")
    labels = ImageDraw.Draw(review)
    for index, row in enumerate(rows):
        face_id, name, background, foreground, accent, layout, fields = row.split("|")
        collection = COLLECTIONS[face_id[0]]
        metrics = fields.split(",")
        params = (("000000" if background == "black" else background),foreground,accent,layout,metrics)
        for time in ("00:00","23:59"):
            for battery in ("0%","100%"):
                render(*params, time=time, values=dict(steps="99999", calories="9999",
                       heart="199", oxygen="96%" if battery == "0%" else "100%", battery=battery, distance="99.9"))
        preview = render(*params)
        relative = f"{collection}/{face_id.lower()}.png"
        path = ASSETS / relative
        path.parent.mkdir(exist_ok=True)
        preview.save(path, optimize=True)
        native = preview.resize(SIZE, Image.Resampling.LANCZOS)
        thumb = native.resize((106, 260), Image.Resampling.LANCZOS)
        x,y = 28 + index % 10 * 143, 25 + index // 10 * 342
        review.paste(thumb, (x,y), thumb)
        labels.text((x+53,y+280),name,font=font(13,True),anchor="mm",fill="#ffffff")
        entries.append(dict(id=face_id.lower(), name=name, collection=collection,
                            preview=relative, previewSha256=hashlib.sha256(path.read_bytes()).hexdigest(),
                            target="xiaomi-smart-band-11-cn", metrics=["time", *metrics],
                            status="preview-only", package=None))
    assert len(entries) == len({item["id"] for item in entries}) == 60
    assert all(sum(item["collection"] == c for item in entries) == 20 for c in COLLECTIONS.values())
    (ASSETS / "catalog.json").write_text(json.dumps(entries,indent=2)+"\n", encoding="utf8")
    review.save(STUDIO / "contact-sheet.png", optimize=True)


if __name__ == "__main__":
    main()
