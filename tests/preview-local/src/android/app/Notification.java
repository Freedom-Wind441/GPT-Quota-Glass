package android.app;

import android.content.*;

public class Notification {
    public Context c;

    public static class Builder {
        Context c;

        public static Builder recoverBuilder(Context c, Notification n) {
            Builder b = new Builder();
            b.c = c;
            return b;
        }

        public android.widget.RemoteViews createBigContentView() {
            if (c.fail)
                throw new RuntimeException();
            return new android.widget.RemoteViews(c);
        }
    }
}
