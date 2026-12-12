"""Run the original optical/lifecycle cases with four tabs, plus every four-tab drag target."""
from pathlib import Path
import subprocess, os, shutil
root=Path(__file__).resolve().parents[2]
os.chdir(root)
scope={'__file__':str(root/'tests/dock-host/generate.py')}
source=(root/'tests/dock-host/generate.py').read_text(encoding='utf-8')
exec(source.split('for name,data in files.items():')[0],scope)
files=scope['files']
files['com/shwan/quotaglass/R.java']=files['com/shwan/quotaglass/R.java'].replace('nav_quota,', 'nav_analysis,nav_quota,')
test=files['com/shwan/quotaglass/DockHostTest.java']
test=test.replace('selected<3','selected<NavigationTabs.COUNT')
extra='''
  for(int tab=0;tab<NavigationTabs.COUNT;tab++) {
   final int[] committed={-1};Context c4=new Context();
   GlassDock four=new GlassDock(c4,new BackdropContent(c4),0,0,n->committed[0]=n);
   FrameLayout host=new FrameLayout(c4);host.addView(four);four.setSize(328,68);
   LinearLayout row=(LinearLayout)field(four,"items");check(row.getChildCount()==4,"four visible tabs");
   float x=6+(328-12)/4f*(tab+.5f);
   four.dispatchTouchEvent(e(0,45));four.dispatchTouchEvent(e(2,125));four.dispatchTouchEvent(e(2,x));four.dispatchTouchEvent(e(1,x));
   check(committed[0]==tab,"drag reaches every four-tab destination");
   four.preview(-4);check((Float)field(four,"position")==0,"left edge clamp");
   four.preview(8);check((Float)field(four,"position")==3,"right edge clamp");
  }
'''
marker='  InteractionMotion.enabled=false;'
test=test.replace(marker,extra+marker,1)
files['com/shwan/quotaglass/DockHostTest.java']=test
out=root/'build/v0420-dock-src'
for name,text in files.items():
 p=out/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text,encoding='utf-8')
java=Path(os.environ['JAVA_HOME'])/'bin' if os.environ.get('JAVA_HOME') else Path(shutil.which('javac')).parent
classes=root/'build/v0420-dock';classes.mkdir(exist_ok=True)
sources=list(out.rglob('*.java'))+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ('GlassDock','DockSpring','NavigationTabs')]
subprocess.run([str(java/'javac.exe'),'--release','8','-Xlint:-options','-encoding','UTF-8','-d',str(classes),*map(str,sources)],check=True)
subprocess.run([str(java/'java.exe'),'-cp',str(classes),'com.shwan.quotaglass.DockHostTest'],check=True)
