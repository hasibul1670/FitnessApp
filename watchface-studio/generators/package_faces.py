"""Compile ZenPulse artwork and value fields into Band 11 Vela watch faces."""

import argparse
import hashlib
from io import BytesIO
import json
from pathlib import Path
import sys

from PIL import Image, ImageDraw

from render import ASSETS, SIZE, STUDIO, font, render


GLYPHS = "0123456789:%.-"
SOURCES = {
    "steps": ("healthStepCount", 0, 99999, "%d", False),
    "calories": ("healthCalorie", 0, 9999, "%d", False),
    "heart": ("healthHeartRate", 20, 300, "%d", False),
    "oxygen": ("healthOxygenSpO2", 1, 100, "%d%%", False),
    "battery": ("systemStatusBattery", 0, 100, "%d%%", False),
    "distance": ("healthStepKiloMeter", 0, 100, "%.1f", True),
}
MAX_SAMPLES = dict(steps="99999", calories="9999", heart="300",
                   oxygen="100%", battery="100%", distance="100.0")

LUA = """local lvgl = require("lvgl")
local dataman = require("dataman")
local path = rawget(_G, "SCRIPT_PATH") or ""
local root = lvgl.Object(nil, {
    w = lvgl.HOR_RES(), h = lvgl.VER_RES(),
    bg_color = 0x000000, bg_opa = lvgl.OPA(100),
    border_width = 0, pad_all = 0,
})
root:clear_flag(lvgl.FLAG.SCROLLABLE)
root:Image { src = path .. "face_01.png", x = 0, y = 0 }

local glyphs = "0123456789:%.-"
local fields = __FIELDS__
local clockFormats = { time = "%H:%M", hour = "%H", minute = "%M" }

local function draw(field, value)
    local offset = field.x - math.floor(#value * field.advance * field.anchor)
    for index, image in ipairs(field.images) do
        local digit = glyphs:find(value:sub(index, index), 1, true)
        if index <= #value and digit then
            image:set {
                src = path .. string.format("g%02d_%02d.png", field.style, digit),
                x = offset + (index - 1) * field.advance, y = field.y,
            }
            image:clear_flag(lvgl.FLAG.HIDDEN)
        else
            image:add_flag(lvgl.FLAG.HIDDEN)
        end
    end
end

local function subscribe(field)
    pcall(function()
        dataman.subscribe(field.channel, root, function(_, raw)
            if type(raw) ~= "number" then return end
            local value = raw / 256
            if not field.fractional then value = math.floor(value) end
            if value >= field.minimum and value <= field.maximum then
                draw(field, string.format(field.format, value))
            else
                draw(field, "-")
            end
        end)
    end)
end

local function updateClock()
    local now = os.time()
    for _, field in ipairs(fields) do
        if clockFormats[field.source] then
            draw(field, os.date(clockFormats[field.source], now))
        end
    end
end

for _, field in ipairs(fields) do
    field.images = {}
    for i = 1, field.capacity do
        local image = root:Image { src = path .. string.format("g%02d_01.png", field.style) }
        image:add_flag(lvgl.FLAG.HIDDEN)
        field.images[i] = image
    end
    if field.channel then
        draw(field, "-")
        subscribe(field)
    end
end

updateClock()
pcall(function()
    dataman.subscribe("timeMinuteLow", root, function() updateClock() end)
end)
pageOnResume = updateClock
"""


def png(image):
    output = BytesIO()
    image.quantize(colors=64).save(output, "PNG", optimize=True)
    return output.getvalue()


