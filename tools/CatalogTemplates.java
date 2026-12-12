import com.github.javaparser.*;import com.github.javaparser.ast.*;import com.github.javaparser.ast.expr.*;import java.nio.file.*;import java.util.*;import org.json.*;
/** Compile-time catalog migration; no substring-replacement table is executed by the app. */
public final class CatalogTemplates {
 static void split(Expression expression,List<String> result){if(expression.isBinaryExpr()&&expression.asBinaryExpr().getOperator()==BinaryExpr.Operator.PLUS){split(expression.asBinaryExpr().getLeft(),result);split(expression.asBinaryExpr().getRight(),result);}else if(expression.isStringLiteralExpr())result.add(expression.asStringLiteralExpr().asString());else result.add(null);}
 public static void main(String[] arguments)throws Exception{
  JSONArray templates=new JSONArray(),literals=new JSONArray();
  try(java.util.stream.Stream<Path> files=Files.walk(Paths.get(arguments[0]))){for(Path file:(Iterable<Path>)files.filter(value->value.toString().endsWith(".java"))::iterator){CompilationUnit source=StaticJavaParser.parse(file);
   for(StringLiteralExpr literal:source.findAll(StringLiteralExpr.class))literals.put(literal.asString());
   for(BinaryExpr expression:source.findAll(BinaryExpr.class)){
    if(expression.getOperator()!=BinaryExpr.Operator.PLUS)continue;
    if(expression.getParentNode().isPresent()&&expression.getParentNode().get() instanceof BinaryExpr&&((BinaryExpr)expression.getParentNode().get()).getOperator()==BinaryExpr.Operator.PLUS)continue;
    List<String> parts=new ArrayList<>();split(expression,parts);JSONArray row=new JSONArray();StringBuilder literal=new StringBuilder();int gaps=0;boolean chinese=false;
    for(String part:parts)if(part==null){row.put(literal.toString());literal.setLength(0);row.put(JSONObject.NULL);gaps++;}else{literal.append(part);if(part.matches("(?s).*[\\p{IsHan}].*"))chinese=true;}
    row.put(literal.toString());if(chinese&&gaps>0&&gaps<=6)templates.put(row);
   }
  }}
  Files.write(Paths.get(arguments[1]),new JSONObject().put("templates",templates).put("literals",literals).toString(2).getBytes("UTF-8"));
 }
}
