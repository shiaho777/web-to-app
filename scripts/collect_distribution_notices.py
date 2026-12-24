import io
import json
import re
import struct
import sys
import zlib
from collections import defaultdict
from pathlib import Path
from zipfile import ZipFile


NOTICE = re.compile(r"(licen[sc]e|notice|copyright|copying|credits|al2\.0|lgpl2\.1)(?:[._-].*)?", re.I)
GECKO_LICENSE = b"chrome/toolkit/content/global/license.html"


def gecko_notices(data):
    offset = data.rindex(GECKO_LICENSE)
    signature, _, flags, method, _, _, crc, size, length, name, extra = struct.unpack_from(
        "<4s5H3I2H", data, offset - 30
    )
    if signature != b"PK\x03\x04" or flags & 1 or method not in (0, 8) or name != len(GECKO_LICENSE):
        raise ValueError("Unexpected GeckoView omni.ja license entry")
    start = offset + name + extra
    text = data[start:start + size]
    if method == 8:
        text = zlib.decompress(text, -15)
    if len(text) != length or zlib.crc32(text) != crc:
        raise ValueError("Invalid GeckoView license checksum")
    return text


def notices(archive, origin):
    names = set(archive.namelist())
    if "third_party_licenses.json" in names:
        index = json.loads(archive.read("third_party_licenses.json"))
        blob = archive.read("third_party_licenses.txt")
        for component, span in index.items():
            start, length = span["start"], span["length"]
            if start < 0 or length <= 0 or start + length > len(blob):
                raise ValueError(f"Invalid license range for {component} in {origin}")
            yield f"{origin} / {component}", blob[start:start + length]
    elif "third_party_licenses.txt" in names:
        yield origin, archive.read("third_party_licenses.txt")
    for name in sorted(names):
        if name.endswith(".jar"):
            with ZipFile(io.BytesIO(archive.read(name))) as nested:
                yield from notices(nested, f"{origin} / {name}")
        elif name == "assets/omni.ja" and origin.startswith("org.mozilla.geckoview:"):
            yield f"{origin} / about:license (HTML)", gecko_notices(archive.read(name))
        elif not name.endswith(("/", ".class")) and NOTICE.fullmatch(name.split("/")[-1]):
            yield f"{origin} / {name}", archive.read(name)


def collect(artifacts, output):
    texts = defaultdict(set)
    components = set()
    for artifact in artifacts:
        coordinate = artifact["coordinate"]
        if not coordinate:
            raise ValueError(f"Unmapped dependency {artifact['path']}")
        components.add(coordinate)
        with ZipFile(artifact["path"]) as archive:
            for source, data in notices(archive, coordinate):
                text = data.decode("utf-8-sig").replace("\r\n", "\n").strip()
                if text:
                    texts[text].add(source)

    if not texts:
        raise ValueError("No dependency notices found")
    legal = output / "legal"
    legal.mkdir(parents=True, exist_ok=True)
    (legal / "dependencies.txt").write_text("\n".join(sorted(components)) + "\n", encoding="utf-8")
    with (legal / "NOTICE.txt").open("w", encoding="utf-8", newline="\n") as stream:
        for text, sources in sorted(texts.items(), key=lambda item: sorted(item[1])):
            stream.write("=" * 72 + "\n")
            stream.write("\n".join(sorted(sources)) + "\n\n")
            stream.write(text + "\n\n")


if __name__ == "__main__":
    collect(json.loads(Path(sys.argv[1]).read_text(encoding="utf-8")), Path(sys.argv[2]))
