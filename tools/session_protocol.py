from pathlib import Path
import re
ROOT=Path(__file__).resolve().parents[1];S=ROOT/'src/com/shwan/quotaglass'
def end(source,start):
 pattern=re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//[^\n]*|/\*.*?\*/|[{}]',re.S);depth=0
 for match in pattern.finditer(source,start):
  if match[0]=='{':depth+=1
  elif match[0]=='}':
   depth-=1
   if depth==0:return match.end()
 raise ValueError('Unclosed block')
(S/'AndroidPlatformSession.java').write_text('''package com.shwan.quotaglass;
import android.content.Intent;import android.os.Bundle;import com.shwan.quotaglass.core.PlatformSession;
/** Android result/state boundary. Register request identity and factory in PlatformRegistry. */
public interface AndroidPlatformSession extends PlatformSession {
 default boolean activityResult(int result,Intent data){return false;}
 default void saveState(Bundle state){}
 default void restoreState(Bundle state){restore();}
}
''',encoding='utf-8')
p=S/'PlatformController.java';text=p.read_text(encoding='utf-8');a=text.index('    boolean result(');start=text.index('{',a);stop=end(text,start);body=text[start+1:stop-1]
gemStart=body.index('if (request == GEMINI_REQUEST)');gemOpen=body.index('{',gemStart);gemEnd=end(body,gemOpen);gemBody=body[gemOpen+1:gemEnd-1];claudeBody=body[gemEnd:]
claudeBody=re.sub(r'if\s*\(request\s*==\s*CLAUDE_REQUEST\)\s*claudePending\s*=\s*false;', 'claudePending=false;',claudeBody)
claudeBody=re.sub(r'if\s*\(request\s*==\s*CLAUDE_REQUEST\s*&&','if (',claudeBody)
claudeBody=re.sub(r'return\s+request\s*==\s*CLAUDE_REQUEST\s*;', 'return true;',claudeBody)
fields=['geminiPending','geminiReading','geminiFailure','geminiRequestGeneration','claudePending','claudeHome','claudeOrgId','claudeBinding','claudeHistory','claudeHistoryError','claudeRequestGeneration']
imports='\n'.join(re.findall(r'^import [^;]+;',text,re.M))
for name,handler in [('GeminiSession',gemBody),('ClaudeSession',claudeBody)]:
 for field in fields:handler=re.sub(r'(?<![.\w])'+field+r'\b','host.platforms.'+field,handler)
 handler=handler.replace('activityHost.','host.')
 p2=S/(name+'.java');part=p2.read_text(encoding='utf-8').replace('implements PlatformSession','implements AndroidPlatformSession');i=part.index(';')+1;part=part[:i]+'\n'+imports+'\n'+part[i:];at=part.rfind('}');part=part[:at]+'''    public boolean activityResult(int result,android.content.Intent data){'''+handler+'    }\n'+part[at:];p2.write_text(part,encoding='utf-8')
