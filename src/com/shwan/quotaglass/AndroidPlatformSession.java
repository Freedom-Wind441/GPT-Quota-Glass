package com.shwan.quotaglass;

import android.content.Intent;
import android.os.Bundle;

import com.shwan.quotaglass.core.PlatformSession;

/** Android result/state boundary. Register request identity and factory in PlatformRegistry. */
public interface AndroidPlatformSession extends PlatformSession {

    default boolean activityResult(int result, Intent data) {
        return false;
    }

    default void saveState(Bundle state) {}

    default void restoreState(Bundle state) {
        restore();
    }
}
