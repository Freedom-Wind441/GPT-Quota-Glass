"""Exercise the production Gemini entry and check its private process boundary."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import os
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[2]
source = root / "src/com/shwan/quotaglass"
activity = (source / "PlatformController.java").read_text(encoding="utf-8")
entry = re.search(r"    void openGeminiUsage\(\) \{.*?\n    }", activity, re.S)
assert entry
entry_text = entry.group().replace('activityHost.','').replace('PreferenceKeys.ACTIVE_PLATFORM','"active_platform"')
registry = (source / "PlatformRegistry.java").read_text(encoding="utf-8")
assert 'GeminiSession::new' in registry and 'AccountPage::gemini' in registry
assert 'platforms.definition().home.render(this)' in source_text(source / 'MainActivity.java')
manifest = ET.parse(root / "AndroidManifest.xml").getroot()
android = "{http://schemas.android.com/apk/res/android}"
declared = next(a for a in manifest.find("application").findall("activity")
                if a.get(android+"name") == ".GeminiWebActivity")
assert declared.get(android+"process") == ":gemini"
assert declared.get(android+"exported") == "false"
bridge = (source / "GeminiWebActivity.java").read_text(encoding="utf-8")
assert "addJavascriptInterface(" not in bridge
assert 'WebView.setDataDirectorySuffix("gemini")' in bridge
assert "evaluateJavascript" in bridge
assert "CookieManager.getInstance().getCookie(" not in bridge
assert 'getSharedPreferences("gemini_observations_v1"' in (source / "GeminiStore.java").read_text(encoding="utf-8")

program = """
public class GeminiEntryHost {
    String selected = "codex";
    boolean launched, login, history;
    Pref prefs() { return new Pref(); }
    class Pref {
        Pref edit() { return this; }
        Pref putString(String key, String value) {
            if (!"active_platform".equals(key)) throw new AssertionError("unexpected preference");
            selected = value;
            return this;
        }
        void apply() {}
    }
    void launchGemini(boolean login, boolean history) {
        launched = true;
        this.login = login;
        this.history = history;
    }
    public static void main(String[] args) {
        for (String platform : new String[]{"codex","claude","gemini"}) {
            GeminiEntryHost app = new GeminiEntryHost();
            app.selected = platform;
            app.openGeminiUsage();
            if (!"gemini".equals(app.selected) || !app.launched || app.login || app.history)
                throw new AssertionError("Entry must select and refresh Gemini inside the app");
        }
        System.out.println("PASS Gemini normal entry, platform selection and private WebView boundary");
    }
    /* ENTRY */
}
"""
with tempfile.TemporaryDirectory() as directory:
    temp = Path(directory) / "GeminiEntryHost.java"
    temp.write_text(program.replace("/* ENTRY */", entry_text), encoding="utf-8")
    compiler = os.environ.get("ECJ_JAR", str(root.parent/"toolchain/ecj.jar"))
    subprocess.run(["java","-jar",compiler,"-source","8","-target","8","-proc:none",
                    "-d",directory,str(temp)],check=True)
    subprocess.run(["java","-cp",directory,"GeminiEntryHost"],check=True)
