import com.github.javaparser.*;import com.github.javaparser.ast.*;import com.github.javaparser.ast.body.*;import com.github.javaparser.ast.expr.*;import java.nio.file.*;import java.util.*;
/** Mechanical extraction: method bodies stay production code; the Activity retains its host API. */
public final class ExtractPages {
 public static void main(String[] arguments)throws Exception{
  Path path=Paths.get(arguments[0]);CompilationUnit unit=StaticJavaParser.parse(path);ClassOrInterfaceDeclaration host=unit.getClassByName("MainActivity").get();
  Set<String> fields=new HashSet<>(),methods=new HashSet<>();
  for(FieldDeclaration field:host.getFields()){field.setPrivate(false);field.getVariables().forEach(value->fields.add(value.getNameAsString()));}
  host.getMethods().forEach(method->methods.add(method.getNameAsString()));
  methods.addAll(Arrays.asList("getResources","getWindow","startActivity","startActivityForResult","getApplicationContext","getIntent","isDestroyed","isFinishing","checkSelfPermission","requestPermissions","getPackageManager","getPackageName","getContentResolver","getSystemService","runOnUiThread"));
  Map<String,String> groups=new LinkedHashMap<>();
  groups.put("HomePage","overview,meter,quotaDetail,geminiOverview,geminiWindow,claudeEmpty,claudeOverview,claudeRecordsPage,claudeErrorText,claudeMeter,homePlatformChooser,recordsPage,refreshRecords,refreshAnalysis");
  groups.put("WizardPage","finishWizard,clearWizardExit,renderWizard,updateWizardFooter,wizardHeaderHeight,wizardLoginButton,buildWizardPage,buildWizardFrame,wizardSurfaceTitle,bindWizardRing,requestWizardQuota,updateWizardQuota");
  groups.put("AccountPage","account,accountGroup,accountAction,scopeInfo,selectAccountPlatform");
  groups.put("SettingsPage","chooseFont,chooseLanguage,settingsStructure,settingsAppearance,appVersion,settingState,refreshSettingsFonts,refreshSettingsStates,settingsGroup,settingsSeparator,settingsPage,chooseInterval,intervalIndex,polling,chooseScope,display,previews,alerts,theme,privacyPolicy,colorDialog,permissions,manual,export");
  groups.put("PageUi","chooseInline,group,sharedSelection,enabledSummary,surfacePermission,remindersPage,dp,text,glassText,styledText,block,divider,button,primary,homePrimary,row,settingsRow,toggle,dialogBuilder,info,refreshTheme,applyThemePalette,updatePalette");
  for(Map.Entry<String,String> group:groups.entrySet()){
   CompilationUnit page=new CompilationUnit();page.setPackageDeclaration("com.shwan.quotaglass");unit.getImports().forEach(imp->page.addImport(imp.clone()));
   ClassOrInterfaceDeclaration owner=page.addClass(group.getKey(),Modifier.Keyword.FINAL);owner.setPublic(false);owner.setJavadocComment("Page construction and local presentation. Navigation and lifecycle remain in the host.");
   Set<String> selected=new HashSet<>(Arrays.asList(group.getValue().split(",")));
   for(MethodDeclaration original:new ArrayList<>(host.getMethods())){
    if(!selected.contains(original.getNameAsString()))continue;
    MethodDeclaration method=original.clone();Set<String> locals=new HashSet<>();method.findAll(VariableDeclarator.class).forEach(value->locals.add(value.getNameAsString()));method.findAll(Parameter.class).forEach(value->locals.add(value.getNameAsString()));
    for(ThisExpr self:new ArrayList<>(method.findAll(ThisExpr.class)))self.replace(new NameExpr("activityHost"));
    for(NameExpr name:new ArrayList<>(method.findAll(NameExpr.class)))if(fields.contains(name.getNameAsString())&&!locals.contains(name.getNameAsString()))name.replace(new FieldAccessExpr(new NameExpr("activityHost"),name.getNameAsString()));
    for(MethodCallExpr call:method.findAll(MethodCallExpr.class))if(!call.getScope().isPresent()&&methods.contains(call.getNameAsString()))call.setScope(new NameExpr("activityHost"));
    method.setStatic(true);method.setPrivate(false);method.setPublic(false);method.getParameters().add(0,new Parameter(StaticJavaParser.parseType("MainActivity"),"activityHost"));owner.addMember(method);
    StringJoiner parameters=new StringJoiner(", ");parameters.add("this");original.getParameters().forEach(parameter->parameters.add(parameter.getNameAsString()));
    original.setBody(StaticJavaParser.parseBlock("{"+(original.getType().isVoidType()?"":"return ")+group.getKey()+"."+original.getNameAsString()+"("+parameters+");}"));
   }
   Files.write(path.resolveSibling(group.getKey()+".java"),page.toString().getBytes("UTF-8"));
  }
  Files.write(path,unit.toString().getBytes("UTF-8"));
 }
}
