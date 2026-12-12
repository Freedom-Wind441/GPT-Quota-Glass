package com.shwan.quotaglass;
public final class NumberBoundaryTest {
 static int checks;
 static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
 public static void main(String[] args) {
  check(!RingPolicy.label(true,.04f).matches("0(?:\\.0)?%"),"a positive remaining quota must never be labelled zero");
  check(!RingPolicy.label(true,99.96f).matches("100(?:\\.0)?%"),"a nonfull remaining quota must never be labelled full");
  check(ActivityUsageFormat.compact(64.69758674359667,false).equals("64.7"),"overview supports quick comparison without six significant digits");
  check(ActivityUsageFormat.detail(64.69758674359667,false).equals("64.7"),"ordinary detail does not expose floating point tails");
  check(ActivityUsageFormat.detail(.001,false).equals("0.001"),"small detail retains useful scale");
  check(!ActivityUsageFormat.compact(.001,false).equals("0"),"small activity remains distinct from zero");
  check(ActivityUsageFormat.compact(0d,false).equals("0"),"actual zero stays zero");
  check(ActivityUsageFormat.compact(null,false).equals("—"),"unknown is not zero");
  check(ActivityUsageFormat.compact(123456789012d,true).equals("123456789012"),"count accuracy is retained");
  check(ActivityUsageFormat.lowerBound(1.29).equals("≥1.2"),"a rounded lower bound never exceeds the observed minimum");
  check(ActivityUsageFormat.lowerBound(.04).equals(">0"),"a small partial observation cannot assert a zero or an upper bound");
  check(!RingPolicy.label(true,99.999999).equals("100%"),"ring text preserves a nonfull double before conversion to drawing float");
  System.out.println("PASS V0.43.2 number boundaries: "+checks);
 }
}