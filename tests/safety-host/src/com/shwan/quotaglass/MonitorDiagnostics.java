package com.shwan.quotaglass;
/** Monitoring diagnostic boundary for tests outside the N4 suite. */
final class MonitorDiagnostics {
 static final String KEY="monitor_diagnostics";
 enum Event {QUERY_STARTED,QUERY_SUCCESS,QUERY_FAILURE,NOTIFICATION_ACCEPTED,NOTIFICATION_FAILED,NOTIFICATION_BLOCKED,HTTP_ATTEMPT}enum Endpoint{WHAM,CODEX}enum Phase{CONNECT,RESPONSE,BODY,COMPLETE}static void http(android.content.Context c,long epoch,Endpoint endpoint,Phase phase,int status,long started,com.shwan.quotaglass.core.QuotaSnapshot.Error error){}
 static void record(android.content.Context c,Event e){}
 static void record(android.content.Context c,Event e,com.shwan.quotaglass.core.QuotaSnapshot.Error error){}
 static String report(android.content.Context c){return "";}
}
