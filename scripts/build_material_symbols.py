import argparse
from io import BytesIO
from pathlib import Path
from urllib.parse import quote
from urllib.request import urlopen

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont


REVISION = "10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7"
SOURCE = "MaterialSymbolsRounded[FILL,GRAD,opsz,wght]"
OUTPUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/material_symbols"


def download(extension):
    name = quote(f"{SOURCE}.{extension}")
    url = f"https://raw.githubusercontent.com/google/material-design-icons/{REVISION}/variablefont/{name}"
    with urlopen(url, timeout=60) as response:
        return response.read()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--source-dir", type=Path)
    args = parser.parse_args()
    if args.source_dir is None:
        font_bytes = download("ttf")
        index_bytes = download("codepoints")
    else:
        font_bytes = (args.source_dir / "rounded.ttf").read_bytes()
        index_bytes = (args.source_dir / "rounded.codepoints").read_bytes()

    font = TTFont(BytesIO(font_bytes), recalcTimestamp=False)
    cmap = font.getBestCmap()
    entries = []
    for line in index_bytes.decode("utf-8").splitlines():
        name, value = line.split()
        codepoint = int(value, 16)
        if codepoint in cmap:
            entries.append((name, codepoint))

    font = instantiateVariableFont(font, {"FILL": 0, "GRAD": 0, "opsz": 48, "wght": 500})
    font["name"].setName("Static instance and codepoint subset prepared by WebToApp.", 10, 3, 1, 0x409)
    options = subset.Options()
    options.drop_tables += ["GSUB", "GPOS", "GDEF"]
    options.name_IDs = ["*"]
    options.name_languages = ["*"]
    subsetter = subset.Subsetter(options=options)
    subsetter.populate(unicodes={codepoint for _, codepoint in entries})
    subsetter.subset(font)

    OUTPUT.mkdir(parents=True, exist_ok=True)
    font.save(OUTPUT / "rounded.ttf")
    (OUTPUT / "rounded.codepoints").write_text(
        "".join(f"{name} {codepoint:x}\n" for name, codepoint in sorted(entries)),
        encoding="utf-8",
    )
    print(f"Packaged {len(font.getBestCmap())} glyphs with {len(entries)} names")


if __name__ == "__main__":
    main()
