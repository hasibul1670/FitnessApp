"""Check the on-disk catalog and optionally the actual APK assets."""
import hashlib
import io
import json
import sys
from collections import Counter
from pathlib import Path
from zipfile import ZipFile

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "app/src/main/assets/watchfaces"


def check(read):
    catalog = json.loads(read("catalog.json"))
    assert len(catalog) == len({face["id"] for face in catalog}) == 30
    assert Counter(face["collection"] for face in catalog) == {"dark": 10, "white": 10, "fitness": 10}
    checksums = set()
    for face in catalog:
        assert face["target"] == "xiaomi-smart-band-11-cn"
        assert face["package"] is None and face["status"] == "preview-only"
        assert set(face["metrics"]) >= {"time", "steps", "calories", "heart", "oxygen", "battery"}
        expected = f'{face["collection"]}/{face["id"]}.png'
        assert face["preview"] == expected
        data = read(expected)
        assert hashlib.sha256(data).hexdigest() == face["previewSha256"]
        checksums.add(face["previewSha256"])
        with Image.open(io.BytesIO(data)) as preview:
            assert preview.format == "PNG" and preview.size == (424, 1040)
            assert preview.getpixel((0, 0))[3] == 0 and preview.getpixel((212, 520))[3] == 255
            assert preview.resize((212, 520)).size == (212, 520)
            assert preview.resize((106, 260)).size == (106, 260)
    assert len(checksums) == 30


if __name__ == "__main__":
    check(lambda name: (ASSETS / name).read_bytes())
    print("Local catalog: 30 unique CN previews and matching digests")
    if len(sys.argv) > 1:
        with ZipFile(sys.argv[1]) as apk:
            check(lambda name: apk.read("assets/watchfaces/" + name))
            assert len([n for n in apk.namelist() if n.startswith("assets/watchfaces/")]) == 31
        print("APK: 30 matching offline previews and catalog")
