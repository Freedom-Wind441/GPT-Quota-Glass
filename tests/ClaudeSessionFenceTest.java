import com.shwan.quotaglass.core.ClaudeSessionFence;
public final class ClaudeSessionFenceTest {
 static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);}
 public static void main(String[] args){
  byte[] salt=new byte[32];salt[0]=3;String a=ClaudeSessionFence.fingerprint(salt,"sessionKey=one"),b=ClaudeSessionFence.fingerprint(salt,"sessionKey=two");
  check(a.length()==64&&!a.contains("one"),"opaque binding");
  check(a.equals(ClaudeSessionFence.fingerprint(salt,"sessionKey=one")),"stable within one process");
  check(!a.equals(b),"different sessions isolated");
  byte[] other=salt.clone();other[0]=4;check(!a.equals(ClaudeSessionFence.fingerprint(other,"sessionKey=one")),"binding is salted");
  check(ClaudeSessionFence.accepts(2,2),"current request accepted");
  check(!ClaudeSessionFence.accepts(1,2),"older result rejected");
  check(!ClaudeSessionFence.accepts(0,0),"uninitialized request rejected");
  System.out.println("PASS Claude session and result fences");
 }
}
