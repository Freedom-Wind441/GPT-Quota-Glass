from pathlib import Path
import runpy
runpy.run_path('tests/v0426/generate.py')
r=Path('build/v0420-ui-src')
p=r/'android/view/View.java';s=p.read_text(encoding="utf-8").replace('public void setFocusable(boolean b){}','public boolean pressed;public void setPressed(boolean value){pressed=value;}protected void onVisibilityChanged(View v,int visible){}public void setFocusable(boolean b){}');p.write_text(s, encoding="utf-8")
p=r/'android/view/accessibility/AccessibilityNodeInfo.java';s=p.read_text(encoding="utf-8").replace('public void setClassName(String s){}','public String className;public RangeInfo range;public void setClassName(String s){className=s;}').replace('public void setRangeInfo(RangeInfo r){}','public void setRangeInfo(RangeInfo r){range=r;}').replace('public static final int RANGE_TYPE_INT=0;', 'public float min,max,value;public static final int RANGE_TYPE_INT=0;').replace('return new RangeInfo();','RangeInfo r=new RangeInfo();r.min=min;r.max=max;r.value=value;return r;');p.write_text(s, encoding="utf-8")
