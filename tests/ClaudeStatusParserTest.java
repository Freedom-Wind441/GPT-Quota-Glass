import com.shwan.quotaglass.data.ClaudeStatusParser;
public final class ClaudeStatusParserTest {
 private static int checks;
 static void check(boolean b,String what){checks++;if(!b)throw new AssertionError(what);}
 public static void main(String[] args)throws Exception {
  String data="{\"rate_limits\":{\"five_hour\":{\"used_percentage\":0,\"resets_at\":2000000000},\"seven_day\":{\"used_percentage\":41.2,\"resets_at\":2000600000}}}";
  ClaudeStatusParser.Result r=ClaudeStatusParser.parse(data);
  check(r.fiveHour.used.isPresent()&&r.fiveHour.used.getAsDouble()==0,"zero retained");
  check(r.sevenDay.used.getAsDouble()==41.2,"weekly value");
  check(r.fiveHour.resetMillis.getAsLong()==2000000000000L,"reset epoch seconds to milliseconds");
  check(!r.capturedAt.isPresent(),"no invented capture time");
  r=ClaudeStatusParser.parse("{\"rate_limits\":{\"five_hour\":{\"used_percentage\":100},\"seven_day\":null}} ");
  check(r.fiveHour.used.getAsDouble()==100 && !r.fiveHour.resetMillis.isPresent(),"missing reset");
  check(!r.sevenDay.used.isPresent(),"missing weekly distinct from zero");
  r=ClaudeStatusParser.parse("{\"rate_limits\":{\"five_hour\":{\"used_percentage\":\"22\"},\"seven_day\":{\"used_percentage\":22}}}");
  check(r.fiveHour.invalid && r.sevenDay.used.getAsDouble()==22,"invalid sibling isolated");
  r=ClaudeStatusParser.parse("{\"rate_limits\":{\"five_hour\":{\"used_percentage\":101,\"resets_at\":2000000000}}}");
  check(r.fiveHour.invalid && !r.fiveHour.used.isPresent(),"invalid not clamped");
  r=ClaudeStatusParser.parse("{\"format\":\"quota-glass-claude-statusline-v1\",\"captured_at_ms\":1700000000000,\"rate_limits\":{\"five_hour\":{\"used_percentage\":25,\"resets_at\":null}}}");
  check(r.capturedAt.getAsLong()==1700000000000L,"export capture time");
  r=ClaudeStatusParser.parse("{\"captured_at_ms\":1700000000000,\"rate_limits\":{}}");
  check(!r.capturedAt.isPresent(),"unrecognized source cannot assert capture time");
  boolean bad=false;try{ClaudeStatusParser.parse("not json");}catch(Exception e){bad=true;}check(bad,"invalid JSON rejected");
  System.out.println("PASS Claude statusline parsing "+checks+" checks");
 }
}
