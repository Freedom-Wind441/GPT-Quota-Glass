package com.shwan.quotaglass;
/** History storage boundary substitute for legacy UI/HTTP tests; production SQLite is tested by history-host. */
final class QuotaHistoryStore {
 static final String ACCOUNT="history_account_key";
 static String currentAccount(android.content.Context c) {
  android.content.SharedPreferences p=Store.p(c); String key=p.getString(ACCOUNT,"");
  if(key.isEmpty()){key=java.util.UUID.randomUUID().toString();p.edit().putString(ACCOUNT,key).apply();}
  return key;
 }
 static void record(android.content.Context c,java.util.List<com.shwan.quotaglass.core.QuotaSnapshot.Period> incoming,long at,boolean failed,boolean both) {}
 static void accountChanged(android.content.Context c) {}
}
