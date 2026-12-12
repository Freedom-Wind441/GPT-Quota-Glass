import com.github.javaparser.*;import com.github.javaparser.ast.*;import com.github.javaparser.ast.body.*;import com.github.javaparser.ast.expr.*;import java.nio.file.*;import java.util.*;
public final class ExtractPlatform {
 public static void main(String[]arguments)throws Exception{
  Path path=Paths.get(arguments[0]);CompilationUnit unit=StaticJavaParser.parse(path);ClassOrInterfaceDeclaration main=unit.getClassByName("MainActivity").get();
  Set<String> state=new HashSet<>(Arrays.asList("claudeHome","claudeHistory","claudeHistoryError","claudeOrgId","claudeBinding","claudeSalt","claudeRequestGeneration","claudePending","geminiRequestGeneration","geminiPending","geminiReading","geminiFailure","CLAUDE_REQUEST","GEMINI_REQUEST"));
  Set<String> selected=new HashSet<>(Arrays.asList("isGemini","isClaude","isCodex","activePlatformName","choosePlatform","openClaude","claudeIntent","manageClaude","launchClaude","launchGemini","openGeminiUsage"));
  Set<String> fields=new HashSet<>(),methods=new HashSet<>();main.getFields().forEach(field->field.getVariables().forEach(value->fields.add(value.getNameAsString())));main.getMethods().forEach(method->methods.add(method.getNameAsString()));methods.addAll(Arrays.asList("startActivityForResult","isFinishing","isDestroyed"));
  CompilationUnit output=new CompilationUnit();output.setPackageDeclaration("com.shwan.quotaglass");unit.getImports().forEach(imp->output.addImport(imp.clone()));ClassOrInterfaceDeclaration owner=output.addClass("PlatformController",Modifier.Keyword.FINAL);owner.setPublic(false);
  owner.addField("MainActivity","activityHost",Modifier.Keyword.PRIVATE,Modifier.Keyword.FINAL);owner.addConstructor().addParameter("MainActivity","activityHost").setBody(StaticJavaParser.parseBlock("{this.activityHost=activityHost;}"));
  for(FieldDeclaration field:new ArrayList<>(main.getFields()))if(state.contains(field.getVariable(0).getNameAsString())){owner.addMember(field.clone());field.remove();}
  for(MethodDeclaration original:new ArrayList<>(main.getMethods())){
   if(!selected.contains(original.getNameAsString()))continue;
   MethodDeclaration method=original.clone();Set<String> locals=new HashSet<>();method.findAll(VariableDeclarator.class).forEach(value->locals.add(value.getNameAsString()));method.findAll(Parameter.class).forEach(value->locals.add(value.getNameAsString()));
   for(ThisExpr self:new ArrayList<>(method.findAll(ThisExpr.class)))self.replace(new NameExpr("activityHost"));
   for(NameExpr name:new ArrayList<>(method.findAll(NameExpr.class)))if(fields.contains(name.getNameAsString())&&!state.contains(name.getNameAsString())&&!locals.contains(name.getNameAsString()))name.replace(new FieldAccessExpr(new NameExpr("activityHost"),name.getNameAsString()));
   for(MethodCallExpr call:method.findAll(MethodCallExpr.class))if(!call.getScope().isPresent()&&methods.contains(call.getNameAsString())&&!selected.contains(call.getNameAsString()))call.setScope(new NameExpr("activityHost"));
   owner.addMember(method);StringJoiner parameters=new StringJoiner(",");original.getParameters().forEach(parameter->parameters.add(parameter.getNameAsString()));original.setBody(StaticJavaParser.parseBlock("{"+(original.getType().isVoidType()?"":"return ")+"platforms."+original.getNameAsString()+"("+parameters+");}"));
  }
  main.addFieldWithInitializer("PlatformController","platforms",StaticJavaParser.parseExpression("new PlatformController(this)"),Modifier.Keyword.FINAL);
  for(NameExpr name:new ArrayList<>(main.findAll(NameExpr.class)))if(state.contains(name.getNameAsString()))name.replace(new FieldAccessExpr(new NameExpr("platforms"),name.getNameAsString()));
  Files.write(path,unit.toString().getBytes("UTF-8"));Files.write(path.resolveSibling("PlatformController.java"),output.toString().getBytes("UTF-8"));
  try(java.util.stream.Stream<Path> files=Files.list(path.getParent())){for(Path file:(Iterable<Path>)files.filter(value->value.toString().endsWith("Page.java"))::iterator){String text=new String(Files.readAllBytes(file),"UTF-8");for(String field:state)text=text.replace("activityHost."+field,"activityHost.platforms."+field);Files.write(file,text.getBytes("UTF-8"));}}
 }
}
