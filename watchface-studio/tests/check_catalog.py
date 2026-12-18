"""Check the on-disk catalog and optionally the actual APK assets."""
import hashlib
import io
import json
import struct
import sys
from collections import Counter
from pathlib import Path
from zipfile import ZipFile

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "app/src/main/assets/watchfaces"


def check(read):
    catalog = json.loads(read("catalog.json"))
    assert len(catalog) == len({face["id"] for face in catalog}) == 60
    assert Counter(face["collection"] for face in catalog) == {"dark": 20, "white": 20, "fitness": 20}
    checksums = set()
    package_ids = set()
    for face in catalog:
        assert face["target"] == "xiaomi-smart-band-11-cn"
        assert face["status"] == "installable" and face["package"] == f'packages/{face["id"]}.face'
        package = read(face["package"])
        assert hashlib.sha256(package).hexdigest() == face["packageSha256"]
        assert package[:4] == bytes.fromhex("5aa53412")
        face_id = package[40:56].split(b"\0", 1)[0].decode("ascii")
        assert face_id == face["deviceId"] and face_id.isdigit() and face_id not in package_ids
        package_ids.add(face_id)
        preview_offset = struct.unpack_from("<I", package, 32)[0]
        assert struct.unpack_from("<IHHI", package, preview_offset) == (0, 212, 520, 212 * 520 * 4)
        assert len(package) - preview_offset == 12 + 212 * 520 * 4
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
    assert len(checksums) == 60


if __name__ == "__main__":
    check(lambda name: (ASSETS / name).read_bytes())
    print("Local catalog: 60 previews and 60 unique Band 11 CN packages")
    if len(sys.argv) > 1:
        with ZipFile(sys.argv[1]) as apk:
            check(lambda name: apk.read("assets/watchfaces/" + name))
            assert len([n for n in apk.namelist() if n.startswith("assets/watchfaces/")]) == 121
        print("APK: 60 matching offline previews and Band 11 CN packages")
