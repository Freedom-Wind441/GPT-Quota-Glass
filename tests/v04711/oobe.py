"""Verify full-viewport sampling and replay the production orb gesture against host stand-ins."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import os
import subprocess
import tempfile

src = Path(__file__).resolve().parents[2] / "src/com/shwan/quotaglass"
picker = (src / "PlatformPicker.java").read_text(encoding="utf-8")
host = (src / "BackdropContent.java").read_text(encoding="utf-8")
activity = source_text(src / "MainActivity.java")
assert "backdrop.setSceneBackground(glow)" in picker, "OOBE glow is still picker-local"
assert "paintSceneBackground(ordinary)" in host and "paintSceneBackground(recording)" in host
assert "View insetTarget = platformIntro ? contentHost : root" in activity

def method(name):
    start = picker.index(name)
    i = picker.index("{", start)
    depth = 1
    while depth:
        i += 1
        depth += (picker[i] == "{") - (picker[i] == "}")
    return picker[start:i + 1]

methods = "\n".join(method(name) for name in (
    "private void showPress(", "private boolean touchBall(", "private void endDrag(",
    "private void resetBall(", "private void returnBall(", "private void scaleBall(", "private float dragPosition("
))
constant = next(line for line in picker.splitlines() if "float PRESS_SCALE =" in line)
with tempfile.TemporaryDirectory() as tmp:
    harness = Path(__file__).with_name("OobeGestureHost.java").read_text(encoding="utf-8")
    path = Path(tmp) / "OobeGestureHost.java"
    path.write_text(harness.replace("/* PRODUCTION */", constant + "\n" + methods), encoding="utf-8")
    drag = src / "core/PlatformSelection.java"
    animator = Path(tmp) / "ValueAnimator.java"
    animator.write_text((Path(__file__).resolve().parents[1] / "v04712/AnimatorStub.txt").read_text(encoding="utf-8"), encoding="utf-8")
    compiler = os.environ.get("ECJ_JAR", str(src.parents[4] / "toolchain/ecj.jar"))
    subprocess.run(["java", "-jar", compiler, "-source", "17", "-target", "17", "-proc:none",
                    "-d", tmp, str(path), str(drag), str(animator),
                    str(src / "DockSpring.java"), str(src / "SpringMotion.java")], check=True)
    subprocess.run(["java", "-cp", tmp, "com.shwan.quotaglass.OobeGestureHost"], check=True)
