"""Check the OOBE wiring and render the production lens shader with its orb settings."""
from pathlib import Path
import json
import re

import numpy as np
import skia

source = Path(__file__).resolve().parents[2] / "src/com/shwan/quotaglass"
picker = (source / "PlatformPicker.java").read_text(encoding="utf-8")
material = (source / "GlassMaterial.java").read_text(encoding="utf-8")
backdrop = (source / "BackdropContent.java").read_text(encoding="utf-8")

assert "new ImageButton(getContext())" in picker and "TextView" not in picker, "expected logo-only targets"
assert "button.setContentDescription(label)" in picker and "button.setOnClickListener" in picker
assert "GlassMaterial.Role.OOBE_ORB" in picker and "GlassLayout orb" in picker
assert "view instanceof GlassText || view instanceof GlassLayout" in backdrop
assert "src.ordinary(owner)" in material
fragment = material.split("static final String LENS =", 1)[1].split("private final View owner", 1)[0]
code = "".join(json.loads(value) for value in re.findall(r'"(?:[^"\\]|\\.)*"', fragment))
lens = skia.RuntimeEffect.MakeForShader(code)
assert lens
rim = float(re.search(r"rim = r \* (0?\.[0-9]+)f;", material)[1])
amount = float(re.search(r"amount = r \* (0?\.[0-9]+)f;", material)[1])
depth = float(re.search(r"orb\s*\?\s*(0?\.[0-9]+)f : role == Role.NAVIGATION", material)[1])
dispersion = float(re.search(r"orb\s*\?\s*(0?\.[0-9]+)f\s*:\s*role == Role.SELECTION", material)[1])

radius, pad = 49, 42
width = radius * 2 + pad * 2
y, x = np.mgrid[0:width, 0:width]
center = pad + radius
dist = np.hypot(x + .5 - center, y + .5 - center)

def render(image, dispersion_value):
    builder = skia.RuntimeShaderBuilder(lens)
    for name, value in {
        "size": [radius * 2., radius * 2.], "margin": float(pad), "radius": float(radius),
        "width": radius * rim, "amount": radius * amount,
        "depth": depth, "dispersion": dispersion_value,
    }.items():
        builder.setUniform(name, value)
    shader_image = skia.Image.fromarray(image, colorType=skia.ColorType.kRGBA_8888_ColorType)
    builder.setChild("content", shader_image.makeShader(skia.TileMode.kClamp, skia.TileMode.kClamp))
    surface = skia.Surface(width, width)
    surface.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
    return surface.makeImageSnapshot().toarray(colorType=skia.ColorType.kRGBA_8888_ColorType)

texture = np.full((width, width, 4), 255, dtype=np.uint8)
texture[:, :, :3] = ((x * 2 + y * 3) % 200 + 20)[:, :, None]
ring = (dist > radius - 4) & (dist < radius - 1)
inner = dist < radius * (1 - rim) - 1
for scene in (texture, np.roll(texture, 9, axis=1)):
    result = render(scene, dispersion)
    assert np.array_equal(result[inner], scene[inner]), "unrefracted center altered"
    assert np.mean(np.abs(result[ring, :3].astype(int) - scene[ring, :3])) > 12, "weak edge refraction"
    assert np.max(np.ptp(result[ring, :3].astype(int), axis=1)) >= 4, "missing edge dispersion"
    assert (result[:, :, 3] == 255).all(), "lost source opacity"
flat = np.full_like(texture, 160)
flat[:, :, 3] = 255
assert np.max(np.abs(render(flat, dispersion).astype(int) - flat)) <= 1, "uniform background develops color fringes"
print("PASS OOBE logo-only wiring and production lens center, rim and dispersion on Skia CPU")
