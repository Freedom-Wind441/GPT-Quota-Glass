package com.shwan.quotaglass;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import java.util.*;
import java.io.*;

/** Same workload on old/new APK, emulator statistics only, never a device FPS claim. */
public final class GlassPerformance extends UiRegression {
    final List<Long> durations = Collections.synchronizedList(new ArrayList<Long>());

    String stats(String name) {
        List<Long> copy;
        synchronized (durations) {
            copy = new ArrayList<Long>(durations);
            durations.clear();
        }
        Collections.sort(copy);
        if (copy.isEmpty())
            return name + ": no frame samples\n";
        long sum = 0;
        int slow = 0;
        for (long x : copy) {
            sum += x;
            if (x > 16666667)
                slow++;
        }
        return name
                + ": frames="
                + copy.size()
                + ", meanMs="
                + sum / (copy.size() * 1e6)
                + ", p95Ms="
                + copy.get(Math.min(copy.size() - 1, (int) (copy.size() * .95))) / 1e6
                + ", above16.67ms="
                + slow
                + "\n";
    }

    @Override
    public void onStart() {
        Bundle output = new Bundle();
        HandlerThread collector = new HandlerThread("glass-frame-metrics");
        collector.start();
        try {
            a =
                    (MainActivity)
                            startActivitySync(
                                    new Intent(getTargetContext(), MainActivity.class)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            settle();
            Window.OnFrameMetricsAvailableListener listener =
                    (window, metrics, dropped) ->
                            durations.add(metrics.getMetric(FrameMetrics.TOTAL_DURATION));
            runOnMainSync(
                    () ->
                            a.getWindow()
                                    .addOnFrameMetricsAvailableListener(
                                            listener, new Handler(collector.getLooper())));
            SystemClock.sleep(800);
            durations.clear();
            SystemClock.sleep(1500);
            String report = stats("idle-1.5s");
            for (int i = 0; i < 12; i++) {
                final int target = i % 4;
                runOnMainSync(() -> a.switchTab(target));
                SystemClock.sleep(80);
            }
            settle();
            SystemClock.sleep(400);
            report += stats("Dock-12-switches");
            runOnMainSync(
                    () -> {
                        a.tab = 3;
                        a.section = -1;
                        a.render();
                    });
            settle();
            durations.clear();
            for (int i = 0; i < 12; i++) {
                final int y = (i % 2) * 180;
                runOnMainSync(() -> a.currentScroll.smoothScrollTo(0, y));
                SystemClock.sleep(90);
            }
            settle();
            report += stats("scroll-12-moves");
            runOnMainSync(
                    () -> {
                        a.tab = 2;
                        a.section = 9;
                        a.render();
                    });
            settle();
            LiquidSlider slider = slider(a.page);
            durations.clear();
            if (slider != null) {
                int[] p = xy(slider);
                swipe(
                        p[0] + slider.getPaddingLeft(),
                        p[0] + slider.getWidth() - slider.getPaddingRight(),
                        p[1] + slider.getHeight() / 2f);
                report += stats("slider-drag");
            }
            runOnMainSync(() -> a.getWindow().removeOnFrameMetricsAvailableListener(listener));
            String version =
                    a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
            try (FileOutputStream file =
                    new FileOutputStream(
                            new File(evidenceDir(), "performance-" + version + ".txt"))) {
                file.write(report.getBytes("UTF-8"));
            }
            output.putString(
                    "stream",
                    report
                            + "Environment: API"
                            + Build.VERSION.SDK_INT
                            + " "
                            + Build.MODEL
                            + ", TCG/SwiftShader, 480x900/160dpi. Not target-device performance.\n");
            finish(Activity.RESULT_OK, output);
        } catch (Throwable failure) {
            output.putString("stream", "FAIL " + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, output);
        } finally {
            collector.quitSafely();
        }
    }
}
