import com.shwan.quotaglass.core.ClaudeHistoryKey;
public final class ClaudeHistoryKeyTest {
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 public static void main(String[] a){
  byte[] salt=new byte[32];salt[0]=1;String org="eac13193-900e-4075-b004-3a1036ba9111";
  String one=ClaudeHistoryKey.of(salt,"sessionKey=abc",org);
  check(one.length()==64&&!one.contains("abc"),"no raw cookie");
  check(one.equals(ClaudeHistoryKey.of(salt,"sessionKey=abc",org)),"same session and organization");
  check(!one.equals(ClaudeHistoryKey.of(salt,"sessionKey=def",org)),"other session isolated");
  check(!one.equals(ClaudeHistoryKey.of(salt,"sessionKey=abc","eac13193-900e-4075-b004-3a1036ba9112")),"other organization isolated");
  boolean rejected=false;try{ClaudeHistoryKey.of(salt,"sessionKey=abc","../bad");}catch(IllegalArgumentException e){rejected=true;}check(rejected,"invalid org rejected");
  System.out.println("PASS Claude history owner identity");
 }
}
