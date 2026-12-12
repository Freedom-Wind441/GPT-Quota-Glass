from pathlib import Path
import re
ROOT=Path(__file__).resolve().parents[1];S=ROOT/'src/com/shwan/quotaglass'
def put(name,text):(S/name).write_text(text,encoding='utf-8')
def end(source,start):
 pattern=re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//[^\n]*|/\*.*?\*/|[{}]',re.S);depth=0
 for match in pattern.finditer(source,start):
  if match[0]=='{':depth+=1
  elif match[0]=='}':
   depth-=1
   if depth==0:return match.end()
 raise ValueError('Unclosed Java block')
# The controller owns receipt parsing and launch state, instead of the Activity.
p=S/'MainActivity.java';text=p.read_text();a=text.index('        if (request == platforms.GEMINI_REQUEST)',text.index('protected void onActivityResult'));b=text.index('        if ((request == 71',a)
body=text[a:b].replace('platforms.','').replace('RESULT_OK','android.app.Activity.RESULT_OK').replace('!wizard','!activityHost.wizard').replace('render();','activityHost.render();').replace('return;','return true;')
body=body.replace('&& claudePending','');body='        if(request==CLAUDE_REQUEST)claudePending=false;\n'+body
# Cancellation is not an explicit account disconnect on either platform.
a2=body.index('            claudeHome = claudeHome.clear();');b2=body.index('            if (!activityHost.wizard)',a2);body=body[:a2]+body[b2:]
controller=S/'PlatformController.java';ct=controller.read_text();ct=ct[:ct.rfind('}')]+'''    boolean result(int request,int result,android.content.Intent data){
'''+body+'''        return request==CLAUDE_REQUEST;
    }
}
''';controller.write_text(ct,encoding='utf-8');text=text[:a]+'''        if(platforms.result(request,result,data))return;
'''+text[b:];p.write_text(text,encoding='utf-8')
put('core/PlatformSession.java','''package com.shwan.quotaglass.core;
/** UI-owned commands; restore is local and never initiates a remote query. */
public interface PlatformSession {String id();String title();void login();void read();void clear();void restore();}
''')
put('CodexSession.java','''package com.shwan.quotaglass;
import com.shwan.quotaglass.core.PlatformSession;
final class CodexSession implements PlatformSession {
 private final MainActivity host;CodexSession(MainActivity host){this.host=host;}
 public String id(){return "codex";}public String title(){return "ChatGPT / Codex";}
 public void login(){host.login();}public void read(){host.query();}
 public void clear(){ScheduleReceiver.stop(host);Vault.clear(host);android.webkit.CookieManager.getInstance().removeAllCookies(removed->{android.webkit.CookieManager.getInstance().flush();WebSessionCleanup.clear(host,null);});Surfaces.refresh(host);}
 public void restore(){host.refreshQuotaPresentation();}}
''')
put('ClaudeSession.java','''package com.shwan.quotaglass;
import com.shwan.quotaglass.core.PlatformSession;
final class ClaudeSession implements PlatformSession {
 private final MainActivity host;ClaudeSession(MainActivity host){this.host=host;}
 public String id(){return "claude";}public String title(){return "Claude";}
 public void login(){host.openClaude(true);}public void read(){host.openClaude(false);}
 public void clear(){host.platforms.launchClaude(host.platforms.claudeIntent().putExtra("disconnect",true));}
 public void restore(){host.refreshQuotaPresentation();}}
''')
put('GeminiSession.java','''package com.shwan.quotaglass;
import com.shwan.quotaglass.core.PlatformSession;
final class GeminiSession implements PlatformSession {
 private final MainActivity host;GeminiSession(MainActivity host){this.host=host;}
 public String id(){return "gemini";}public String title(){return "Gemini";}
 public void login(){host.launchGemini(true,false);}public void read(){host.prefs().edit().putString("active_platform","gemini").apply();host.launchGemini(false,false);}
 public void clear(){host.platforms.launchGeminiCommand(true);}
 public void restore(){host.platforms.geminiReading=GeminiStore.published(host);}}
''')
# Per-platform account controls keep their existing presentation, and are composed in the registry.
p=S/'AccountPage.java';text=p.read_text();a=text.index('    static void account(');start=text.index('{',a);stop=end(text,start)-1;first=text.index('        if (activityHost.isGemini())',start)
rest=text[first:stop];ga=rest.index('{');ge=end(rest,ga);gemini=rest[ga+1:ge-1].replace('            return;','')
ca=rest.index('{',ge);ce=end(rest,ca);claude=rest[ca+1:ce-1].replace('            return;','');codex=rest[ce:]
header='''    static void account(MainActivity activityHost){
        activityHost.accountGroup("账户与平台","",17);
        for(PlatformRegistry.Definition definition:PlatformRegistry.ALL)
            activityHost.row(activityHost.page,definition.name,definition.status.apply(activityHost),()->{
                activityHost.prefs().edit().putString("active_platform",definition.id).apply();activityHost.render();});
        activityHost.platforms.definition().account.render(activityHost);
    }
'''
text=text[:a]+header+text[stop+1:];at=text.rfind('}');text=text[:at]+'''    static void gemini(MainActivity activityHost){'''+gemini+'''}
    static void claude(MainActivity activityHost){'''+claude+'''}
    static void codex(MainActivity activityHost){'''+codex+'''}
'''+text[at:]
a=text.index('ScheduleReceiver.stop(activityHost);');b=text.index('activityHost.render();',a);text=text[:a]+'''PlatformRegistry.session(activityHost,"codex").clear();
                    '''+text[b:];p.write_text(text,encoding='utf-8')
