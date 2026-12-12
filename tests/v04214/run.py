"""Portable host verification. Real production classes; explicit Android/HTTP fixtures only."""
from pathlib import Path
import ast
import os
import subprocess
import sys

root = Path(__file__).resolve().parents[2]
os.chdir(root)
json_jar = Path(os.environ.get('JSON_JAR', 'build/tools/json.jar' if Path('build/tools/json.jar').exists() else '../toolchain/json.jar')).resolve()
log_dir = root / 'docs/v04214'
log_dir.mkdir(exist_ok=True)


def run(args, name):
    result = subprocess.run(list(map(str, args)), stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    (log_dir / (name + '.log')).write_text(result.stdout, encoding="utf-8")
    print(result.stdout, end='')
    result.check_returncode()


def compile_run(sources, directory, tests):
    output = root / 'build' / directory
    output.mkdir(parents=True, exist_ok=True)
    run(['java', 'com.sun.tools.javac.Main', '--release', '8', '-encoding', 'UTF-8', '-cp', json_jar,
         '-d', output, *sources], directory + '-compile')
    for test in tests:
        run(['java', '-cp', str(output) + os.pathsep + str(json_jar), test], test.rsplit('.', 1)[-1])


run([sys.executable, 'tests/v04214/generate.py'], 'ui-fixtures')
package = root / 'src/com/shwan/quotaglass'
ui_names = ['QuotaHistoryChart', 'QuotaRecordsPage', 'QuotaAnalysisChart', 'QuotaAnalysisPage', 'PlanUsagePage',
            'AccountUsagePage', 'ActivityUsagePage', 'ActivityUsageDateRow', 'ActivityUsageChart', 'ActivityUsageChartData', 'ActivityUsageFormat', 'AnalysisUi', 'AnalysisSession', 'AnalysisReadingState', 'ThemeColors',
            'ColorPreferences', 'GlassLayout', 'GlassText', 'RecordsRangeSelector', 'GlassSegmentedControl',
            'DockAppearance', 'GlassTransparency', 'DockSpring', 'SwipeRoot', 'SwipePolicy']
sources = list((root / 'build/v0420-ui-src').rglob('*.java'))
sources += [package / (name + '.java') for name in ui_names] + list((package / 'core').glob('*.java'))
sources += [package / ('data/' + name + '.java') for name in ['LegacyQuotaMapper', 'PlanUsageParser', 'ActivityUsageParser']]
sources += [root / name for name in ['tests/records-ui-host/RecordsUiTest.java', 'tests/v04211/AnalysisUiTest.java',
            'tests/v0422/PlanUsageUiTest.java', 'tests/v0427/ActivityUsageUiTest.java',
            'tests/v04211/SessionReadingTest.java', 'tests/v0424/ActivityUsageFormatTest.java', 'tests/v04213/HierarchyTest.java', 'tests/v04213/PreviewTree.java', 'tests/v04213/ChartLinkTest.java', 'tests/v04211/AccountingUiTest.java', 'tests/v04211/TemporalUiTest.java', 'tests/v04211/RequestStateTest.java', 'tests/v04211/OrganizationTest.java', 'tests/v04211/LayoutProbe.java', 'tests/v04212/TrendTest.java', 'tests/v04212/TapJitterTest.java', 'tests/v04212/TrendPreview.java', 'tests/v04214/ReadabilityTest.java', 'tests/v04214/DateDetailTest.java']]
compile_run(sources, 'v0427-ui', ['com.shwan.quotaglass.' + name for name in
            ['ReadabilityTest', 'DateDetailTest', 'TrendTest', 'TapJitterTest', 'TrendPreview', 'OrganizationTest', 'RequestStateTest', 'RecordsUiTest', 'AnalysisUiTest', 'HierarchyTest', 'PreviewTree', 'ActivityUsageFormatTest', 'ChartLinkTest', 'AccountingUiTest', 'TemporalUiTest', 'LayoutProbe']])

# Reuse fixture declarations, without running the old Windows-specific runner.
tree = ast.parse((root / 'tests/v0423/run-client.py').read_text(encoding="utf-8"))
files = next(ast.literal_eval(node.value) for node in tree.body if isinstance(node, ast.Assign)
             and any(isinstance(target, ast.Name) and target.id == 'files' for target in node.targets))
fixture_root = root / 'build/v0427-client-src'
for name, text in files.items():
    path = fixture_root / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
sources = list(fixture_root.rglob('*.java')) + [package / path for path in
          ['PlanUsageClient.java', 'core/PlanUsage.java', 'data/PlanUsageParser.java',
           'ActivityUsageClient.java', 'core/ActivityUsage.java', 'data/ActivityUsageParser.java']]
sources += [root / 'tests/v0422/PlanUsageClientTest.java', root / 'tests/v0423/ActivityUsageClientTest.java',
            root / 'tests/v0424/ActivityUsageRequestTest.java']
compile_run(sources, 'v0427-client', ['com.shwan.quotaglass.PlanUsageClientTest', 'com.shwan.quotaglass.ActivityUsageClientTest',
                                  'com.shwan.quotaglass.ActivityUsageRequestTest'])

run([sys.executable, 'tests/text-host/generate.py'], 'text-fixtures')
sources = list((root / 'build/text-host-src').rglob('*.java'))
sources += [package / 'UiStrings.java', package / 'SystemTextMetrics.java', root / 'tests/text-host/TextTest.java']
compile_run(sources, 'v0427-text', ['com.shwan.quotaglass.TextTest'])

# Domain accounting executes without Android or application classes.
compile_run(list((package / 'core').glob('*.java')) + [package / 'data/ActivityUsageParser.java',
            root / 'tests/v0428/AccountingTest.java'], 'v0428-accounting', ['AccountingTest'])

compile_run(list((package / 'core').glob('*.java')) + [package / 'data/ActivityUsageParser.java', root / 'tests/v0429/TemporalTest.java'], 'v0429-time', ['TemporalTest'])
