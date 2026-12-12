"""Run the real coordinator with explicit HTTP/Vault/identity boundaries, without credentials."""
from pathlib import Path
import os, subprocess, shutil
root=Path(__file__).resolve().parents[2];os.chdir(root)
files={
'android/content/Context.java':'package android.content;public class Context {public Context getApplicationContext(){return this;}}',
'com/shwan/quotaglass/Store.java':'''package com.shwan.quotaglass;class Store {static String owner="fixture-owner";static Store p(android.content.Context c){return new Store();}String getString(String k,String fallback){return owner;}}''',
'com/shwan/quotaglass/QueryState.java':'''package com.shwan.quotaglass;class QueryState {static volatile long epoch;static long generation(android.content.Context c){return epoch;}}''',
'com/shwan/quotaglass/QuotaHistoryStore.java':'''package com.shwan.quotaglass;class QuotaHistoryStore {static final String ACCOUNT="owner";static String currentAccount(android.content.Context c){return Store.owner;}}''',
'com/shwan/quotaglass/Vault.java':'''package com.shwan.quotaglass;class Vault {static boolean fail;static String get(android.content.Context c)throws Exception {if(fail)throw new Exception("Synthetic auth failure");return "synthetic-token-never-a-credential";}}''',
'com/shwan/quotaglass/QueryClient.java':'''package com.shwan.quotaglass;import java.util.concurrent.*;class QueryClient {static volatile int status,calls;static volatile boolean large,categories;static String body,path;static CountDownLatch entered,release;static String getUsageCategories(String p,String token)throws Exception {categories=true;return get(p,token);}static String get(String p,String token)throws Exception {path=p;calls++;if(entered!=null){entered.countDown();release.await(3,TimeUnit.SECONDS);}if(status!=0)throw new HttpError(status);if(large)throw new PayloadTooLarge();return body;}static class HttpError extends Exception {final int code;HttpError(int c){code=c;}}static class PayloadTooLarge extends Exception {}}'''
}
source=root/'build/v0423-client-src';classes=root/'build/v0423-client';classes.mkdir(exist_ok=True)
for name,content in files.items():
 p=source/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content,encoding='utf-8')
java=Path(shutil.which('javac')).parent
sources=list(source.rglob('*.java'))+[root/'src/com/shwan/quotaglass'/p for p in ('PlanUsageClient.java','core/PlanUsage.java','data/PlanUsageParser.java','ActivityUsageClient.java','core/ActivityUsage.java','data/ActivityUsageParser.java')]+[root/'tests/v0422/PlanUsageClientTest.java',root/'tests/v0423/ActivityUsageClientTest.java']
json_jar=root/'build/tools/json.jar'
subprocess.run([str(java/'javac.exe'),'--release','8','-Xlint:-options','-encoding','UTF-8','-cp',str(json_jar),'-d',str(classes),*map(str,sources)],check=True)
subprocess.run([str(java/'java.exe'),'-cp',str(classes)+';'+str(json_jar),'com.shwan.quotaglass.PlanUsageClientTest'],check=True)

subprocess.run([str(java/'java.exe'),'-cp',str(classes)+';'+str(json_jar),'com.shwan.quotaglass.ActivityUsageClientTest'],check=True)
