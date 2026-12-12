import com.shwan.quotaglass.core.ClaudeHomeState;
import com.shwan.quotaglass.core.ClaudeReading;

public final class ClaudeHomeStateTest {
 static void check(boolean v,String message){if(!v)throw new AssertionError(message);}
 public static void main(String[] args){
  ClaudeHomeState empty=ClaudeHomeState.empty();
  check(empty.reading==null&&empty.error==ClaudeHomeState.Error.NONE,"no fabricated quota");
  ClaudeReading r=ClaudeReading.create("Org",0,42,0,0,1700000000000L);
  ClaudeHomeState good=empty.success(r);check(good.reading==r&&good.error==ClaudeHomeState.Error.NONE,"success carries exact observation");
  ClaudeHomeState bad=good.failure(ClaudeHomeState.Error.NETWORK);
  check(bad.reading==r&&bad.reading.observedAt==1700000000000L,"failure retains prior reading and time");
  check(bad.error==ClaudeHomeState.Error.NETWORK,"error remains visible");
  check(bad.clear().reading==null&&bad.clear().error==ClaudeHomeState.Error.NONE,"clear invalidates prior account");
  check(bad.success(r).error==ClaudeHomeState.Error.NONE,"success clears prior failure");
  check(good.apply(true,null,ClaudeHomeState.Error.NEED_LOGIN).reading==null,"changed identity clears prior reading before failure");
  check(good.apply(true,null,ClaudeHomeState.Error.NEED_LOGIN).error==ClaudeHomeState.Error.NEED_LOGIN,"changed identity retains error");
  check(good.apply(false,null,ClaudeHomeState.Error.RATE_LIMIT).reading==r,"failed refresh retains observation");
  check(ClaudeHomeState.fromHttp(401)==ClaudeHomeState.Error.EXPIRED,"401 distinguished");
  check(ClaudeHomeState.fromHttp(403)==ClaudeHomeState.Error.BLOCKED,"403 is not assumed expired");
  check(ClaudeHomeState.fromHttp(429)==ClaudeHomeState.Error.RATE_LIMIT,"rate limit distinguished");
  check(ClaudeHomeState.fromWire("unexpected")==ClaudeHomeState.Error.UNKNOWN,"unknown wire status safe");
  System.out.println("PASS Claude home state retention and failure semantics");
 }
}
