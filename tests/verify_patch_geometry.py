"""Static geometry budget of production Slider + shared material, not native pixels."""
import sys
from pathlib import Path
sys.path.insert(0,str(Path.cwd()/"tests"))
from source_methods import source_text
from pathlib import Path
import re
r=Path(__file__).resolve().parents[1]
s=(r/'src/com/shwan/quotaglass/LiquidSlider.java').read_text(encoding="utf-8")
m=(r/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
pad=int(re.search(r'setPadding\(dp\((\d+)\)',s)[1]);height=int(re.search(r'setMinimumHeight\(dp\((\d+)\)',s)[1])
assert 'x-dp(26),cy-dp(16),x+dp(26),cy+dp(16)' in s
assert 'role==Role.THUMB?2.5f:1.2f' in m
cases=0;smallest=1e9
for density in [1,1.25,1.5,2,2.625,3,3.5,4]:
 dp=lambda x:int(x*density+.5)
 for width in [120,160,240,320,480]:
  for press in [i/10 for i in range(11)]:
   for progress in [i/20 for i in range(21)]:
    for rtl in [False,True]:
     t=1-progress if rtl else progress;x=dp(pad)+(dp(width)-2*dp(pad))*t
     expansion=2.5*density*press;stroke=.325*density
     margins=[x-dp(26)-expansion-stroke,dp(width)-x-dp(26)-expansion-stroke,
              dp(height)/2-dp(16)-expansion-stroke,dp(height)/2-dp(16)-expansion-2*density-stroke]
     assert min(margins)>=0,(density,width,press,progress,rtl,margins)
     smallest=min(smallest,min(margins));cases+=1
main=source_text(r/'src/com/shwan/quotaglass/MainActivity.java');body=main.split('void reserveWidgetViewport(')[1].split('ScrollView createContent')[0]
assert 'bottomMargin' not in body and 'dockHeight+36' in body and 'new FrameLayout.LayoutParams(-1,-1)' in body
print('PASS',cases,'endpoint/press/RTL/density geometric margins; min',round(smallest,2),'px; static, not Android execution.')
