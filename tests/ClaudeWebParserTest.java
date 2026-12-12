import com.shwan.quotaglass.data.ClaudeWebParser;
public class ClaudeWebParserTest {
  static void check(boolean b, String s){if(!b)throw new AssertionError(s);}
  public static void main(String[] args)throws Exception {
    ClaudeWebParser.Usage u=ClaudeWebParser.usage("{\"five_hour\":{\"utilization\":0,\"resets_at\":\"2030-01-01T00:00:00Z\"},\"seven_day\":{\"utilization\":35.5}}" );
    check(u.five.used.getAsDouble()==0,"zero");
    check(u.week.used.getAsDouble()==35.5,"weekly");
    check(u.five.resetMillis.getAsLong()==1893456000000L,"ISO reset");
    check(!u.week.resetMillis.isPresent(),"missing reset");
    u=ClaudeWebParser.usage("{\"five_hour\":{\"utilization\":101},\"seven_day\":null}");
    check(u.five.invalid&&!u.five.used.isPresent()&&!u.week.used.isPresent(),"invalid and unknown");
    boolean failed=false;try{ClaudeWebParser.usage("{\"unexpected\":1}");}catch(Exception e){failed=true;}check(failed,"unrecognized response");
    ClaudeWebParser.Org[] o=ClaudeWebParser.organizations("[{\"uuid\":\"eac13193-900e-4075-b004-3a1036ba9111\",\"name\":\"Me\",\"capabilities\":[\"chat\"]},{\"uuid\":\"../bad\"}]");
    check(o.length==1&&o[0].name.equals("Me")&&o[0].chat,"valid organization only");
    check("sessionKey=abc123".equals(ClaudeWebParser.sessionCookie("other=hello; sessionKey=abc123; ignored=value")),"only session key sent");
    check(ClaudeWebParser.sessionCookie("sessionKey=abc\r\nInjected: x")==null,"header injection rejected");
    System.out.println("PASS Claude web parsing");
  }
}