text=text[:a]+'''    private final java.util.Map<String,AndroidPlatformSession> sessions=new java.util.HashMap<>();
    AndroidPlatformSession session(String id){PlatformRegistry.Definition definition=PlatformRegistry.definition(id);AndroidPlatformSession current=sessions.get(definition.id);if(current==null){current=definition.factory.apply(activityHost);sessions.put(definition.id,current);}return current;}
    boolean result(int request,int result,android.content.Intent data){for(PlatformRegistry.Definition definition:PlatformRegistry.ALL)if(definition.requestCode>=0&&definition.requestCode==request)return session(definition.id).activityResult(result,data);return false;}
    void restoreSessions(android.os.Bundle state){for(PlatformRegistry.Definition definition:PlatformRegistry.ALL)session(definition.id).restoreState(state==null?null:state.getBundle("platform.session."+definition.id));}
    void saveSessions(android.os.Bundle state){for(PlatformRegistry.Definition definition:PlatformRegistry.ALL){android.os.Bundle own=new android.os.Bundle();session(definition.id).saveState(own);state.putBundle("platform.session."+definition.id,own);}}
''' +text[stop:];p.write_text(text,encoding='utf-8')
p=S/'CodexSession.java';p.write_text(p.read_text(encoding='utf-8').replace('implements PlatformSession','implements AndroidPlatformSession'),encoding='utf-8')
p=S/'PlatformRegistry.java';text=p.read_text(encoding='utf-8').replace('Function<MainActivity, PlatformSession>','Function<MainActivity, AndroidPlatformSession>');text=text.replace('final int route, icon;','final int route, icon;\n        final int requestCode;')
# The result identity is stable metadata. Adding a provider does not add an Activity/controller branch.
text=text.replace('''            this.route = route;''','''            this.route = route;this.requestCode=route==1001?PlatformController.CLAUDE_REQUEST:route==1002?PlatformController.GEMINI_REQUEST:-1;''')
text=text.replace('''        return definition(id).factory.apply(host);''','''        return host.platforms.session(id);''');p.write_text(text,encoding='utf-8')
# Public last-success cache is credential-free and independently owned by the Claude process.
(S/'ClaudeSnapshot.java').write_text('''package com.shwan.quotaglass;
import android.content.Context;import com.shwan.quotaglass.core.ClaudeReading;import org.json.JSONObject;
final class ClaudeSnapshot {
 private static final String FILE="claude-current-v1.json";
 static void save(Context context,String organizationId,ClaudeReading reading){try{SnapshotFile.write(context,FILE,new JSONObject().put("organization_id",organizationId).put("organization",reading.organization).put("five",reading.fiveUsed).put("week",reading.weekUsed).put("five_reset",reading.fiveReset).put("week_reset",reading.weekReset).put("observed",reading.observedAt).toString());}catch(Exception failure){Diagnostics.failure("claude-snapshot-write",failure);}}
 static void clear(Context context){try{SnapshotFile.write(context,FILE,"");}catch(Exception failure){Diagnostics.failure("claude-snapshot-clear",failure);}}
 static void restore(MainActivity host){if(host.platforms.claudePending||host.platforms.claudeHome.reading!=null)return;try{String raw=SnapshotFile.read(host,FILE);if(raw.isEmpty())return;JSONObject object=new JSONObject(raw);ClaudeReading reading=ClaudeReading.create(object.optString("organization"),object.optDouble("five",-1),object.optDouble("week",-1),object.optLong("five_reset",0),object.optLong("week_reset",0),object.optLong("observed",0));String id=object.optString("organization_id");if(reading!=null&&id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")){host.platforms.claudeHome=host.platforms.claudeHome.apply(false,reading,com.shwan.quotaglass.core.ClaudeHomeState.Error.NONE);host.platforms.claudeOrgId=id;}}catch(Exception failure){Diagnostics.failure("claude-snapshot-read",failure);}}
 private ClaudeSnapshot(){}}
''',encoding='utf-8')
p=S/'ClaudeSession.java';text=p.read_text(encoding='utf-8').replace('''    public void restore() {
        host.refreshQuotaPresentation();
    }''','''    public void restore(){ClaudeSnapshot.restore(host);}''');p.write_text(text,encoding='utf-8')
p=S/'GeminiSession.java';text=p.read_text(encoding='utf-8').replace('''        host.platforms.geminiReading = GeminiStore.published(host);''','''        if(new java.io.File(host.getNoBackupFilesDir(),"gemini-current-v1.json").exists())host.platforms.geminiReading = GeminiStore.published(host);''');p.write_text(text,encoding='utf-8')
p=S/'ClaudeWebActivity.java';text=p.read_text(encoding='utf-8');needle='''                setResult(RESULT_OK, resultData);''';assert needle in text;text=text.replace(needle,'''                ClaudeSnapshot.save(this,o.id,reading);
'''+needle,1);text=text.replace('''    private void invalidateReturnedReading() {''','''    private void invalidateReturnedReading() {
        ClaudeSnapshot.clear(this);''');p.write_text(text,encoding='utf-8')
p=S/'MainActivity.java';text=p.read_text(encoding='utf-8').replace('''        handleLiveIntent(getIntent());''','''        platforms.restoreSessions(state);
        handleLiveIntent(getIntent());''',1)
match=re.search(r'protected void onSaveInstanceState\(Bundle (\w+)\) \{',text);assert match
text=text[:match.end()]+'\n        platforms.saveSessions('+match[1]+');'+text[match.end():];p.write_text(text,encoding='utf-8')
print('Result dispatch and saved-state hooks are registered, platform-specific parsing moved to adapters')
