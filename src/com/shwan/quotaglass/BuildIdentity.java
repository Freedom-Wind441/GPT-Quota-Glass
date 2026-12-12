package com.shwan.quotaglass;

import android.content.Context;

final class BuildIdentity {

    static String version(Context context) {
        if (context == null) return "Android";
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0)
                    .versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException failure) {
            Diagnostics.failure("package-version", failure);
            return "Android";
        }
    }

    private BuildIdentity() {}
}
