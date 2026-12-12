from pathlib import Path
import os, subprocess, sys
root=Path(__file__).resolve().parents[2];os.chdir(root)
log=root/'docs/v0435';log.mkdir(exist_ok=True)
subprocess.run([sys.executable,'tests/v0434/generate.py'],check=True,stdout=subprocess.DEVNULL)
subprocess.run([sys.executable,'tests/host_support.py'],check=True)
package=root/'src/com/shwan/quotaglass'
names=['RingPolicy','QuotaHistoryChart','QuotaRecordsPage','QuotaAnalysisChart','QuotaAnalysisPage','PlanUsagePage','AccountUsagePage','ActivityUsagePage','ActivityUsageDateRow','ActivityUsageChart','ActivityUsageChartData','ActivityUsageFormat','AnalysisUi','AnalysisSession','AnalysisReadingState','ThemeColors','ColorPreferences','GlassLayout','GlassText','RecordsRangeSelector','GlassSegmentedControl','DockAppearance','GlassTransparency','DockSpring','SpringMotion','SwipeRoot','SwipePolicy']
sources=list((root/'build/v0420-ui-src').rglob('*.java'))+[package/(n+'.java') for n in names]+list((package/'core').glob('*.java'))
sources +=[package/('data/'+n+'.java') for n in ['LegacyQuotaMapper','PlanUsageParser','ActivityUsageParser']]
sources +=[root/p for p in ['tests/v0422/PlanUsageUiTest.java','tests/v0427/ActivityUsageUiTest.java','tests/v04211/AnalysisUiTest.java','tests/v04211/SessionReadingTest.java','tests/v0430/RewriteTest.java','tests/v0432/NumberBoundaryTest.java','tests/v0432/MeaningTest.java','tests/v0433/GlassAnalysisTest.java','tests/v0434/GestureContractTest.java','tests/v0434/TextActionTest.java','tests/v0435/SelectionPaintTest.java','tests/v04214/DateDetailTest.java','tests/v0430/ContinuityTest.java','tests/v04213/PreviewTree.java','tests/v0435/RewritePreview.java','tests/v04211/RequestStateTest.java','tests/v0430/AccountingRewriteTest.java','tests/v0430/TemporalRewriteTest.java','tests/v04212/TrendTest.java','tests/v04213/ChartLinkTest.java','tests/records-ui-host/RecordsUiTest.java','tests/history-chart-host/ChartTest.java','tests/v04212/TapJitterTest.java']]
output=root/'build/v0430-ui';output.mkdir(exist_ok=True)
jar=Path(os.environ.get('JSON_JAR','../toolchain/json.jar')).resolve()
r=subprocess.run(['java','com.sun.tools.javac.Main','--release','8','-encoding','UTF-8','-cp',str(jar),'-d',str(output),*map(str,sources)],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
(log/'compile.log').write_text(r.stdout, encoding="utf-8");print(r.stdout,end='');r.check_returncode()
failed=[]
for name in ['SelectionPaintTest','GestureContractTest','TextActionTest','GlassAnalysisTest','NumberBoundaryTest','MeaningTest']:
 r=subprocess.run(['java','-cp',str(output)+os.pathsep+str(jar),'com.shwan.quotaglass.'+name],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
 (log/(name+'.log')).write_text(r.stdout, encoding="utf-8");print(r.stdout,end='')
 if r.returncode:failed.append(name)
for case in ['default','source','cancel','readout','activity-a11y','concise','composition','local','local-a11y','local-review','percent','plot','archive']:
 r=subprocess.run(['java','-cp',str(output)+os.pathsep+str(jar),'com.shwan.quotaglass.RewriteTest',case],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
 (log/(case+'.log')).write_text(r.stdout, encoding="utf-8");print(r.stdout,end='')
 if r.returncode:failed.append(case)
r=subprocess.run(['java','-cp',str(output)+os.pathsep+str(jar),'com.shwan.quotaglass.ContinuityTest'],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
(log/'continuity.log').write_text(r.stdout, encoding="utf-8");print(r.stdout,end='')
if r.returncode:failed.append('continuity')
for name in ['RequestStateTest','AccountingRewriteTest','TemporalRewriteTest','RecordsUiTest','ChartTest']:
 r=subprocess.run(['java','-cp',str(output)+os.pathsep+str(jar),'com.shwan.quotaglass.'+name],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
 (log/(name+'.log')).write_text(r.stdout, encoding="utf-8");print(r.stdout,end='')
 if r.returncode:failed.append(name)
for mode in ['daily','large','local','plan','empty']:
 r=subprocess.run(['java','-cp',str(output)+os.pathsep+str(jar),'com.shwan.quotaglass.RewritePreview',mode],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
 (log/('preview-'+mode+'.log')).write_text(r.stdout, encoding="utf-8");print(r.stdout,end='')
 if r.returncode:failed.append('preview-'+mode)
for cls,args in [('TapJitterTest',[])]:
 r=subprocess.run(['java','-cp',str(output)+os.pathsep+str(jar),'com.shwan.quotaglass.'+cls,*args],text=True,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
 (log/(cls+'.log')).write_text(r.stdout, encoding="utf-8");print(r.stdout,end='')
 if r.returncode:failed.append(cls)
print('Failed cases:',failed)
sys.exit(bool(failed))
