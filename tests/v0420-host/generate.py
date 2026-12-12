"""Reuse the existing explicit Android fixtures; compile real analysis/record UI classes."""
from pathlib import Path
import runpy
scope = runpy.run_path('tests/records-ui-host/generate.py')
files = dict(scope['files'])
files['com/shwan/quotaglass/MainActivity.java'] = '''package com.shwan.quotaglass;
class MainActivity extends android.content.Context {
 long recordsTodayAt=-1,recordsSevenAt=-1,analysisSelectedAt=-1,analysisEndDay=Long.MIN_VALUE;
 int analysisDays=7,analysisWindow,analysisVisibleCycles=6,analysisMode,planWindow,planDimension,accountSection,activityMetric,activityDimension,activityDays=7;boolean paging,current=true;Object previewScroll;
 String infoTitle,infoBody; int openedSection=-1; void openSection(int value){openedSection=value;}
 boolean inCurrent(android.view.View v){return current;}
 void info(String t,String m){infoTitle=t;infoBody=m;}
 android.app.AlertDialog.Builder dialogBuilder(){return new android.app.AlertDialog.Builder(this);}
 void button(android.widget.LinearLayout p,String label,Runnable action){
  android.widget.TextView b=new android.widget.TextView(this);b.setText(label);
  b.setOnClickListener(v->action.run());p.addView(b);
 }
}'''
files['com/shwan/quotaglass/QueryState.java'] = '''package com.shwan.quotaglass;class QueryState {
 static long revision;static long generation(android.content.Context c){return revision;}static long version(android.content.Context c){return revision;}}'''
files['com/shwan/quotaglass/QuotaHistoryStore.java'] = files['com/shwan/quotaglass/QuotaHistoryStore.java'].replace('return "test";', 'return Store.p(c).getString(ACCOUNT,"");')
files['android/content/SharedPreferences.java'] = files['android/content/SharedPreferences.java'].replace('private final Map', '''public interface OnSharedPreferenceChangeListener{void onSharedPreferenceChanged(SharedPreferences p,String k);}
 final java.util.List<OnSharedPreferenceChangeListener> listeners=new java.util.ArrayList<>();
 public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){listeners.add(l);}
 public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){listeners.remove(l);}
 public void fire(String key){for(OnSharedPreferenceChangeListener l:new java.util.ArrayList<>(listeners))l.onSharedPreferenceChanged(this,key);}
 private final Map''')
