package com.shwan.quotaglass;
import android.content.SharedPreferences;
import java.util.*;
public final class FakePreferences implements SharedPreferences {
 final Map<String,Object> data=new HashMap<>();
 public Map<String,?>getAll(){return new HashMap<>(data);}public boolean contains(String k){return data.containsKey(k);}
 public String getString(String k,String d){return data.containsKey(k)?(String)data.get(k):d;}
 @SuppressWarnings("unchecked")public Set<String>getStringSet(String k,Set<String>d){return data.containsKey(k)?(Set<String>)data.get(k):d;}
 public int getInt(String k,int d){return data.containsKey(k)?((Number)data.get(k)).intValue():d;}public long getLong(String k,long d){return data.containsKey(k)?((Number)data.get(k)).longValue():d;}public float getFloat(String k,float d){return data.containsKey(k)?((Number)data.get(k)).floatValue():d;}public boolean getBoolean(String k,boolean d){return data.containsKey(k)?(Boolean)data.get(k):d;}
 public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
 public Editor edit(){return new Editor(){final Map<String,Object> edits=new HashMap<>();final Set<String>removed=new HashSet<>();boolean clear;
 public Editor putString(String k,String v){edits.put(k,v);return this;}public Editor putStringSet(String k,Set<String>v){edits.put(k,v);return this;}public Editor putInt(String k,int v){edits.put(k,v);return this;}public Editor putLong(String k,long v){edits.put(k,v);return this;}public Editor putFloat(String k,float v){edits.put(k,v);return this;}public Editor putBoolean(String k,boolean v){edits.put(k,v);return this;}public Editor remove(String k){removed.add(k);return this;}public Editor clear(){clear=true;return this;}public void apply(){commit();}public boolean commit(){if(clear)data.clear();removed.forEach(data::remove);data.putAll(edits);return true;}};}
}
