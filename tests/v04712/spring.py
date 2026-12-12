"""Verify continuous release, retargeting and coordinated page movement."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "src/com/shwan/quotaglass"
for name, phrase in {
    "PlatformPicker": "returnMotion.start(",
    "GlassDock": "selection.start(",
    "GlassSegmentedControl": "animation.start(",
    "MainActivity": "navigationMotion.start(",
}.items():
    code = (src / (name + ".java")).read_text(encoding="utf-8")
    assert phrase in code and "SpringMotion" in code, f"{name} has no physical position handoff"

activity = source_text(src / "MainActivity.java")
start = activity.index("    private void springPages(")
end = activity.index("\n    void slideTo(", start)
page_method = activity[start:end]

with tempfile.TemporaryDirectory() as directory:
    temp = Path(directory)
    animator = temp / "ValueAnimator.java"
    animator.write_text((Path(__file__).parent / "AnimatorStub.txt").read_text(encoding="utf-8"), encoding="utf-8")
    page_harness = temp / "PagePairHost.java"
    template = Path(__file__).with_name("PagePairHost.java").read_text(encoding="utf-8")
    page_harness.write_text(template.replace("/* PRODUCTION */", page_method), encoding="utf-8")
    compiler = os.environ.get("ECJ_JAR", str(root.parent / "toolchain/ecj.jar"))
    subprocess.run(["java", "-jar", compiler, "-source", "8", "-target", "8",
                    "-proc:none", "-d", directory, str(animator),
                    str(src / "DockSpring.java"), str(src / "SpringMotion.java"), str(page_harness),
                    str(Path(__file__).parent / "SpringHandoffTest.java")], check=True)
    subprocess.run(["java", "-cp", directory, "com.shwan.quotaglass.SpringHandoffTest"], check=True)

    subprocess.run(["java", "-cp", directory, "com.shwan.quotaglass.PagePairHost"], check=True)
