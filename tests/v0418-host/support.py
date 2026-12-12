"""Adapters for pre-existing host suites. Device transport is fixed ColorOS here;
DeviceProfile, the ROM catalogue, module registry and FeaturePage are production code.
The dedicated V0.41.8 suite separately tests unsupported ROMs and the real probe transport.
"""
from pathlib import Path

DEVICE='''package com.shwan.quotaglass;import java.util.*;
class DeviceCapabilities {static DeviceProfile override;static DeviceProfile current(){if(override!=null)return override;
Map<String,String> p=new HashMap<>();p.put("ro.build.version.oplusrom","V17.0");p.put("ro.vendor.oplus.regionmark","CN");
return DeviceProfile.resolve("OnePlus","OnePlus","HOST","HOST",android.os.Build.VERSION.SDK_INT,p);}}
'''

def platform(base):
    root=Path(__file__).resolve().parents[2]
    for name in ['DeviceProfile','SystemSurfaceAdapter','SystemSurfaces','FeatureUi','QuotaRevision','HyperOsAdapter','HyperOsPayload','HyperOsCapabilities']:
        p=base/'com/shwan/quotaglass'/f'{name}.java';p.parent.mkdir(parents=True,exist_ok=True)
        p.write_text((root/'src/com/shwan/quotaglass'/f'{name}.java').read_text(encoding="utf-8"), encoding="utf-8")
    (base/'com/shwan/quotaglass/DeviceCapabilities.java').write_text(DEVICE.replace('static DeviceProfile override;', 'static DeviceProfile override; static String property(String key){return "true";}'), encoding="utf-8")
    (base/'android/net/Uri.java').parent.mkdir(parents=True,exist_ok=True)
    (base/'android/net/Uri.java').write_text('package android.net;public class Uri {public static Uri parse(String s){return new Uri();}}', encoding="utf-8")
    (base/'android/provider').mkdir(parents=True,exist_ok=True)
    (base/'android/provider/Settings.java').write_text('package android.provider;public class Settings {public static class System {public static int protocol=3;public static int getInt(android.content.ContentResolver r,String k,int d){return protocol;}}}', encoding="utf-8")
    (base/'android/content/ContentResolver.java').write_text('package android.content;public class ContentResolver {public static Boolean allowed=true;public android.os.Bundle call(android.net.Uri u,String m,String a,android.os.Bundle b){if(allowed==null)return null;android.os.Bundle out=new android.os.Bundle();out.putBoolean("canShowFocus",allowed);return out;}}', encoding="utf-8")
    q=base/'android/content/Context.java';q.write_text(q.read_text(encoding="utf-8").replace('public class Context {','public class Context {public ContentResolver getContentResolver(){return new ContentResolver();}'), encoding="utf-8")