files['android/view/View.java'] = files['android/view/View.java'].replace('public void setMinHeight(int h)', 'public void setBackground(Object d){}public void setMinimumHeight(int h){minHeight=h;}public void setMinHeight(int h)')
files['android/view/View.java'] = files['android/view/View.java'].replace('public void setBackground(Object d){}', 'public void setBackground(Object d){}public void setBackgroundColor(int c){}')
files['com/shwan/quotaglass/GlassMaterial.java'] = files['com/shwan/quotaglass/GlassMaterial.java'].replace('interface Overlay', 'Runnable selectionTintChanged;void finishTint(){}DockAppearance.Selection selectionAppearance(){return DockAppearance.selection(new ThemeColors(new android.content.Context()),0);}interface Overlay')
files['android/view/ViewGroup.java'] = files['android/view/ViewGroup.java'].replace('public int getChildCount()', 'public void removeAllViews(){for(View v:children)v.parent=null;children.clear();}public int getChildCount()')
files['android/widget/LinearLayout.java'] = files['android/widget/LinearLayout.java'].replace('bottomMargin,leftMargin', 'bottomMargin,leftMargin,topMargin')
files['com/shwan/quotaglass/UiStyle.java'] = files['com/shwan/quotaglass/UiStyle.java'].replace('static int mode(', 'static Object round(int c,int r){return null;}static Object ripple(android.content.Context c,Object d,int r){return null;}static void touch(android.view.View v){}static int mode(')
files['android/view/View.java'] = files['android/view/View.java'].replace('public void invalidate(){}', 'public void invalidate(){}public float alpha=1;public void setAlpha(float a){alpha=a;}public boolean onKeyDown(int code,KeyEvent e){return false;}')
files['android/view/KeyEvent.java'] = '''package android.view;public class KeyEvent {public static final int KEYCODE_DPAD_LEFT=21,KEYCODE_DPAD_RIGHT=22,KEYCODE_MOVE_HOME=122,KEYCODE_MOVE_END=123;}'''
files['android/app/Dialog.java'] = '''package android.app;public class Dialog {public interface OnDismissListener{void onDismiss(Dialog d);}OnDismissListener listener;public void setOnDismissListener(OnDismissListener l){listener=l;}public boolean showing,dismissed;public void show(){showing=true;dismissed=false;}public void dismiss(){showing=false;dismissed=true;if(listener!=null)listener.onDismiss(this);}public boolean isShowing(){return showing;}}'''
files['android/app/AlertDialog.java'] = '''package android.app;import android.content.*;import android.view.*;public class AlertDialog extends Dialog {public View view;public String title;public void setTitle(CharSequence s){title=s.toString();}public static class Builder {View view;String title;public Builder(Context c){}public Builder setTitle(String s){title=s;return this;}public Builder setView(View v){view=v;return this;}public Builder setPositiveButton(String s,Object l){return this;}public AlertDialog create(){AlertDialog d=new AlertDialog();d.view=view;d.title=title;return d;}}}'''
files['android/widget/DatePicker.java'] = '''package android.widget;import android.content.*;public class DatePicker extends android.view.View {public long min,max;public DatePicker(Context c){super(c);}public void setMinDate(long n){min=n;}public void setMaxDate(long n){max=n;}}'''
files['android/app/DatePickerDialog.java'] = '''package android.app;import android.content.*;import android.widget.*;public class DatePickerDialog extends AlertDialog {public interface OnDateSetListener {void onDateSet(DatePicker view,int year,int month,int day);}final OnDateSetListener listener;final DatePicker picker;public DatePickerDialog(Context c,OnDateSetListener l,int year,int month,int day){listener=l;picker=new DatePicker(c);}public DatePicker getDatePicker(){return picker;}public void select(int y,int m,int d){listener.onDateSet(picker,y,m,d);}}'''
files['android/widget/ScrollView.java'] = '''package android.widget;import android.content.*;public class ScrollView extends FrameLayout {public ScrollView(Context c){super(c);}public void setFillViewport(boolean value){}}'''
files['com/shwan/quotaglass/UiStyle.java'] = files['com/shwan/quotaglass/UiStyle.java'].replace('static int mode(', 'static void prepare(android.app.AlertDialog d){}static int mode(')
files['android/content/DialogInterface.java'] = "package android.content;public interface DialogInterface {void dismiss();interface OnClickListener {void onClick(DialogInterface d,int which);}}"
files['android/app/Dialog.java'] = files['android/app/Dialog.java'].replace('class Dialog {','class Dialog implements android.content.DialogInterface {')
files['android/app/AlertDialog.java'] = files['android/app/AlertDialog.java'].replace('public View view;', 'public String[] items;public DialogInterface.OnClickListener choice;public void select(int which){choice.onClick(this,which);}public View view;').replace('View view;String title;', 'View view;String title;String[] items;DialogInterface.OnClickListener choice;public Builder setSingleChoiceItems(String[] values,int selected,DialogInterface.OnClickListener listener){items=values;choice=listener;return this;}public Builder setNegativeButton(String name,Object listener){return this;}').replace('d.view=view;d.title=title;', 'd.view=view;d.title=title;d.items=items;d.choice=choice;')
files['com/shwan/quotaglass/PlanUsageClient.java'] = """package com.shwan.quotaglass;import android.content.Context;import com.shwan.quotaglass.core.PlanUsage;import java.util.*;import java.util.function.Consumer;
class PlanUsageClient {
 enum Status {READY,AUTH,UNSUPPORTED,LIMITED,NETWORK,PAYLOAD,BUSY,CANCELLED}
 static class Outcome {final Status status;final PlanUsage data;final String owner;final long generation;Outcome(Status s,PlanUsage p,String owner,long generation){status=s;data=p;this.owner=owner;this.generation=generation;}}
 static List<Consumer<Outcome>> callbacks=new ArrayList<>();
 static void fetch(Context c,Consumer<Outcome> callback){callbacks.add(callback);}
 static boolean current(Context c,Outcome o){return o.owner.equals(Store.p(c).getString(QuotaHistoryStore.ACCOUNT,\"\"))&&o.generation==QueryState.generation(c);}
} """
files['com/shwan/quotaglass/ActivityUsageClient.java'] = Path('tests/v0423/ActivityUsageClientFixture.txt').read_text(encoding='utf-8')
files['android/view/View.java'] = files['android/view/View.java'].replace('IMPORTANT_FOR_ACCESSIBILITY_YES=1', 'IMPORTANT_FOR_ACCESSIBILITY_YES=1,IMPORTANT_FOR_ACCESSIBILITY_NO=2')
out=Path('build/v0420-ui-src')
for name, source in files.items():
 p=out/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(source,encoding='utf-8')
print('Generated explicit framework fixtures for V0.42.3 UI tests')
