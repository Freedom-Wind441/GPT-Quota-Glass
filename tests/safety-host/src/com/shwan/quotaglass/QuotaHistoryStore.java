package com.shwan.quotaglass;
/** History storage boundary substitute for legacy UI/HTTP tests; production SQLite is tested by history-host. */
final class QuotaHistoryStore {
 static String currentAccount(android.content.Context c){String k=Store.p(c).getString(ACCOUNT,"");if(k.isEmpty()){k=java.util.UUID.randomUUID().toString();Store.p(c).edit().putString(ACCOUNT,k).apply();}return k;}
 static final String ACCOUNT="history_account_key";
 static void record(android.content.Context c,java.util.List<com.shwan.quotaglass.core.QuotaSnapshot.Period> incoming,long at,boolean failed,boolean both) {}
 static void accountChanged(android.content.Context c) {}
}
