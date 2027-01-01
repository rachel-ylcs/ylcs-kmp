"""Regenerate the landing-page WOFF2 fonts from a current MkDocs build.

Install fonttools and brotli, then pass the built site directory and the
official Noto Serif SC variable TTF from google/fonts, ofl/notoserifsc.
Place that font's OFL.txt alongside the generated assets when updating it.

    python ylcs-docs/landpage/subset_fonts.py <site-dir> <source.ttf>
"""

from __future__ import annotations

import argparse
import re
from html.parser import HTMLParser
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont


LANDPAGE = Path(__file__).resolve().parent
ASSETS = LANDPAGE / "docs" / "assets"
SKIPPED_TAGS = {"script", "style", "svg", "template"}


class PageText(HTMLParser):
    def __init__(self) -> None:
        super().__init__()
        self.characters: set[str] = set()
        self.skipped_tag: str | None = None

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        if self.skipped_tag is None and tag in SKIPPED_TAGS:
            self.skipped_tag = tag

    def handle_endtag(self, tag: str) -> None:
        if tag == self.skipped_tag:
            self.skipped_tag = None

    def handle_data(self, data: str) -> None:
        if self.skipped_tag is None:
            self.characters.update(character for character in data if character.isprintable())


def page_characters(path: Path) -> set[str]:
    parser = PageText()
    parser.feed(path.read_text(encoding="utf-8"))
    return parser.characters


def changing_labels() -> set[str]:
    # Chapter labels and footer toggles are filled in by JavaScript.
    sources = [ASSETS / "javascripts" / name for name in ("scene.js", "overlay.js", "landpage-page.js", "calendar.js")]
    labels = set()
    for source in sources:
        labels.update(re.findall(r"[^\x00-\x7F\s]", source.read_text(encoding="utf-8")))
    for stylesheet in (ASSETS / "stylesheets").glob("landpage-*.css"):
        for generated_text in re.findall(r"\bcontent:\s*[\"']([^\"']*)[\"']", stylesheet.read_text(encoding="utf-8")):
            labels.update(generated_text)
    return labels


def save_subset(source: Path, target: Path, family: str, characters: set[str]) -> None:
    options = subset.Options()
    options.name_IDs = ["*"]
    with TTFont(source) as font:
        selection = subset.Subsetter(options=options)
        selection.populate(text="".join(sorted(characters)))
        selection.subset(font)
        instantiateVariableFont(font, {"wght": (300, 800)}, inplace=True)

        postscript = family.replace(" ", "")
        names = {1: family, 3: postscript, 4: family, 6: postscript, 16: family, 25: postscript}
        for record in font["name"].names:
            if record.nameID in names:
                record.string = names[record.nameID]

        font.flavor = "woff2"
        font.save(target)
    print(f"{target.name}: {target.stat().st_size / 1024:.1f} KiB")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("site", type=Path, help="Directory rendered by MkDocs")
    parser.add_argument("font", type=Path, help="Original Noto Serif SC variable TTF")
    args = parser.parse_args()

    common = page_characters(args.site / "index.html") | page_characters(args.site / "404.html") | changing_labels()
    common.update(chr(codepoint) for codepoint in range(32, 127))
    output = ASSETS / "fonts"
    output.mkdir(exist_ok=True)
    save_subset(args.font, output / "tea-house-serif.woff2", "Tea House Serif", common)
    for slug in ("guide", "recruitment"):
        extra = page_characters(args.site / slug / "index.html") - common
        save_subset(args.font, output / f"tea-house-serif-{slug}.woff2", f"Tea House Serif {slug.title()}", extra)


if __name__ == "__main__":
    main()
