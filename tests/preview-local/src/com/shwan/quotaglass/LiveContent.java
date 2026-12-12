package com.shwan.quotaglass;

import android.content.Context;

/** Narrow snapshot/content substitute; production content rules are covered by tests/live.sh. */
class LiveContent {
    final Context context;
    final int[] scopes;
    final com.shwan.quotaglass.core.QuotaSnapshot snapshot = new com.shwan.quotaglass.core.QuotaSnapshot();
    LiveContent(Context c, boolean querying) {
        if (!c.framed) throw new AssertionError("content outside snapshot frame");
        context=c;
        scopes=c.mode==2?new int[]{1,2}:new int[]{c.mode==1?2:1};
        snapshot.error=c.error?com.shwan.quotaglass.core.QuotaSnapshot.Error.NETWORK:com.shwan.quotaglass.core.QuotaSnapshot.Error.NONE;
    }
    String status() { return context.error?"Network unavailable":"Remaining quota"; }
    com.shwan.quotaglass.core.QuotaSnapshot.Period period(int scope) {
        com.shwan.quotaglass.core.QuotaSnapshot.Period p=new com.shwan.quotaglass.core.QuotaSnapshot.Period();
        p.remaining=context.unknown?java.util.OptionalDouble.empty():java.util.OptionalDouble.of(scope==1?context.remaining:.35);return p;
    }
    String row(int scope) { return "scope"+scope+" "+(context.unknown?"—":(scope==1?"18%":"35%")); }
    String reset(int scope) { return "reset"+scope; }
    String freshness(int scope) { return "freshness"+scope; }
    String expanded() { String text=status();for(int scope:scopes)text+="\n"+row(scope)+"\n"+reset(scope)+"\n"+freshness(scope);return text; }
}
