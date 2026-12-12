"""Framework stand-ins only. Compile the unchanged production Gemini Activity/store/parser."""
from pathlib import Path
import shutil, subprocess
subprocess.run(['python3', 'tests/claude-ui-host/generate.py'], check=True)
root = Path('build/gemini-ui-host-src')
shutil.rmtree(root, ignore_errors=True)
base = Path('build/claude-ui-host-src')
for directory in ['android/os', 'android/view', 'android/widget']:
    shutil.copytree(base / directory, root / directory)
for name in ['android/app/Activity.java', 'android/app/AlertDialog.java',
             'android/content/Intent.java', 'android/content/DialogInterface.java',
             'android/graphics/Insets.java', 'com/shwan/quotaglass/ThemeColors.java',
             'com/shwan/quotaglass/UiStrings.java', 'com/shwan/quotaglass/UiStyle.java']:
    dest = root / name
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(base / name, dest)
prefs = Path('tests/gemini/stubs/android/content/SharedPreferences.java')
shutil.copyfile(prefs, root / 'android/content/SharedPreferences.java')
files = {
'com/shwan/quotaglass/GeminiRefresh.java': 'package com.shwan.quotaglass;final class GeminiRefresh {static final String CHANGED="changed",COMPLETED="completed",TICKET="observation",ACCOUNT="account";static void signal(android.content.Context c,String a,boolean m){c.sendBroadcast(new android.content.Intent().setAction(a).putExtra("manual",m));}}',
'com/shwan/quotaglass/Actions.java': 'package com.shwan.quotaglass;final class Actions {}',
'android/app/job/JobParameters.java': 'package android.app.job;public class JobParameters{public final android.os.PersistableBundle extras=new android.os.PersistableBundle();public android.os.PersistableBundle getExtras(){return extras;}}',
'android/app/job/JobService.java': 'package android.app.job;public abstract class JobService extends android.content.Context{public int finished;public abstract boolean onStartJob(JobParameters p);public abstract boolean onStopJob(JobParameters p);public void jobFinished(JobParameters p,boolean retry){finished++;}public void onDestroy(){}}',
'android/os/PersistableBundle.java': 'package android.os;public class PersistableBundle extends Bundle{private long number;public void putLong(String k,long n){number=n;}public long getLong(String k){return number;}}',
'android/content/res/Resources.java': 'package android.content.res;public class Resources{public android.util.DisplayMetrics getDisplayMetrics(){return new android.util.DisplayMetrics();}}',
'android/util/DisplayMetrics.java': 'package android.util;public class DisplayMetrics{public int widthPixels=1080,heightPixels=1920;}',
'android/content/Context.java': '''package android.content;import java.util.*;public class Context {
 public static final int MODE_PRIVATE=0;public static final Map<String,Map<String,String>> files=new HashMap<>();
 public Intent lastBroadcast;
 public void sendBroadcast(Intent i){lastBroadcast=i;}
 public android.content.res.Resources getResources(){return new android.content.res.Resources();}
 public java.io.File getNoBackupFilesDir(){return new java.io.File("build/fixture-no-backup");}
 public android.content.res.AssetManager getAssets(){return new android.content.res.AssetManager();}
 public SharedPreferences getSharedPreferences(String file,int mode){final Map<String,String> values=files.computeIfAbsent(file,k->new HashMap<>());return new SharedPreferences(){
 public String getString(String k,String d){return values.getOrDefault(k,d);}public Editor edit(){return new Editor(){final Map<String,String> edits=new HashMap<>();final Set<String> removed=new HashSet<>();public Editor putString(String k,String v){edits.put(k,v);return this;}public Editor remove(String k){removed.add(k);return this;}public void apply(){for(String k:removed)values.remove(k);values.putAll(edits);}};}};}}
''',
'android/content/res/AssetManager.java': '''package android.content.res;public class AssetManager{public java.io.InputStream open(String path)throws java.io.IOException{return new java.io.FileInputStream("assets/"+path);}}''',
'android/graphics/Bitmap.java': 'package android.graphics;public class Bitmap{}',
'android/os/SystemClock.java': 'package android.os;public class SystemClock{public static long now;public static long elapsedRealtime(){return now;}}',
'android/os/Handler.java': '''package android.os;import java.util.*;public class Handler{
 static class Task{Handler owner;Runnable r;long at;Task(Handler h,Runnable t,long a){owner=h;r=t;at=a;}}
 static List<Task> tasks=new ArrayList<>();public Handler(Looper l){}public boolean postDelayed(Runnable r,long ms){tasks.add(new Task(this,r,SystemClock.now+ms));return true;}public boolean post(Runnable r){return postDelayed(r,0);}public void removeCallbacksAndMessages(Object token){tasks.removeIf(t->t.owner==this);}public static void advance(long ms){SystemClock.now+=ms;for(int n=0;n<1000;n++){Task next=null;for(Task t:tasks)if(t.at<=SystemClock.now){next=t;break;}if(next==null)return;tasks.remove(next);next.r.run();}throw new AssertionError("unbounded callback loop");}public static void reset(){tasks.clear();SystemClock.now=0;}}
''',
'android/net/Uri.java': '''package android.net;public class Uri{final java.net.URI uri;private Uri(String s){uri=java.net.URI.create(s);}public static Uri parse(String s){return new Uri(s);}public String getScheme(){return uri.getScheme();}public String getHost(){return uri.getHost();}public int getPort(){return uri.getPort();}public String getPath(){return uri.getPath();}public String getQueryParameter(String key){String query=uri.getQuery();if(query==null)return null;for(String pair:query.split("&")){String[] part=pair.split("=",2);if(part[0].equals(key))return part.length==2?part[1]:"";}return null;}}''',
'android/webkit/ValueCallback.java': 'package android.webkit;public interface ValueCallback<T>{void onReceiveValue(T value);}',
'android/webkit/WebResourceRequest.java': 'package android.webkit;public interface WebResourceRequest{android.net.Uri getUrl();boolean isForMainFrame();}',
'android/webkit/WebResourceError.java': 'package android.webkit;public class WebResourceError{}',
'android/webkit/WebResourceResponse.java': 'package android.webkit;public class WebResourceResponse{final int code;public WebResourceResponse(int c){code=c;}public int getStatusCode(){return code;}}',
'android/webkit/WebViewClient.java': '''package android.webkit;public class WebViewClient{public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return false;}public void onPageStarted(WebView w,String url,android.graphics.Bitmap b){}public void onPageFinished(WebView w,String url){}public void onReceivedError(WebView w,WebResourceRequest r,WebResourceError e){}public void onReceivedHttpError(WebView w,WebResourceRequest r,WebResourceResponse v){}}''',
'android/webkit/WebSettings.java': '''package android.webkit;public class WebSettings{public static final int LOAD_NO_CACHE=2,MIXED_CONTENT_NEVER_ALLOW=1;public void setJavaScriptEnabled(boolean b){}public void setDomStorageEnabled(boolean b){}public void setCacheMode(int m){}public void setAllowFileAccess(boolean b){}public void setAllowContentAccess(boolean b){}public void setMixedContentMode(int m){}}''',
'android/webkit/WebView.java': '''package android.webkit;import java.util.*;public class WebView extends android.view.View{public String url;public int loads,stops;public boolean destroyed;public WebViewClient client;public List<String> scripts=new ArrayList<>();public List<ValueCallback<String>> callbacks=new ArrayList<>();public WebView(android.content.Context c){super(c);}public void measure(int w,int h){}public void layout(int a,int b,int c,int d){}public static void setDataDirectorySuffix(String s){}public WebSettings getSettings(){return new WebSettings();}public void setWebViewClient(WebViewClient c){client=c;}public void loadUrl(String s){loads++;url=s;}public String getUrl(){return url;}public void stopLoading(){stops++;}public void destroy(){destroyed=true;}public void evaluateJavascript(String s,ValueCallback<String> cb){scripts.add(s);if(cb!=null)callbacks.add(cb);}public void reply(String s){callbacks.remove(0).onReceiveValue(s);}}
''',
'android/webkit/CookieManager.java': '''package android.webkit;public class CookieManager{static final CookieManager self=new CookieManager();public static ValueCallback<Boolean> removal;public static CookieManager getInstance(){return self;}public void setAcceptCookie(boolean b){}public void setAcceptThirdPartyCookies(WebView w,boolean b){}public void removeAllCookies(ValueCallback<Boolean> cb){removal=cb;}public void flush(){}}''',
'android/webkit/WebStorage.java': 'package android.webkit;public class WebStorage{public static WebStorage getInstance(){return new WebStorage();}public void deleteAllData(){}}',
}
for name, source in files.items():
    dest = root / name
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(source, encoding="utf-8")
p = root/'android/view/View.java'
p.write_text(p.read_text(encoding="utf-8").replace('public boolean enabled=true;', 'public static final int GONE=8,VISIBLE=0;public static class MeasureSpec{public static final int EXACTLY=1;public static int makeMeasureSpec(int n,int f){return n;}}public int visibility;public void setVisibility(int v){visibility=v;}public boolean enabled=true;'), encoding="utf-8")
p = root/'android/os/Handler.java'
p.write_text(p.read_text(encoding="utf-8").replace('public void removeCallbacksAndMessages', 'public void removeCallbacks(Runnable r){tasks.removeIf(t->t.owner==this&&t.r==r);}public void removeCallbacksAndMessages'), encoding="utf-8")
p = root/'android/view/ViewGroup.java'
p.write_text(p.read_text(encoding="utf-8").replace('public void removeView(View v)', 'public int getChildCount(){return children.size();}public void removeAllViews(){children.clear();}public void removeView(View v)'), encoding="utf-8")
p = root/'com/shwan/quotaglass/UiStyle.java'
p.write_text(p.read_text(encoding="utf-8").replace('public static int dp', 'public static void show(android.app.AlertDialog.Builder b){b.show();}public static int dp'), encoding="utf-8")

p = root / 'android/app/Activity.java'
p.write_text(p.read_text(encoding="utf-8").replace('public void onCreate(Bundle b){}',
    'public void onCreate(Bundle b){}protected void onStart(){}protected void onStop(){}'),encoding="utf-8")

p = root/'android/content/Intent.java'
s = p.read_text(encoding="utf-8")
s = s.replace('public Intent setAction(String s){return this;}', 'public Intent setAction(String s){action=s;return this;}')
s = s[:s.rfind("}")] + "private String action;}"
if " getAction(" not in s:
    s = s[:s.rfind("}")] + "public String getAction(){return action;}}"
p.write_text(s,encoding="utf-8")
