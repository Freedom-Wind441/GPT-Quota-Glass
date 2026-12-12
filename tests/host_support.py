"""Framework adapters for host suites. Cross-process/file behavior has separate production-code tests."""
from pathlib import Path
ROOTS=['tests/appearance-host/src','build/gemini-ui-host-src','build/claude-ui-host-src','build/claude-host-src','build/history-host-src','build/architecture-host-src','build/text-host-src','build/settings-host-src','build/v0420-ui-src','tests/ui-host/src','tests/safety-host/src','tests/live-host/src','tests/gemini/stubs']
for name in ROOTS:
 root=Path(name)
 if not root.exists():continue
 package=root/'com/shwan/quotaglass';package.mkdir(parents=True,exist_ok=True)
 def write(name,body):(package/(name+'.java')).write_text('package com.shwan.quotaglass;'+body,encoding='utf-8')
 write('Diagnostics','final class Diagnostics {static void failure(String operation,Throwable error){}}')
 write('SnapshotFile','final class SnapshotFile {private static final java.util.Map<String,String> snapshots=new java.util.HashMap<>();static void clear(){snapshots.clear();}static String read(android.content.Context c,String name){return snapshots.getOrDefault(name,"");}static void write(android.content.Context c,String name,String value)throws java.io.IOException{snapshots.put(name,value);}}')
 write('BuildIdentity','final class BuildIdentity {static String version(android.content.Context c){return "host-fixture";}}')
 store=package/'Store.java'
 if store.exists():
  text=store.read_text(encoding='utf-8');kind='Store.Pref' if 'class Pref 'in text or'class Pref{'in text else'android.content.SharedPreferences'
 elif root.name=='architecture-host-src' or name=='tests/ui-host/src':kind='android.content.SharedPreferences'
 else:kind=None
 body='final class UiPreferences {static boolean publish(android.content.Context c){return true;}static void load(android.content.Context c){}static String fingerprint(){return "";}'
 if kind:body+='static '+kind+' p(android.content.Context c){return Store.p(c);}'
 write('UiPreferences',body+'}')
 if (root/'android/webkit/WebView.java').exists():
  write('WebSessionCleanup','final class WebSessionCleanup {static void clear(android.content.Context c,android.webkit.WebView web){android.webkit.WebStorage.getInstance().deleteAllData();}}')
 if (root/'android/content/Intent.java').exists():write('InternalNavigation','final class InternalNavigation {static android.content.Intent authorize(android.content.Context c,android.content.Intent intent){return intent;}}')
 bundle=root/'android/os/Bundle.java'
 if bundle.exists():
  text=bundle.read_text(encoding='utf-8')
  if 'extends HashMap' in text:
   if 'getBundle('not in text:text=text[:text.rfind('}')]+ 'public Bundle getBundle(String key){return (Bundle)get(key);}' +text[text.rfind('}'):]
   if 'putBundle('not in text:text=text[:text.rfind('}')]+ 'public void putBundle(String key,Bundle value){put(key,value);}' +text[text.rfind('}'):]
   bundle.write_text(text,encoding='utf-8')
 request=root/'android/webkit/WebResourceRequest.java'
 if request.exists():
  text=request.read_text(encoding='utf-8')
  if 'isForMainFrame('not in text:text=text[:text.rfind('}')]+'default boolean isForMainFrame(){return true;}'+text[text.rfind('}'):];request.write_text(text,encoding='utf-8')
 web=root/'android/webkit/WebView.java'
 if web.exists():
  text=web.read_text(encoding='utf-8')
  if 'getUrl('not in text:text=text.replace('public void loadUrl(String s){}','private String url;public void loadUrl(String s){url=s;}public String getUrl(){return url;}')
  if 'restoreState('not in text:text=text[:text.rfind('}')]+'public Object restoreState(android.os.Bundle saved){loadUrl(saved.getString("host_web_url"));return this;}public Object saveState(android.os.Bundle saved){saved.putString("host_web_url",getUrl());return this;}'+text[text.rfind('}'):]
  web.write_text(text,encoding='utf-8')

 activity=root/'android/app/Activity.java'
 if activity.exists():
  text=activity.read_text(encoding='utf-8')
  for signature,body in [('protected void onResume(', 'protected void onResume(){}'),('public void recreate(', 'public void recreate(){}'),('getOnBackInvokedDispatcher(', 'public android.window.OnBackInvokedDispatcher getOnBackInvokedDispatcher(){return new android.window.OnBackInvokedDispatcher();}')]:
   if signature not in text:text=text[:text.rfind('}')]+body+text[text.rfind('}'):]
  activity.write_text(text,encoding='utf-8')
  window=root/'android/window';window.mkdir(parents=True,exist_ok=True)
  (window/'OnBackInvokedDispatcher.java').write_text('package android.window;public class OnBackInvokedDispatcher {public static final int PRIORITY_DEFAULT=0;public void registerOnBackInvokedCallback(int priority,Runnable callback){}}',encoding='utf-8')
 if name in {'build/architecture-host-src','tests/live-host/src','tests/safety-host/src'}:
  # These suites exercise Codex/Claude with an inactive Gemini adapter.
  write('GeminiRefresh','final class GeminiRefresh {static boolean selected(android.content.Context c){return false;}static void plan(android.content.Context c){}static String status(android.content.Context c){return "";}}')
  write('GeminiStore','final class GeminiStore {static com.shwan.quotaglass.core.GeminiReading published(android.content.Context c){return null;}}')
  write('GeminiPresentation','final class GeminiPresentation {static String title(android.content.Context c,com.shwan.quotaglass.core.GeminiQuota q){return "";}static String reset(android.content.Context c,com.shwan.quotaglass.core.GeminiQuota q,com.shwan.quotaglass.core.GeminiReading r,long n){return "";}}')
  if (root/'android/app/PendingIntent.java').exists():
   write('GeminiSurfaces','final class GeminiSurfaces {static final int LIVE=113;static void refresh(android.content.Context c){}static android.app.PendingIntent target(android.content.Context c,boolean r){return null;}static com.shwan.quotaglass.core.GeminiQuota[] windows(android.content.Context c,String surface){return com.shwan.quotaglass.core.GeminiQuota.values();}static String preview(android.content.Context c,String surface){return "";}static void live(android.content.Context c,com.shwan.quotaglass.core.GeminiReading r){}}')

 if name=='build/claude-ui-host-src':write('ClaudeSnapshot','final class ClaudeSnapshot {static void save(android.content.Context c,String id,com.shwan.quotaglass.core.ClaudeReading r){}static void clear(android.content.Context c){}}')

 for helper in ['Routes','RequestCodes','PreferenceKeys']:
  (package/(helper+'.java')).write_text((Path('src/com/shwan/quotaglass')/(helper+'.java')).read_text(encoding='utf-8'),encoding='utf-8')
