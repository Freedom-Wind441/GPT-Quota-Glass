from pathlib import Path
import shutil,subprocess
subprocess.run(['python3','tests/safety-host/generate.py'],check=True)
root=Path('build/history-host-src');shutil.rmtree(root,ignore_errors=True)
for p in Path('tests/safety-host/src/android').rglob('*.java'):
    q=root/'android'/p.relative_to('tests/safety-host/src/android');q.parent.mkdir(parents=True,exist_ok=True);q.write_text(p.read_text(encoding="utf-8"), encoding="utf-8")
files={
'android/content/Context.java':r'''package android.content;
import java.io.*;
public class Context {
 public final File root;final SharedPreferences pref=new SharedPreferences();
 public Context(){try{root=java.nio.file.Files.createTempDirectory("quota-history-test").toFile();}catch(Exception e){throw new RuntimeException(e);}}
 public SharedPreferences getSharedPreferences(String n,int m){return pref;}public Context getApplicationContext(){return this;}
 public File getDatabasePath(String n){File d=new File(root,"databases");d.mkdirs();return new File(d,n);}
 public boolean deleteDatabase(String n){File f=getDatabasePath(n);if(f.exists()&&!f.delete())return false;new File(f+"-wal").delete();new File(f+"-shm").delete();new File(f+"-journal").delete();return true;}
 public File getCacheDir(){File f=new File(root,"cache");f.mkdirs();return f;}
 public File getCodeCacheDir(){File f=new File(root,"code_cache");f.mkdirs();return f;}
 public android.content.pm.ApplicationInfo getApplicationInfo(){android.content.pm.ApplicationInfo a=new android.content.pm.ApplicationInfo();a.dataDir=root.toString();a.sourceDir=new File(root,"apk").toString();return a;}
}''',
'android/content/pm/ApplicationInfo.java':r'''package android.content.pm;public class ApplicationInfo {public String dataDir,sourceDir;public String[] splitSourceDirs;}''',
'android/content/ContentValues.java':r'''package android.content;public class ContentValues extends java.util.LinkedHashMap<String,Object> {public void putNull(String k){put(k,(Object)null);}}''',
'android/database/Cursor.java':r'''package android.database;import org.json.*;public class Cursor implements AutoCloseable {final JSONArray rows;int index=-1;public Cursor(JSONArray rows){this.rows=rows;}public boolean moveToNext(){return ++index<rows.length();}public boolean moveToFirst(){index=0;return rows.length()>0;}Object get(int col){try{return rows.getJSONArray(index).get(col);}catch(Exception e){throw new RuntimeException(e);}}public String getString(int col){return get(col).toString();}public long getLong(int col){return ((Number)get(col)).longValue();}public double getDouble(int col){return ((Number)get(col)).doubleValue();}public boolean isNull(int col){return get(col)==JSONObject.NULL;}public void close(){}}''',
'android/database/sqlite/SQLiteOpenHelper.java':r'''package android.database.sqlite;import android.content.*;import java.io.*;
public abstract class SQLiteOpenHelper implements AutoCloseable {final Context c;final String name;final int version;SQLiteDatabase db;
public SQLiteOpenHelper(Context c,String n,Object f,int v){this.c=c;name=n;version=v;}
public SQLiteDatabase getWritableDatabase(){if(db==null){File path=c.getDatabasePath(name);boolean create=!path.exists()||path.length()==0;db=new SQLiteDatabase(path);android.database.Cursor v=db.rawQuery("PRAGMA user_version",null);v.moveToFirst();int old=(int)v.getLong(0);v.close();if(create||old<version){db.beginTransaction();try{if(create)onCreate(db);else onUpgrade(db,old,version);db.execSQL("PRAGMA user_version="+version);db.setTransactionSuccessful();}finally{db.endTransaction();}}}return db;}
public abstract void onCreate(SQLiteDatabase db);public abstract void onUpgrade(SQLiteDatabase db,int old,int next);public void close(){if(db!=null)db.close();}}''',
'android/database/sqlite/SQLiteDatabase.java':r'''package android.database.sqlite;
import java.io.*;import java.util.*;import org.json.*;import android.content.*;import android.database.*;
public class SQLiteDatabase {
 public static boolean failNextInsert; final Process process;final BufferedReader reader;final PrintWriter writer;final Deque<Boolean> transactions=new ArrayDeque<>();
 public SQLiteDatabase(File file){try{process=new ProcessBuilder("python3","tests/history-host/sqlite_bridge.py",file.toString()).redirectError(ProcessBuilder.Redirect.INHERIT).start();reader=new BufferedReader(new InputStreamReader(process.getInputStream(),"UTF-8"));writer=new PrintWriter(new OutputStreamWriter(process.getOutputStream(),"UTF-8"),true);}catch(Exception e){throw new RuntimeException(e);}}
 JSONObject send(String sql,Object[] args){try{JSONObject q=new JSONObject();q.put("sql",sql);q.put("args",new JSONArray(args==null?new Object[0]:args));writer.println(q.toString());String line=reader.readLine();if(line==null)throw new IOException("SQLite bridge stopped");JSONObject result=new JSONObject(line);if(result.has("error"))throw new RuntimeException(result.getString("error"));return result;}catch(Exception e){throw new RuntimeException(e);}}
 public void execSQL(String sql){send(sql,null);}public void execSQL(String sql,Object[] args){send(sql,args);}public Cursor rawQuery(String sql,String[] args){try{return new Cursor(send(sql,args).getJSONArray("rows"));}catch(Exception e){throw new RuntimeException(e);}}
 public long insertOrThrow(String table,String hack,ContentValues values){if(failNextInsert){failNextInsert=false;throw new RuntimeException("injected disk failure");}String columns=String.join(",",values.keySet());String placeholders=String.join(",",Collections.nCopies(values.size(),"?"));try{return send("INSERT INTO "+table+" ("+columns+") VALUES ("+placeholders+")",values.values().toArray()).getLong("rowid");}catch(Exception e){throw new RuntimeException(e);}}
 public int delete(String table,String where,String[] args){send("DELETE FROM "+table+(where==null?"":" WHERE "+where),args);return 0;}
 public void beginTransaction(){if(transactions.isEmpty())execSQL("BEGIN");transactions.push(false);}
 public void setTransactionSuccessful(){transactions.pop();transactions.push(true);}
 public void endTransaction(){boolean success=transactions.pop();if(transactions.isEmpty())execSQL(success?"COMMIT":"ROLLBACK");else if(!success){transactions.pop();transactions.push(false);}}
 public void close(){try{writer.println("{\"close\":true}");reader.readLine();writer.close();reader.close();if(!process.waitFor(5,java.util.concurrent.TimeUnit.SECONDS))process.destroyForcibly();}catch(Exception e){throw new RuntimeException(e);}}
}''',
'com/shwan/quotaglass/Surfaces.java':r'''package com.shwan.quotaglass;public class Surfaces {public static void refresh(android.content.Context c){}}'''
}
for name,text in files.items():
    p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text, encoding="utf-8")

