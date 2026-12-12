from pathlib import Path
p=Path('build/architecture-host-src/android/content/Context.java');s=p.read_text(encoding="utf-8").replace('public class Context {','public class Context {public static final String CONNECTIVITY_SERVICE="connectivity";public android.content.pm.PackageManager getPackageManager(){return new android.content.pm.PackageManager();}')
out=Path('build/shizuku-test-src/android/content/Context.java');out.parent.mkdir(parents=True,exist_ok=True);out.write_text(s, encoding="utf-8")

s=s.replace('return prefs;', 'return n.equals("quota_xmsf_recovery")?recovery:prefs;').replace('public class Context {','public class Context {private final SharedPreferences recovery=new SharedPreferences();')
out.write_text(s, encoding="utf-8")
