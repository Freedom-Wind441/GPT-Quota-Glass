import com.github.javaparser.*;import com.github.javaparser.ast.*;import com.github.javaparser.ast.body.*;import com.github.javaparser.ast.stmt.*;import java.nio.file.*;
public final class FinalHygiene {public static void main(String[]args)throws Exception{
 Path root=Paths.get("src/com/shwan/quotaglass");
 try(java.util.stream.Stream<Path> files=Files.list(root)){for(Path file:(Iterable<Path>)files.filter(p->p.toString().endsWith(".java"))::iterator){CompilationUnit unit=StaticJavaParser.parse(file);boolean changed=false;
 if(file.getFileName().toString().equals("GlassMaterial.java")){for(MethodDeclaration m:unit.findAll(MethodDeclaration.class))if(m.getNameAsString().equals("buttonReadable")){m.remove();changed=true;}}
 for(CatchClause c:unit.findAll(CatchClause.class))if(c.getBody().isEmpty()){String operation=file.getFileName().toString().replace(".java","")+"-fallback";c.getBody().addStatement("Diagnostics.failure(\""+operation+"\", "+c.getParameter().getNameAsString()+");");changed=true;}
 if(changed)Files.write(file,unit.toString().getBytes("UTF-8"));
 }}
}}
