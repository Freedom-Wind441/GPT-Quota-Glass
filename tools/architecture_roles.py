"""Compile-enforced ownership for legacy root-package classes; new classes require registration."""
from pathlib import Path
import json,re
ROOT=Path(__file__).resolve().parents[1];SRC=ROOT/'src/com/shwan/quotaglass'
PRESENTATION=set('MainActivity HomePage SettingsPage WizardPage AccountPage PageUi SettingsPages SettingsController SettingsReveal SettingsSelector SettingsRoutes FeaturePage QuotaAnalysisPage QuotaRecordsPage AccountUsagePage PlanUsagePage ActivityUsagePage PersonalizationPage SettingsSurfacePage QuotaStoragePage PrivacyPolicy'.split())
STORAGE=set('Store QuotaHistoryStore ClaudeHistoryStore GeminiStore SnapshotFile UiPreferences MiWidgetSnapshot AndroidQuotaCache'.split())
SECURITY=set('Vault ClaudeOrgVault Backup BackupRestore BackupConfig BackupCrypto BackupEnvelope InternalNavigation WebSessionCleanup'.split())
NETWORK=set('QueryClient ClaudeWebTransport ActivityUsageClient PlanUsageClient ClaudeWebEnvironment'.split())
PLATFORM=set('PlatformController PlatformRegistry AndroidPlatformSession CodexSession ClaudeSession GeminiSession ClaudeSnapshot CodexQuotaProvider CodexAccountBinding LoginActivity GeminiWebActivity ClaudeWebActivity ClaudeStatusActivity'.split())
RUNTIME=set('QueryJob ScheduleReceiver UsageObserver UiQueryTask QueryState MonitorRuntime MonitorSettings MonitorDiagnostics ClaudeResetJob ClaudeMonitor QuotaRecovery ConsumptionAlerts AlertPolicy LowAlerts'.split())
def classify(name):
 for role,items in [('presentation',PRESENTATION),('storage',STORAGE),('security',SECURITY),('network',NETWORK),('platform',PLATFORM),('runtime',RUNTIME)]:
  if name in items:return role
 if any(word in name for word in ('Widget','Surface','HyperOs','Capsule','Notification')):return 'system-adapter'
 return 'ui-policy'
def code(text):
 return re.sub(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//[^\n]*|/\*.*?\*/',' ',text,flags=re.S)
def verify():
 roles=json.loads((ROOT/'tools/architecture-roles.json').read_text(encoding='utf-8'))
 files={p.stem:p for p in SRC.glob('*.java')};assert set(files)==set(roles),'Every root-package class must have an explicit owner'
 for name,path in files.items():
  body=code(path.read_text(encoding='utf-8'));role=roles[name]
  if role=='presentation':
   assert not re.search(r'\b(?:SQLiteDatabase|HttpsURLConnection|HttpURLConnection|Socket)\b|\bVault\.(?:save|stageSession|get)\s*\(',body),(name,'presentation crosses storage/transport/secret boundary')
  if re.search(r'\bSQLiteDatabase\b',body):assert role=='storage',(name,'SQLite owner')
  if re.search(r'\b(?:HttpsURLConnection|HttpURLConnection)\b',body):assert role=='network',(name,'network owner')
  if re.search(r'\bVault\.(?:save|stageSession)\s*\(',body):assert name in ('LoginActivity','BackupRestore'),(name,'credential writer')
 print('PASS root ownership and boundary rules:',len(files),'classes')
if __name__=='__main__':verify()
