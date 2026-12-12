import com.shwan.quotaglass.core.QuotaHomeLayout;
public final class QuotaHomeLayoutTest {
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 public static void main(String[] a){
  check(QuotaHomeLayout.stack(320,1f),"narrow screen stacks");
  check(QuotaHomeLayout.stack(400,1.3f),"large text stacks");
  check(!QuotaHomeLayout.stack(400,1f),"normal screen uses two columns");
  check(QuotaHomeLayout.stack(0,1f),"unknown width remains safe");
  check(QuotaHomeLayout.stack(400,Float.NaN),"invalid scale remains safe");
  System.out.println("PASS quota home adaptive layout policy");
 }
}
