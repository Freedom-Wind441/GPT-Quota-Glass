"""Compile the exact production GET methods with an in-process HTTPS adapter, no live traffic."""
from pathlib import Path
import subprocess, shutil
root=Path(__file__).resolve().parents[2]
production=(root/'src/com/shwan/quotaglass/QueryClient.java').read_text(encoding='utf-8')
before=(root.parent/'QuotaGlass-v0422/src/com/shwan/quotaglass/QueryClient.java').read_text(encoding='utf-8')
normalized=production.replace('''    static String getUsageCategories(String path, String token) throws Exception {
        return get(null, 0, path, token, true);
    }
''','').replace('''        return get(c, epoch, path, token, false);
    }
    private static String get(Context c, long epoch, String path, String token, boolean categories) throws Exception {
''','').replace('        if (categories) h.setRequestProperty("x-openai-codex-usage-categories", "1");\n','')
assert normalized==before,'Unrelated transport or quota coordinator change'
methods=production[production.index('    static String get('):production.index('    public static com.shwan.quotaglass.repository.')]
files={
'com/shwan/quotaglass/QueryClient.java':'''package com.shwan.quotaglass;
import android.content.*;import org.json.*;import android.util.Base64;
import javax.net.ssl.HttpsURLConnection;import java.net.*;import java.io.*;
public class QueryClient {'''+methods+'''
static com.shwan.quotaglass.core.QuotaSnapshot.Error classify(Exception e){return com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE;}}
''',
'android/content/Context.java':'package android.content;public class Context {}',
'android/os/SystemClock.java':'package android.os;public class SystemClock {public static long elapsedRealtime(){return System.nanoTime()/1000000;}}',
'android/util/Base64.java':'package android.util;public class Base64 {public static final int URL_SAFE=1,NO_WRAP=2,NO_PADDING=4;public static byte[] decode(String s,int flags){return java.util.Base64.getUrlDecoder().decode(s);}}',
'com/shwan/quotaglass/core/QuotaSnapshot.java':'package com.shwan.quotaglass.core;public class QuotaSnapshot {public enum Error {NONE}}',
'com/shwan/quotaglass/MonitorDiagnostics.java':'''package com.shwan.quotaglass;class MonitorDiagnostics {
enum Phase{CONNECT,RESPONSE,BODY,COMPLETE}enum Endpoint{WHAM,CODEX}
static void http(android.content.Context c,long epoch,Endpoint e,Phase p,int status,long at,com.shwan.quotaglass.core.QuotaSnapshot.Error error){}}
''',
'com/shwan/quotaglass/TransportTest.java':r'''package com.shwan.quotaglass;
import javax.net.ssl.*;import java.net.*;import java.io.*;import java.util.*;import java.security.cert.Certificate;
public class TransportTest {
 static int checks,status=200;static byte[] body="synthetic".getBytes(java.nio.charset.StandardCharsets.UTF_8);
 static Connection last;static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static class Connection extends HttpsURLConnection {
  boolean connected,closed,streamClosed;Connection(URL u){super(u);}
  public String getCipherSuite(){return "synthetic";}public Certificate[] getLocalCertificates(){return null;}
  public Certificate[] getServerCertificates(){return null;}public void connect(){connected=true;}
  public void disconnect(){closed=true;}public boolean usingProxy(){return false;}
  public int getResponseCode(){return status;}public String getHeaderField(String s){return s.equals("Retry-After")?"2":null;}
  public InputStream getInputStream(){return new ByteArrayInputStream(body){public void close()throws IOException{streamClosed=true;super.close();}};}
 }
 public static void main(String[] args)throws Exception {
  URL.setURLStreamHandlerFactory(protocol->"https".equals(protocol)?new URLStreamHandler(){protected URLConnection openConnection(URL url){last=new Connection(url);return last;}}:null);
  String token="synthetic-token-never-a-credential";
  check(QueryClient.get("/backend-api/wham/usage",token).equals("synthetic"),"original GET body unchanged");
  check(last.getRequestProperty("x-openai-codex-usage-categories")==null,"original quota requests have no new category header");
  check(last.getRequestProperty("Authorization").equals("Bearer "+token)&&last.getRequestProperty("Accept").equals("application/json"),"existing auth and JSON headers");
  check(last.getConnectTimeout()==8000&&last.getReadTimeout()==8000&&!last.getInstanceFollowRedirects(),"original timeout and redirect protections");
  check(last.getURL().getHost().equals("chatgpt.com")&&last.closed&&last.streamClosed,"fixed HTTPS host and streams disconnected");
  check(QueryClient.getUsageCategories("/backend-api/wham/usage/daily-token-usage-breakdown",token).equals("synthetic"),"category GET uses same body path");
  check("1".equals(last.getRequestProperty("x-openai-codex-usage-categories"))&&last.getRequestMethod().equals("GET"),"exact category header, GET only");
  String claims=java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("{\"https://api.openai.com/auth\":{\"chatgpt_account_id\":\"synthetic-owner\"}}".getBytes("UTF-8"));
  QueryClient.getUsageCategories("/backend-api/wham/usage/daily-token-usage-breakdown","a."+claims+".z");
  check("synthetic-owner".equals(last.getRequestProperty("ChatGPT-Account-Id")),"same validated account header extraction");
  for(int code:new int[]{302,401,403,404,429,503}){status=code;boolean rejected=false;
   try{QueryClient.getUsageCategories("/backend-api/wham/usage/daily-token-usage-breakdown",token);}catch(QueryClient.HttpError e){rejected=e.code==code&&e.retryAfterMillis==2000;}
   check(rejected&&last.closed,"non-200 closes connection without following or returning data "+code);
  }
  status=200;body=new byte[262145];boolean large=false;
  try{QueryClient.getUsageCategories("/backend-api/wham/usage/daily-token-usage-breakdown",token);}catch(QueryClient.PayloadTooLarge expected){large=true;}
  check(large&&last.closed&&last.streamClosed,"same 262KiB bound and cleanup on overflow");
  System.out.println("PASS QueryClient transport "+checks+" exact production-method checks; in-process HTTPS adapter, no network");
 }
}'''
}
# Include the exact production exception declaration, whose position follows the quota coordinator.
start=production.index('    static class PayloadTooLarge')
end=production.index('\n    }',start)+6
files['com/shwan/quotaglass/QueryClient.java']=files['com/shwan/quotaglass/QueryClient.java'][:-2]+production[start:end]+'\n}\n'
source=root/'build/v0423-transport-src';classes=root/'build/v0423-transport';classes.mkdir(exist_ok=True)
for name,body in files.items():
 p=source/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body,encoding='utf-8')
java=Path(shutil.which('javac')).parent;json_jar=root/'build/tools/json.jar'
subprocess.run([str(java/'javac.exe'),'--release','8','-Xlint:-options','-encoding','UTF-8','-cp',str(json_jar),'-d',str(classes),*map(str,source.rglob('*.java'))],check=True)
subprocess.run([str(java/'java.exe'),'-cp',str(classes)+';'+str(json_jar),'com.shwan.quotaglass.TransportTest'],check=True)
print('PASS original QueryClient is byte-equivalent after removing the three explicit category-header additions')
