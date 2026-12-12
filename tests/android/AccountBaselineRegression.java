package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.os.*;

/** Baseline reproducer, disposable app data only. Fake local bearer never sent to network. */
public final class AccountBaselineRegression extends Instrumentation {
    @Override
    public void onStart() {
        Bundle out = new Bundle();
        try {
            Context c = getTargetContext();
            Store.p(c).edit().clear().commit();
            Vault.save(c, "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1BLXRva2VuLW5vdC1yZWFsIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature");
            Store.p(c)
                    .edit()
                    .putFloat("v1", 65)
                    .putString("s1", "账户接口")
                    .putLong("t1", 123456)
                    .putBoolean("low_latched_1", true)
                    .commit();
            Vault.save(c, "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1CLXRva2VuLW5vdC1yZWFsIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature");
            if (!Vault.get(c).equals("eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzeW50aGV0aWMtYWNjb3VudC1CLXRva2VuLW5vdC1yZWFsIiwiZXhwIjo0MTAyNDQ0ODAwfQ.synthetic-signature")
                    || !Store.p(c).contains("v1"))
                throw new AssertionError("Expected baseline stale cache");
            out.putString(
                    "stream",
                    "BASELINE REPRODUCED: B session retains A quota=65, timestamp=123456 and alert latch. Same Vault.save call used by Backup.restore. No network.\n");
            finish(Activity.RESULT_OK, out);
        } catch (Throwable e) {
            out.putString("stream", android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, out);
        }
    }
}
