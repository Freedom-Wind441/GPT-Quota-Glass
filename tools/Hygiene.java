import com.github.javaparser.*;import com.github.javaparser.ast.*;import com.github.javaparser.ast.body.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
/** Resolve package-star imports using SDK/JDK/source class inventories. */
public final class Hygiene {
 public static void main(String[]arguments)throws Exception{
  Map<String,Set<String>> types=new HashMap<>();
  for(int i=1;i<arguments.length;i++)try(ZipFile zip=new ZipFile(arguments[i])){for(Enumeration<? extends ZipEntry> entries=zip.entries();entries.hasMoreElements();){String name=entries.nextElement().getName();if(name.endsWith(".class")){name=name.substring(0,name.length()-6).replace('/','.').replace('$','.');types.computeIfAbsent(name.substring(name.lastIndexOf('.')+1),key->new HashSet<>()).add(name);}}}
  Path jrt=FileSystems.getFileSystem(java.net.URI.create("jrt:/")).getPath("/modules");
  try(java.util.stream.Stream<Path> files=Files.walk(jrt)){for(Path file:(Iterable<Path>)files.filter(value->value.toString().endsWith(".class"))::iterator){String name=file.toString().replaceFirst("/modules/[^/]+/","").replace('/','.').replace('$','.');name=name.substring(0,name.length()-6);types.computeIfAbsent(name.substring(name.lastIndexOf('.')+1),key->new HashSet<>()).add(name);}}
  List<Path> files=new ArrayList<>();try(java.util.stream.Stream<Path> stream=Files.walk(Paths.get(arguments[0]))){stream.filter(value->value.toString().endsWith(".java")).forEach(files::add);}
  for(Path file:files){CompilationUnit source=StaticJavaParser.parse(file);for(TypeDeclaration<?> type:source.findAll(TypeDeclaration.class))types.computeIfAbsent(type.getNameAsString(),key->new HashSet<>()).add(type.getFullyQualifiedName().orElse(""));}
  for(Path file:files){CompilationUnit source=StaticJavaParser.parse(file);Set<String> names=new HashSet<>();source.findAll(com.github.javaparser.ast.expr.SimpleName.class).forEach(name->names.add(name.asString()));
   for(ImportDeclaration imp:new ArrayList<>(source.getImports()))if(imp.isAsterisk()&&!imp.isStatic()){
    String prefix=imp.getNameAsString()+".";imp.remove();
    for(String name:names)for(String candidate:types.getOrDefault(name,Collections.emptySet()))if(candidate.startsWith(prefix)&&!candidate.substring(prefix.length()).contains("."))source.addImport(candidate);
   }
   Files.write(file,source.toString().getBytes("UTF-8"));
  }
 }
}
