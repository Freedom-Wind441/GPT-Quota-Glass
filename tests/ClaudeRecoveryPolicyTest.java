import com.shwan.quotaglass.core.ClaudeRecoveryPolicy;

public final class ClaudeRecoveryPolicyTest {
 static int n;static void check(boolean v,String s){n++;if(!v)throw new AssertionError(s);}
 public static void main(String[] args){
  long now=1000000L,reset=now+3600000L;
  ClaudeRecoveryPolicy.State s=ClaudeRecoveryPolicy.empty();
  ClaudeRecoveryPolicy.Result r=ClaudeRecoveryPolicy.observe(s,100,reset,now,20);
  check(r.low&&r.next.waiting&&r.deadline==reset,"exhausted enters waiting and schedules known reset");
  s=r.acceptLow();r=ClaudeRecoveryPolicy.observe(s,100,reset,now+1000,20);
  check(!r.low&&!r.recovered,"repeated zero does not repeat alert");
  r=ClaudeRecoveryPolicy.observe(s,100,reset,reset+1,20);
  check(!r.low&&!r.recovered&&r.deadline>=reset+15*60000L,"still empty silently retries with delay");
  r=ClaudeRecoveryPolicy.observe(s,70,reset+86400000L,reset+1,20);
  check(r.recovered&&!r.next.waiting&&!r.low,"recovery requires real positive remaining");
  r=ClaudeRecoveryPolicy.observe(s,70,0,now+1000,20);
  check(r.recovered,"verified recovery is reported even before estimated reset");
  r=ClaudeRecoveryPolicy.observe(ClaudeRecoveryPolicy.empty(),100,0,now,20);
  check(r.next.waiting&&r.deadline==0,"unknown reset never schedules countdown");
  s=r.acceptLow();r=ClaudeRecoveryPolicy.observe(s,1,0,now+1,20);
  check(r.recovered,"verified recovery is reported even when reset was unknown");
  r=ClaudeRecoveryPolicy.observe(s,Double.NaN,0,now+1,20);
  check(r.next.waiting&&!r.low&&!r.recovered&&r.deadline==0,"unknown data does not fabricate success");
  r=ClaudeRecoveryPolicy.observe(ClaudeRecoveryPolicy.empty(),81,reset,now,20);
  check(r.low&&!r.next.lowNotified,"low latch waits for successful notification");
  check(r.acceptLow().lowNotified,"accepted low alert is latched");
  r=ClaudeRecoveryPolicy.observe(ClaudeRecoveryPolicy.empty(),-1,0,now,20);
  check(!r.low&&!r.next.waiting,"invalid not a zero");
  System.out.println("PASS Claude recovery policy "+n+" assertions");
 }
}
