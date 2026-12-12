import com.shwan.quotaglass.core.ClaudeHistoryBatch;
public final class ClaudeHistoryBatchTest {
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 public static void main(String[] a){
  int[] w={1,2};long[] at={5,6},r={0,20};double[] v={0,100};ClaudeHistoryBatch b=ClaudeHistoryBatch.create(w,at,r,v);
  check(b!=null&&b.size()==2&&b.used(0)==0&&b.used(1)==100,"valid zero and exhausted");
  v[0]=90;w[0]=2;check(b.used(0)==0&&b.window(0)==1,"defensive copy");
  check(ClaudeHistoryBatch.create(new int[]{3},new long[]{5},new long[]{0},new double[]{4})==null,"reject foreign window");
  check(ClaudeHistoryBatch.create(new int[]{1},new long[]{5},new long[]{0},new double[]{Double.NaN})==null,"reject missing or invalid");
  check(ClaudeHistoryBatch.create(new int[]{1},new long[]{5},new long[]{0,0},new double[]{4})==null,"reject mismatched arrays");
  System.out.println("PASS Claude history batch validation");
 }
}
