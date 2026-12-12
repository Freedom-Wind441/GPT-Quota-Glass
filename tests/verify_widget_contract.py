from pathlib import Path
import xml.etree.ElementTree as E, zipfile, os, re
r=Path(__file__).resolve().parents[1];a='{http://schemas.android.com/apk/res/android}'
layouts=list((r/'res/layout').glob('widget_*.xml'));assert len(layouts)==20
with zipfile.ZipFile(Path(os.environ['ANDROID_SDK_ROOT'])/'platforms/android-36/android.jar') as sdk:
 for p in layouts:
  root=E.parse(p).getroot();assert root.get(a+'background')=='@drawable/widget_surface'
  assert root.get(a+'foreground')=='@drawable/widget_edge'
  for x in root.iter():
   assert b'android/widget/RemoteViews$RemoteView' in sdk.read('android/widget/'+x.tag+'.class'),(p,x.tag)
   if x.tag=='TextView':
    assert x.get(a+'autoSizeTextType')=='uniform' and x.get(a+'maxLines')=='1'
    assert x.get(a+'layout_height')!='wrap_content','auto-size needs host-measured bounds'
    assert int(x.get(a+'autoSizeMaxTextSize')[:-2])<=64,'readable cap'
    assert x.get(a+'fontFeatureSettings')=='tnum'
   if x.get(a+'id','').startswith('@+id/widget_group_'):assert x.get(a+'layout_height')=='match_parent'
   if x.get(a+'id','').startswith('@+id/widget_ring_') and x.tag=='ImageView':assert x.get(a+'scaleType')=='fitCenter'
src=(r/'src/com/shwan/quotaglass/QuotaWidget.java').read_text(encoding="utf-8")
assert all(x not in src for x in ['setTextViewTextSize','setViewLayoutHeight','setViewLayoutWidth'])
assert 'OPTION_APPWIDGET_SIZES' in src and 'OPTION_APPWIDGET_MIN_WIDTH' in src
assert 'percent(c, scope)' in src and 'newRequestArt(c,appearance)' in re.sub(r'\s+','',src)
assert 'new WidgetAppearance(c)' in src
preview=(r/'src/com/shwan/quotaglass/WidgetPreview.java').read_text(encoding="utf-8")
assert 'QuotaWidget.render(' in preview and 'QueryClient' not in preview
assert 'registerOnSharedPreferenceChangeListener' in preview and 'unregisterOnSharedPreferenceChangeListener' in preview
assert 'widget.setOnClickListener(null)' in preview
assert 'setImageLevel' in src and 'setImageTintList' in src and 'images.ring' not in src
for name in ['track','progress']:
 shape=E.parse(r/f'res/drawable/widget_ring_{name}.xml').getroot()
 assert shape.get(a+'fromDegrees')=='-90' and shape.get(a+'toDegrees')=='-90'
 assert shape.find('shape').get(a+'useLevel')==('true' if name=='progress' else 'false')
print('PASS 20 RemoteViews-native layouts: capped autosize, sharp text, numeric features, preview renderer reuse/lifecycle, launcher size list/bounds')
