from pathlib import Path
import runpy
runpy.run_path('tests/v0432/generate.py')
# Record drawable identity rather than silently dropping setBackground calls.
p=Path('build/v0420-ui-src/android/view/View.java');s=p.read_text(encoding="utf-8").replace('public void setBackground(Object d){}public void setBackgroundColor(int c){}','public Object background;public Object getBackground(){return background;}public void setBackground(Object d){background=d;}public void setBackgroundColor(int c){background=Integer.valueOf(c);}')
p.write_text(s, encoding="utf-8")
p=Path('build/v0420-ui-src/com/shwan/quotaglass/GlassMaterial.java');s=p.read_text(encoding="utf-8").replace('static void attach(View v,Role r,int radius){}','static class Surface {Role role;int radius;ThemeColors colors;Surface(Role r,int n){role=r;radius=n;}}static void attach(View v,Role r,int radius){v.setBackground(new Surface(r,radius));}')
s=s.replace('static void palette(View v,ThemeColors c){}','static void palette(View v,ThemeColors c){if(v.getBackground() instanceof Surface)((Surface)v.getBackground()).colors=c;}')
p.write_text(s, encoding="utf-8")
p=Path('build/v0420-ui-src/com/shwan/quotaglass/MainActivity.java');p.write_text(p.read_text(encoding="utf-8").replace('V0.43.2','V0.43.3'), encoding="utf-8")