put('PlatformRegistry.java','''package com.shwan.quotaglass;
import com.shwan.quotaglass.core.PlatformSession;import java.util.*;import java.util.function.Function;
/** One compile-time composition point for sessions, UI projections, routes and account controls. */
final class PlatformRegistry {
 interface Renderer {void render(MainActivity host);}
 static final List<Definition> ALL=Collections.unmodifiableList(Arrays.asList(
  new Definition("codex","ChatGPT / Codex",1000,R.drawable.platform_openai,false,CodexSession::new,MainActivity::overview,MainActivity::recordsPage,h->h.page.addView(new QuotaAnalysisPage(h)),AccountPage::codex,h->QuotaText.connectionStatus(Store.snapshot(h,System.currentTimeMillis()).account.authentication)),
  new Definition("claude","Claude",1001,R.drawable.platform_claude,false,ClaudeSession::new,MainActivity::claudeOverview,MainActivity::claudeRecordsPage,h->h.claudeEmpty("暂无分析"),AccountPage::claude,h->h.platforms.claudeHome.reading==null?"—":h.platforms.claudeHome.reading.organization),
  new Definition("gemini","Gemini",1002,R.drawable.platform_gemini,true,GeminiSession::new,MainActivity::geminiOverview,PlatformRegistry::geminiRecords,h->h.page.addView(h.text("Gemini · 暂无分析",16,h.muted)),AccountPage::gemini,h->h.platforms.geminiReading==null?"未连接":h.platforms.geminiReading.account)));
 static Definition definition(String id){for(Definition item:ALL)if(item.id.equals(id))return item;return ALL.get(0);}
 static PlatformSession session(MainActivity host,String id){return definition(id).factory.apply(host);}
 private static void geminiRecords(MainActivity host){host.page.addView(host.text("Gemini · 用量记录",18,host.fg));host.button(host.page,"查看 Gemini 记录",()->host.launchGemini(false,true));}
 static final class Definition implements FeatureModule {
  final String id,name;final int route,icon;final boolean shortcut;final Function<MainActivity,PlatformSession> factory;final Function<MainActivity,String> status;final Renderer home,records,analysis,account;
  Definition(String id,String name,int route,int icon,boolean shortcut,Function<MainActivity,PlatformSession> factory,Renderer home,Renderer records,Renderer analysis,Renderer account,Function<MainActivity,String> status){this.id=id;this.name=name;this.route=route;this.icon=icon;this.shortcut=shortcut;this.factory=factory;this.home=home;this.records=records;this.analysis=analysis;this.account=account;this.status=status;}
  public String id(){return "platform."+id;}public String title(){return name;}public int route(){return route;}public Placement placement(){return Placement.ACCOUNT;}
  public void settings(FeatureUi ui){ui.heading(name);ui.platformSession(id);}
 }
 private PlatformRegistry(){}
}
''')
p=S/'FeatureModule.java';p.write_text(p.read_text().replace('DISPLAY, UPDATES','DISPLAY, UPDATES, ACCOUNT'),encoding='utf-8')
p=S/'FeatureUi.java';p.write_text(p.read_text().replace('    void pinWidget();','    void pinWidget();\n    default void platformSession(String id){}'),encoding='utf-8')
p=S/'FeaturePage.java';p.write_text(p.read_text().replace('    public void pinWidget()','''    public void platformSession(String id){
        com.shwan.quotaglass.core.PlatformSession session=PlatformRegistry.session(activity,id);
        action("连接账户",session::login);action("刷新额度",session::read);
        action("退出连接",()->UiStyle.show(activity.dialogBuilder().setTitle("退出账户？").setNegativeButton("取消",null).setPositiveButton("退出",(dialog,which)->{if(active())session.clear();})));
    }
    public void pinWidget()'''),encoding='utf-8')
