package com.shwan.quotaglass;
final class MonitorRuntime {
 static final String STATE="monitor_state";
 static com.shwan.quotaglass.core.ConsumptionMonitor.State load(android.content.Context c){return new com.shwan.quotaglass.core.ConsumptionMonitor.State();}static boolean enabled(android.content.Context c){return false;}
 static boolean configured(android.content.Context c){return false;}
 static final String PERIODIC="periodic_broadcast",PERIODIC_INTERVAL="periodic_interval";static void periodicChanged(android.content.Context c){}static boolean managed(android.content.Context c){return false;}
 static long now(){return System.currentTimeMillis();}
 static long blockedUntil(android.content.Context c){return 0;}static boolean beginQuery(android.content.Context c,boolean manual){return true;}static String manualWaitMessage(android.content.Context c){return "wait";}
 static String status(android.content.Context c){return "";}
 static void completed(android.content.Context c,com.shwan.quotaglass.repository.QuotaRepository.Receipt r){}
 static void reset(android.content.Context c){}
}
