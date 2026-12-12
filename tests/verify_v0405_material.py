"""Production lens preparation/state methods + actual window policy; no AGSL/GPU execution."""
from pathlib import Path
import runpy, subprocess
root=Path(__file__).resolve().parents[1]
helper=runpy.run_path(str(root/'tests/verify_v0404.py'))
method=helper['method']; source=(root/'src/com/shwan/quotaglass/GlassMaterial.java').read_text(encoding="utf-8")
base=root/'build/v0405-material-src';out=root/'build/v0405-material'
files={
'android/graphics/RuntimeShader.java':'''package android.graphics;public class RuntimeShader{public static int creates,failAt;public RuntimeShader(String source){creates++;if(creates==failAt)throw new IllegalArgumentException("shader initialization");}}''',
'android/graphics/RenderNode.java':'package android.graphics;public class RenderNode{public RenderNode(String name){}}',
'android/util/Log.java':'package android.util;public class Log{public static int w(String a,String b,Throwable t){return 0;}}',
}
for p in (root/'tests/appearance-host/src').rglob('*.java'):
    files[str(p.relative_to(root/'tests/appearance-host/src'))]=p.read_text(encoding="utf-8")
files['com/shwan/quotaglass/MaterialStateProbe.java']='''package com.shwan.quotaglass;import android.os.Build;import android.graphics.*;
class MaterialStateProbe{enum Role{CARD,SELECTION}Role role;AppearanceState appearance;int appearanceEpoch=-1;boolean renderFailed,lensAttempted;float lastW;
RuntimeShader lens,highlight,tabsLens;RenderNode tabsSample;static final String LENS="lens",HIGHLIGHT="highlight";
MaterialStateProbe(AppearanceState state,Role role){appearance=state;this.role=role;}
'''+ '\n'.join(method(source,s) for s in ['private boolean lensAllowed()','private void syncAppearance()','private void reportFailure(boolean sampling)','private void prepareLens()', 'boolean supportsLens()'])+'\n}'
files['com/shwan/quotaglass/MaterialStateTest.java']='''package com.shwan.quotaglass;import android.content.*;import android.os.Build;import android.graphics.*;import java.lang.reflect.*;
public class MaterialStateTest{
static int checks;static void check(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}static void call(MaterialStateProbe p,String name,Object...args)throws Exception{Method m=MaterialStateProbe.class.getDeclaredMethod(name,args.length==0?new Class<?>[]{}:new Class<?>[]{boolean.class});m.setAccessible(true);m.invoke(p,args);}
public static void main(String[] args)throws Exception{
 for(int failAt=1;failAt<=3;failAt++){
  Build.VERSION.SDK_INT=36;SharedPreferences prefs=new SharedPreferences();AppearancePreferences.initialize(prefs);int[] notices={0};AppearanceState state=new AppearanceState(prefs,()->notices[0]++);java.util.Map<String,?> before=prefs.getAll();
  MaterialStateProbe p=new MaterialStateProbe(state,MaterialStateProbe.Role.SELECTION);RuntimeShader.creates=0;RuntimeShader.failAt=failAt;
  call(p,"syncAppearance");check(RuntimeShader.creates==0,"no constructor/policy shader work");call(p,"prepareLens");
  check(state.config.path==1&&notices[0]==1&&p.lens==null&&p.highlight==null&&p.tabsLens==null,"partial initialization discarded consistently");
  for(int i=0;i<100;i++){call(p,"syncAppearance");call(p,"prepareLens");}
  check(RuntimeShader.creates==failAt&&prefs.getAll().equals(before),"no repeated initialization or persisted downgrade");
  state.refresh(true);RuntimeShader.failAt=0;call(p,"syncAppearance");call(p,"prepareLens");
  check(state.config.path==2&&p.lens!=null&&p.highlight!=null&&p.tabsLens!=null,"bounded recovery prepares all resources");
  int creates=RuntimeShader.creates;call(p,"prepareLens");check(RuntimeShader.creates==creates,"normal calls reuse resources");
  state.failed(state.epoch,true);check(!p.supportsLens()&&p.renderFailed,"composition checks effective generation before clipping labels");state.refresh(true);call(p,"syncAppearance");call(p,"prepareLens");check(p.supportsLens(),"foreground lens capability restored before composition");
  AppearancePreferences.choose(prefs,2);state.refresh(false);call(p,"reportFailure",true);
  check(state.config.material==1&&!state.degraded(),"old material failure cannot replace newer manual choice");
  call(p,"syncAppearance");call(p,"prepareLens");check(RuntimeShader.creates==creates,"non-liquid target does not initialize lens");
 }
 Build.VERSION.SDK_INT=31;SharedPreferences prefs=new SharedPreferences();AppearancePreferences.initialize(prefs);AppearanceState state=new AppearanceState(prefs,()->{});MaterialStateProbe p=new MaterialStateProbe(state,MaterialStateProbe.Role.SELECTION);RuntimeShader.creates=0;call(p,"syncAppearance");call(p,"prepareLens");check(RuntimeShader.creates==0&&state.config.material==0&&state.config.path==1,"legacy API compatible liquid without unsupported shader work");
 System.out.println("PASS production lens lifecycle "+checks+" assertions; extracted production methods, no full drawFrame/GPU claim");
}}
'''
for name,content in files.items():
    p=base/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content, encoding="utf-8")
out.mkdir(parents=True,exist_ok=True)
sources=list(base.rglob('*.java'))+[root/'tests/safety-host/src/android/content/SharedPreferences.java']+[root/'src/com/shwan/quotaglass'/f'{n}.java' for n in ['AppearanceState','AppearancePreferences','AppearancePolicy']]
subprocess.run(['java','-jar',str(root.parent/'toolchain/ecj.jar'),'-source','8','-target','8','-proc:none','-d',str(out),*map(str,sources)],check=True)
subprocess.run(['java','-cp',str(out),'com.shwan.quotaglass.MaterialStateTest'],check=True)