p=S/'AppFeatures.java';text=p.read_text();assert 'new Display(7, "live", "流体云", "flash")))'in text;text=text.replace('new Display(7, "live", "流体云", "flash")))','new Display(7, "live", "流体云", "flash"),PlatformRegistry.ALL.get(0),PlatformRegistry.ALL.get(1),PlatformRegistry.ALL.get(2)))');p.write_text(text,encoding='utf-8')
p=S/'SettingsPages.java';p.write_text(p.read_text().replace('''        a.settingsRow("Gemini 用量", "geminiUsage", a::openGeminiUsage);''','''        for(PlatformRegistry.Definition platform:PlatformRegistry.ALL)if(platform.shortcut)
            a.settingsRow(platform.name+" 用量","geminiUsage",()->PlatformRegistry.session(a,platform.id).read());'''),encoding='utf-8')
p=S/'PlatformController.java';text=p.read_text();a=text.index('    boolean isGemini()');b=text.index('    void launchGemini(',a);text=text[:a]+'''    PlatformRegistry.Definition definition(){return PlatformRegistry.definition(activityHost.prefs().getString("active_platform","codex"));}
    boolean isGemini(){return "gemini".equals(definition().id);}
    boolean isCodex(){return "codex".equals(definition().id);}
    String activePlatformName(){return definition().name;}
    void launchGeminiCommand(boolean disconnect){
        if(geminiPending)return;if(!UiPreferences.publish(activityHost)){activityHost.toast("操作失败，请重试");return;}
        geminiPending=true;if(++geminiRequestGeneration<=0)geminiRequestGeneration=1;
        try{activityHost.startActivityForResult(new android.content.Intent(activityHost,GeminiWebActivity.class).putExtra("request_generation",geminiRequestGeneration).putExtra("disconnect",disconnect),GEMINI_REQUEST);}
        catch(RuntimeException failure){geminiPending=false;throw failure;}
    }
'''+text[b:];a=text.index('    boolean isClaude()');b=text.index('    void openClaude(',a);text=text[:a]+'''    boolean isClaude(){return "claude".equals(definition().id);}
    void choosePlatform(){
        java.util.List<PlatformRegistry.Definition> items=PlatformRegistry.ALL;String active=definition().id;
        String[] names=new String[items.size()];int current=0;for(int i=0;i<items.size();i++){names[i]=items.get(i).name;if(items.get(i).id.equals(active))current=i;}
        final int selected=current;SettingsSelector.show(activityHost,"更换平台",names,current,index->{
            if(index==selected)return;activityHost.prefs().edit().putString("active_platform",items.get(index).id).apply();
            activityHost.tab=NavigationTabs.QUOTA;activityHost.section=-1;activityHost.sectionHistory.clear();activityHost.scrollPositions.clear();activityHost.render();});
    }
'''+text[b:];p.write_text(text,encoding='utf-8')
p=S/'MainActivity.java';text=p.read_text();a=text.index('        } else if (tab == 0)',text.index('void buildMainFrame'));b=text.index('        else settingsPage();',a) if '        else settingsPage();' in text[a:] else text.index('        } else\n            settingsPage();',a)
# Replace only the three main content branches, keeping the settings fallthrough.
last=text.index('settingsPage();',b)+len('settingsPage();');text=text[:a]+'''        } else if(tab==NavigationTabs.QUOTA){platforms.definition().home.render(this);}
        else if(tab==NavigationTabs.RECORDS){platforms.definition().records.render(this);}
        else if(tab==NavigationTabs.ANALYSIS){platforms.definition().analysis.render(this);}
        else settingsPage();'''+text[last:];p.write_text(text,encoding='utf-8')
p=S/'HomePage.java';text=p.read_text();a=text.index('        icon.setImageResource(');b=text.index('        icon.setTag(',a);text=text[:a]+'''        icon.setImageResource(activityHost.platforms.definition().icon);
'''+text[b:];p.write_text(text,encoding='utf-8')
for name in ['GeminiWebActivity','ClaudeWebActivity']:
 p=S/(name+'.java');text=p.read_text()
 if name=='GeminiWebActivity':text=text.replace('''        if (clearing) {''','''        if(getIntent().getBooleanExtra("disconnect",false)){disconnect();return;}
        if (clearing) {''',1)
 else:text=text.replace('''        dashboard();
        if(state''','''        dashboard();
        if(state==null&&getIntent().getBooleanExtra("disconnect",false)){confirmLogout();return;}
        if(state''',1)
 p.write_text(text,encoding='utf-8')
print('Platform sessions, registration and page composition installed')