def build_files(design):
    _, _, background, foreground, accent, layout, metrics = design
    layers = []
    artwork = render("000000" if background == "black" else background, foreground, accent,
                     layout, metrics.split(","), values=MAX_SAMPLES,
                     fields=layers).resize(SIZE, Image.Resampling.LANCZOS)
    files = {"lua/face_01.png": png(artwork.convert("RGB"))}
    definitions = []
    styles = {}
    new_layout = layout.startswith("sport")
    glyphs = GLYPHS + ("APM" if new_layout else "")
    for source, (x, y), size, color, weight, anchor in layers:
        style = (size, color, weight)
        typeface = font(size * 2, weight)
        ascent, descent = typeface.getmetrics()
        advance = round(typeface.getlength("0") / 2)
        height = (ascent + descent + 1) // 2
        baseline = (typeface.getbbox("0", anchor=anchor)[1] - typeface.getbbox("0", anchor="ls")[1]) / 2
        if style not in styles:
            styles[style] = len(styles) + 1
            for index, char in enumerate(glyphs, 1):
                glyph = Image.new("RGBA", (advance * 2, height * 2))
                ImageDraw.Draw(glyph).text((0, ascent), char, font=typeface,
                                           anchor="ls", fill=color + (255,))
                files[f"lua/g{styles[style]:02d}_{index:02d}.png"] = png(
                    glyph.resize((advance, height), Image.Resampling.LANCZOS))
        capacity = len(MAX_SAMPLES.get(source, "00:00" if source == "time" else "00"))
        settings = [f'source="{source}"', f"style={styles[style]}", f"x={x}",
                    f"y={round(y + baseline - ascent / 2)}", f"advance={advance}",
                    f"anchor={dict(l=0, m=0.5, r=1)[anchor[0]]}", f"capacity={capacity}"]
        if source in SOURCES:
            channel, minimum, maximum, fmt, fractional = SOURCES[source]
            settings += [f'channel="{channel}"', f"minimum={minimum}", f"maximum={maximum}",
                         f'format="{fmt}"', f"fractional={str(fractional).lower()}"]
        definitions.append("    {" + ", ".join(settings) + "},")
    script = LUA
    if new_layout:
        script = script.replace(GLYPHS, glyphs).replace('time = "%H:%M", hour = "%H", minute = "%M"',
            'time = "%I:%M", hour = "%I", minute = "%M"').replace(
            'if clockFormats[field.source] then',
            'if field.source == "period" then\n'
            '            draw(field, tonumber(os.date("%H", now)) < 12 and "AM" or "PM")\n'
            '        elseif clockFormats[field.source] then')
    files["lua/main.lua"] = script.replace("__FIELDS__", "{\n" + "\n".join(definitions) + "\n}").encode()
    return sorted(files.items())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("packer", type=Path, nargs="?", help="Directory containing AIR-pixel's facebin.py")
    parser.add_argument("--black-artwork-only", action="store_true",
                        help="Render the Studio editor's AMOLED background assets")
    args = parser.parse_args()
    designs = [line.split("|") for line in (STUDIO / "designs/collections.txt")
               .read_text(encoding="utf-8-sig").splitlines()]
    if args.black_artwork_only:
        output_dir = ASSETS / "amoled"
        output_dir.mkdir(exist_ok=True)
        for face_id, _, _, _, _, layout, metrics in designs:
            artwork = render("000000", "ffffff", "ffffff", layout, metrics.split(","),
                             values=MAX_SAMPLES, fields=[], fill_panels=False)
            artwork = artwork.resize(SIZE, Image.Resampling.LANCZOS).convert("RGB")
            (output_dir / f"{face_id.lower()}.png").write_bytes(png(artwork))
        return

    if args.packer is None:
        parser.error("packer is required to build watch face packages")
    sys.path.insert(0, str(args.packer.resolve()))
    from facebin import pack_face, rgba_to_bgra, unpack_face

    catalog_path = ASSETS / "catalog.json"
    catalog = json.loads(catalog_path.read_text(encoding="utf-8"))
    output_dir = ASSETS / "packages"
    output_dir.mkdir(exist_ok=True)
    for index, (face, design) in enumerate(zip(catalog, designs, strict=True), 1):
        assert face["id"] == design[0].lower()
        preview = Image.open(ASSETS / face["preview"]).convert("RGBA").resize(SIZE, Image.Resampling.LANCZOS)
        files = build_files(design)
        device_id = str(9317034200 + index)
        package = pack_face(files, rgba_to_bgra(preview.tobytes()),
                            title=face["name"], face_id=device_id)
        unpacked = unpack_face(package)
        assert unpacked["face_id"] == device_id and unpacked["files"] == files
        output = output_dir / f'{face["id"]}.face'
        output.write_bytes(package)
        face.update(status="installable", package=output.relative_to(ASSETS).as_posix(),
                    packageSha256=hashlib.sha256(package).hexdigest(), deviceId=device_id)
        print(f'{face["name"]}: {len(package):,} bytes')
    catalog_path.write_text(json.dumps(catalog, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
