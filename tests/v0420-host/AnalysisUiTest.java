package com.shwan.quotaglass;

import android.view.*;
import android.widget.*;
import android.graphics.*;
import com.shwan.quotaglass.core.*;
import com.shwan.quotaglass.data.LegacyQuotaMapper;
import java.lang.reflect.*;
import java.time.*;
import java.util.*;
import java.nio.file.*;

public class AnalysisUiTest {
    static int checks;
    static void check(boolean yes, String why) { checks++; if (!yes) throw new AssertionError(why); }
    static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(target);
    }
    static MotionEvent event(int action, float x, float y) { return new MotionEvent(action, x, y); }
    static View named(View view, String text) {
        if (view instanceof TextView && ((TextView)view).getText().toString().equals(text)) return view;
        if (view instanceof ViewGroup) for (int i=0;i<((ViewGroup)view).getChildCount();i++) {
            View found=named(((ViewGroup)view).getChildAt(i),text); if(found!=null)return found;
        }
        return null;
    }
    static void seed(long now) {
        QuotaHistoryStore.samples.clear();
        long start = QuotaAnalysis.start(now, ZoneId.systemDefault(), 7);
        for (int day = 0; day < 7; day++) {
            long time = start + day * 86400000L + 3600000L;
            if (time + 1800000 > now) continue;
            for (int slot = 1; slot <= 2; slot++) {
                long duration = slot == 1 ? 18000 : 604800;
                long reset = slot == 1 ? time + 14400000L : start + 604800000L;
                QuotaHistoryStore.samples.add(new QuotaHistory.Sample(LegacyQuotaMapper.id(slot),
                        time, reset, duration, .9, QuotaSnapshot.Source.ACCOUNT_API));
                QuotaHistoryStore.samples.add(new QuotaHistory.Sample(LegacyQuotaMapper.id(slot),
                        time + 1800000, reset, duration, .9 - .02 * (day + 1), QuotaSnapshot.Source.ACCOUNT_API));
            }
        }
    }
    public static void main(String[] args) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        long now = System.currentTimeMillis(); seed(now);
        MainActivity activity = new MainActivity();
        QuotaAnalysisPage page = new QuotaAnalysisPage(activity);
        page.onAttachedToWindow(); View.drain();
        QuotaAnalysis.Result result = (QuotaAnalysis.Result) field(page, "result");
        check(result != null && result.recordedDays >= 6 && result.days.size() == 7, "account history displayed");
        check(((TextView)field(page,"summary")).getText().toString().contains("≥"), "partial total disclosed");
        QuotaAnalysisChart chart = (QuotaAnalysisChart) field(page, "chart");
        Object originalChart = chart;
        page.reload(); View.drain(); check(field(page,"chart") == originalChart, "refresh preserves native chart");
        GlassSegmentedControl ranges = (GlassSegmentedControl) field(page, "ranges");
        ranges.getChildAt(1).performClick(); View.drain();
        check(activity.analysisDays == 30 && ((QuotaAnalysis.Result)field(page,"result")).days.size() == 30, "30-day range applied");
        GlassSegmentedControl windows = (GlassSegmentedControl) field(page, "windows");
        windows.getChildAt(1).performClick(); View.drain();
        check(activity.analysisWindow == 1 && ((QuotaAnalysis.Result)field(page,"result")).duration == 604800, "independent weekly window");
        int before = activity.analysisDays; activity.current = false;
        ranges.getChildAt(0).performClick(); View.drain();
        check(activity.analysisDays == before, "preview owner cannot change selection"); activity.current = true;
        for (int width : new int[] {240, 296, 460}) for (float scale : new float[] {1, 1.5f, 2}) {
            chart.width = width; chart.height = 240; chart.getResources().getDisplayMetrics().scaledDensity = scale;
            Canvas canvas = new Canvas(); chart.draw(canvas);
            check((Float)field(chart,"right") > (Float)field(chart,"left"), "plot fits narrow and large type");
            double lastRight = -1000;
            for (int c = 0; c < canvas.commands.length(); c++) {
                org.json.JSONObject command = canvas.commands.getJSONObject(c);
                if (!command.getString("kind").equals("text")) continue;
                org.json.JSONArray values = command.getJSONArray("args");
                String label = values.getString(0);
                double textWidth = label.length() * command.getDouble("size") * .6;
                double anchor = values.getDouble(1);
                String alignment = command.getString("align");
                double textLeft = alignment.equals("RIGHT") ? anchor - textWidth
                        : alignment.equals("CENTER") ? anchor - textWidth / 2 : anchor;
                check(textLeft >= 0 && textLeft + textWidth <= width,
                        "all actual axis/date labels stay within chart bounds");
                if (!label.matches("[0-9]{2}/[0-9]{2}")) continue;
                double half = label.length() * command.getDouble("size") * .6 / 2;
                double x = values.getDouble(1);
                check(x - half >= lastRight && x - half >= 0 && x + half <= width,
                        "actual date draw commands neither overlap nor clip");
                lastRight = x + half;
            }
            Files.createDirectories(Paths.get("docs/v0422/chart-commands"));
            Files.write(Paths.get("docs/v0422/chart-commands/chart-"+width+"-"+scale+".json"),
                    canvas.commands.toString().getBytes("UTF-8"));
        }
        chart.getResources().getDisplayMetrics().scaledDensity = 1;
        chart.width = 296; chart.height = 200; chart.draw(new Canvas());
        float left = (Float)field(chart,"left"), right = (Float)field(chart,"right");
        int selection = (Integer)field(page,"selected");
        chart.onTouchEvent(event(0,left+1,40)); chart.onTouchEvent(event(2,left+3,75)); chart.onTouchEvent(event(1,right-1,75));
        check((Integer)field(page,"selected") == selection, "vertical scroll does not scrub");
        chart.onTouchEvent(event(0,left+1,40)); chart.onTouchEvent(event(1,left+1,40));
        check((Integer)field(page,"selected") == 0, "tap selects first day");
        chart.onTouchEvent(event(0,left+1,40)); chart.onTouchEvent(event(2,right-1,41)); chart.onTouchEvent(event(1,right-1,41));
        check((Integer)field(page,"selected") == 29, "horizontal scrub selects final day");
        chart.onTouchEvent(event(0,left+1,40)); chart.onTouchEvent(event(5,left+1,40)); chart.onTouchEvent(event(1,left+1,40));
        check((Integer)field(page,"selected") == 29, "multitouch cancellation stable");
        chart.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
        check((Integer)field(page,"selected") == 28 && activity.analysisSelectedAt > 0, "accessible selection and restore timestamp");
        page.palette(new ThemeColors(activity)); check(field(page,"chart") == originalChart, "theme retains owner");
        chart.onKeyDown(KeyEvent.KEYCODE_MOVE_HOME,new KeyEvent());
        check((Integer)field(page,"selected")==0,"keyboard Home selects first day");
        check(!chart.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,null),"accessible boundary does not falsely report selection");
        chart.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT,new KeyEvent());
        check((Integer)field(page,"selected")==1,"keyboard right selects next day");
        chart.onKeyDown(KeyEvent.KEYCODE_MOVE_END,new KeyEvent());
        check((Integer)field(page,"selected")==29,"keyboard End selects last day");
        chart.onTouchEvent(event(0,left+1,40)); chart.onWindowFocusChanged(false);
        chart.onTouchEvent(event(1,left+1,40));
        check((Integer)field(page,"selected")==29&&!page.disallow,"focus loss cancels reserved gesture");
        TextView previous=(TextView)field(page,"previousRange"),next=(TextView)field(page,"nextRange"),dateButton=(TextView)field(page,"dateRange");
        check(previous.minHeight>=48&&next.minHeight>=48&&dateButton.minHeight>=48,"calendar controls retain minimum touch targets");
        check(!next.isEnabled(),"latest cannot step into future");
        previous.performClick();View.drain();
        check(activity.analysisEndDay!=QuotaAnalysis.LATEST&&next.isEnabled(),"previous range enters history");
        result=(QuotaAnalysis.Result)field(page,"result");
        check(!result.range.latest&&result.days.size()==30,"historical range retains chosen length");
        check(((TextView)ranges.getChildAt(1)).getText().toString().equals("30天"),"historical label does not say recent");
        next.performClick();View.drain();
        check(activity.analysisEndDay==QuotaAnalysis.LATEST,"next returns to live range");
        previous.performClick();next.performClick();previous.performClick();View.drain();
        check(!((QuotaAnalysis.Result)field(page,"result")).range.latest,"late range posts cannot replace final selected dates");
        ((View)field(page,"latestRange")).performClick();View.drain();
        check(activity.analysisEndDay==QuotaAnalysis.LATEST&&next.isEnabled()==false,"explicit latest returns to current window");
        dateButton.performClick();
        android.app.DatePickerDialog picker=(android.app.DatePickerDialog)field(page,"activeDialog");
        check(picker.isShowing()&&picker.getDatePicker().min<=picker.getDatePicker().max,"calendar bounded and shown");
        LocalDate yesterday=Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().minusDays(1);
        picker.select(yesterday.getYear(),yesterday.getMonthValue()-1,yesterday.getDayOfMonth());View.drain();
        check(activity.analysisEndDay==yesterday.toEpochDay()&&picker.dismissed,"date selection applies and closes calendar");
        windows.getChildAt(0).performClick();View.drain();
        QuotaHistoryStore.samples.clear();long point=yesterday.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()+3600000;
        for(int i=0;i<50;i++)QuotaHistoryStore.samples.add(new QuotaHistory.Sample(LegacyQuotaMapper.id(1),point+i*30000,
                point+14400000,18000,.95-i*.005,QuotaSnapshot.Source.ACCOUNT_API));
        page.reload();View.drain();
        named(page,"查看当日明细").performClick();
        android.app.AlertDialog detail=(android.app.AlertDialog)field(page,"activeDialog");
        LinearLayout body=(LinearLayout)((ScrollView)detail.view).getChildAt(0);
        LinearLayout rows=(LinearLayout)body.getChildAt(3);
        check(detail.isShowing()&&rows.getChildCount()==20,"day detail uses actual records with bounded initial rows");
        named(detail.view,"显示更多记录").performClick();
        check(rows.getChildCount()==40,"detail appends records without resetting parent");
        long selectedAt=activity.analysisSelectedAt,anchor=activity.analysisEndDay;detail.dismiss();
        check(field(page,"activeDialog")==null,"dismissed detail releases dialog owner reference");
        check(activity.analysisSelectedAt==selectedAt&&activity.analysisEndDay==anchor&&field(page,"chart")==originalChart,"closing detail retains range, selected day and chart owner");
        ((LinearLayout)field(page,"cycles")).getChildAt(0).performClick();
        detail=(android.app.AlertDialog)field(page,"activeDialog");
        check(detail.isShowing()&&named(detail.view,"显示更多记录")!=null,"cycle detail links actual observations too");
        // Old async completion must never show account A data in account B.
        page.reload(); QuotaHistoryStore.samples.clear();
        Store.pref.edit().putString(QuotaHistoryStore.ACCOUNT,"new-account").apply(); QueryState.revision++;
        Store.pref.fire(QuotaHistoryStore.ACCOUNT); View.drain();
        check(detail.dismissed,"account switch dismisses private detail window");
        check(((QuotaAnalysis.Result)field(page,"result")).recordedDays == 0, "old account result rejected");
        check(((TextView)field(page,"summary")).getText().toString().equals("—"), "empty account never displays zero");
        dateButton.performClick();picker=(android.app.DatePickerDialog)field(page,"activeDialog");
        Store.pref.edit().putString(QuotaHistoryStore.ACCOUNT,"third-account").apply();Store.pref.fire(QuotaHistoryStore.ACCOUNT);
        picker.select(2020,0,1);View.drain();
        check(activity.analysisEndDay==anchor&&picker.dismissed,"old calendar callback cannot change new account state");
        page.reload(); page.onDetachedFromWindow(); View.drain();
        check(!page.isAttachedToWindow(), "detached owner rejects delayed posts");
        System.out.println("PASS Analysis UI " + checks + " assertions; explicit framework fixtures, no Android/GPU claim");
    }
}