q=root/"com/shwan/quotaglass/MonitorRuntime.java"
q.parent.mkdir(parents=True,exist_ok=True)
q.write_text('package com.shwan.quotaglass;\nfinal class MonitorRuntime {\n static final String STATE="monitor_state";\n static boolean enabled(android.content.Context c){return false;}\n static boolean configured(android.content.Context c){return false;}\n static final String PERIODIC="periodic_broadcast",PERIODIC_INTERVAL="periodic_interval";static void periodicChanged(android.content.Context c){}static boolean managed(android.content.Context c){return false;}\n static long now(){return System.currentTimeMillis();}\n static long blockedUntil(android.content.Context c){return 0;}\n static String status(android.content.Context c){return "";}\n static void completed(android.content.Context c,com.shwan.quotaglass.repository.QuotaRepository.Receipt r){}\n static void reset(android.content.Context c){Store.p(c).edit().remove(STATE).apply();}\n}\n', encoding="utf-8")

(root/"com/shwan/quotaglass/MonitorDiagnostics.java").write_text('package com.shwan.quotaglass;\n/** Monitoring diagnostic boundary for tests outside the N4 suite. */\nfinal class MonitorDiagnostics {\n static final String KEY="monitor_diagnostics";\n enum Event {QUERY_STARTED,QUERY_SUCCESS,QUERY_FAILURE,NOTIFICATION_ACCEPTED,NOTIFICATION_FAILED,NOTIFICATION_BLOCKED}\n static void record(android.content.Context c,Event e){}\n static void record(android.content.Context c,Event e,com.shwan.quotaglass.core.QuotaSnapshot.Error error){}\n static String report(android.content.Context c){return "";}\n}\n', encoding="utf-8")
