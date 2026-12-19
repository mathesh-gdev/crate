"""Generate every Windows icon variant from the Crate logo in CI."""

from io import BytesIO
from pathlib import Path

import resvg_py

from PIL import Image

svg = Path("assets/branding/carbon-mint.svg").read_text(encoding="utf-8")
logo = Image.open(BytesIO(resvg_py.svg_to_bytes(svg_string=svg))).convert("RGBA")
resources = Path("crates/rf-app/resources")
resources.mkdir(parents=True, exist_ok=True)
logo.save(resources / "crate.ico", sizes=[(n, n) for n in (16, 24, 32, 48, 64, 256)])

assets = Path("packaging/msix/Assets")
assets.mkdir(parents=True, exist_ok=True)


def square(size):
    return logo.resize((size, size), Image.Resampling.LANCZOS)


for name, size in (("Square44x44Logo", 44), ("Square150x150Logo", 150), ("StoreLogo", 50)):
    square(size).save(assets / f"{name}.png")

for size in (16, 24, 32, 48, 256):
    icon = square(size)
    for suffix in ("", "_altform-unplated"):
        icon.save(assets / f"Square44x44Logo.targetsize-{size}{suffix}.png")

wide = Image.new("RGBA", (310, 150))
wide.alpha_composite(square(120), (95, 15))
wide.save(assets / "Wide310x150Logo.png")