def ui(files,root):
    for name in ['DeviceProfile','SystemSurfaceAdapter','SystemSurfaces','FeatureModule','FeatureUi',
                 'FeatureRegistry','AppFeatures','FeaturePage']:
        files[f'com/shwan/quotaglass/{name}.java']=(root/'src/com/shwan/quotaglass'/f'{name}.java').read_text(encoding="utf-8")
    for name in ['core/QuotaSnapshot','core/QuotaMath','data/LegacyQuotaMapper']:
        files[f'com/shwan/quotaglass/{name}.java']=(root/'src/com/shwan/quotaglass'/f'{name}.java').read_text(encoding="utf-8")
    files['com/shwan/quotaglass/DeviceCapabilities.java']=DEVICE
    files['com/shwan/quotaglass/QuotaRevision.java']='''package com.shwan.quotaglass;public class QuotaRevision {
public com.shwan.quotaglass.core.QuotaSnapshot snapshot;public long generation,version;
public static QuotaRevision capture(android.content.Context c){return new QuotaRevision();}
public boolean isCurrent(){return true;}public boolean runIfCurrent(Runnable r){r.run();return true;}}
'''
    p='com/shwan/quotaglass/UiStrings.java';files[p]=files[p].replace('class UiStrings {','class UiStrings {static boolean english(android.content.Context c){return false;}')
    files['com/shwan/quotaglass/LiveCapsule.java']='package com.shwan.quotaglass;class LiveCapsule {static void show(android.content.Context c){}static void show(android.content.Context c,String n){}static void refresh(android.content.Context c){}static void querying(android.content.Context c){}static void completed(android.content.Context c){}}'
    files['com/shwan/quotaglass/Surfaces.java']='package com.shwan.quotaglass;class Surfaces {static final int LIVE=83;static boolean attempt(String s,Runnable r){r.run();return true;}static String colorOsStatus(android.content.Context c){return "host";}}'
    files['android/app/NotificationManager.java']='package android.app;public class NotificationManager {public void cancel(int id){}}'
    files['com/shwan/quotaglass/HyperOsAdapter.java']='package com.shwan.quotaglass;class HyperOsAdapter implements SystemSurfaceAdapter {public String id(){return "hyperos.super_island";}public String title(){return "超级岛";}public boolean supports(DeviceProfile d){return d.system==DeviceProfile.SystemFamily.HYPER_OS;}public String explanation(){return "host platform boundary";}public void settings(FeatureUi ui){ui.note(title());}public void show(android.content.Context c,QuotaRevision r,String n){}public void refresh(android.content.Context c,QuotaRevision r){}public void querying(android.content.Context c,QuotaRevision r){}public void completed(android.content.Context c,QuotaRevision r){}public String status(android.content.Context c){return "host";}}'
    files['android/app/Notification.java']='package android.app;public class Notification {public static class Builder{}}'
    p='android/content/Context.java';files[p]=files[p].replace('public class Context {','public class Context {public <T>T getSystemService(Class<T> type){return type.cast(new android.app.NotificationManager());}')
    p='com/shwan/quotaglass/Store.java';files[p]=files[p].replace('class Store {','''class Store {
static void frame(android.content.Context c,Runnable r){r.run();}
static String details(android.content.Context c,String key){return "host quota projection";}
static com.shwan.quotaglass.core.QuotaSnapshot snapshot(android.content.Context c,long now){return com.shwan.quotaglass.data.LegacyQuotaMapper.map(p(c).getAll(),false,now);}
''')
    p='com/shwan/quotaglass/MainActivity.java';files[p]=files[p].replace('void pin(){}','int queries,infos;void query(){queries++;}void info(String title,String message){infos++;}void pin(){}')
    files['android/widget/CompoundButton.java']='''package android.widget;public class CompoundButton extends TextView {
boolean checked;java.util.function.BiConsumer<Object,Boolean> change;public CompoundButton(android.content.Context c){super(c);}
public void setChecked(boolean v){boolean changed=checked!=v;checked=v;if(changed&&change!=null)change.accept(this,v);}
public boolean isChecked(){return checked;}public void setOnCheckedChangeListener(java.util.function.BiConsumer<Object,Boolean> c){change=c;}
public boolean performClick(){return super.performClick();}}
'''
    old='void toggle(LinearLayout b,String s,boolean value,java.util.function.BiConsumer<Object,Boolean> change){button(b,s,()->change.accept(null,!value));}'
    new='void toggle(LinearLayout b,String s,boolean value,java.util.function.BiConsumer<Object,Boolean> change){CompoundButton v=new CompoundButton(this);v.setText(s);v.setChecked(value);v.setOnCheckedChangeListener(change);v.setOnClickListener(w->v.setChecked(!v.isChecked()));b.addView(v);}'
    assert old in files[p];files[p]=files[p].replace(old,new)

    # Newly explicit Xiaomi permission controls; only the external platform is replaced here.
    files['com/shwan/quotaglass/HyperOsShizuku.java']='package com.shwan.quotaglass;class HyperOsShizuku {static void init(android.content.Context c){}static void request(android.content.Context c){}}'
    files['android/net/Uri.java']='package android.net;public class Uri {public static Uri parse(String s){return new Uri();}}'
    files['android/content/Intent.java']='package android.content;public class Intent {public static final String ACTION_VIEW="view";public Intent(String a,android.net.Uri u){}}'
    p='android/content/Context.java';files[p]=files[p].replace('public class Context {','public class Context {public void startActivity(android.content.Intent i){}')
