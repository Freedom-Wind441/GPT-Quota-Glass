import com.shwan.quotaglass.core.ClaudeReading;
public final class ClaudeReadingTest {
 static void check(boolean x,String s){if(!x)throw new AssertionError(s);}
 public static void main(String[] a){
  ClaudeReading r=ClaudeReading.create("Example",0,50.5,1893456000000L,0,1700000000000L);
  check(r!=null&&r.fiveUsed==0&&r.weekUsed==50.5,"real zero and week preserved");
  check(ClaudeReading.create("Example",-1,-1,0,0,1700000000000L)==null,"all unknown is not success");
  check(ClaudeReading.create("Example",101,20,0,0,1700000000000L)==null,"bad percentage");
  check(ClaudeReading.create("",5,20,0,0,1700000000000L)==null,"organization required");
  check(ClaudeReading.create("Example",5,20,0,0,0)==null,"observation time required");
  System.out.println("PASS Claude reading identity and values");
 }
}
