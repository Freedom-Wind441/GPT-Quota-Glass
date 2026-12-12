package com.shwan.quotaglass;
public class MiWidgetSnapshotTest {
 public static void main(String[] a) throws Exception {
  MiWidgetSnapshot original = new MiWidgetSnapshot("5H剩余", "0%", "本周剩余", "—", 42L);
  byte[] encoded=original.encode();
  MiWidgetSnapshot decoded=MiWidgetSnapshot.decode(encoded);
  if(decoded==null || !decoded.firstValue.equals("0%") || !decoded.secondValue.equals("—") || decoded.observedAt!=42) throw new AssertionError("round trip must retain zero and unknown");
  byte[] truncated=java.util.Arrays.copyOf(encoded,encoded.length-1);
  if(MiWidgetSnapshot.decode(truncated)!=null) throw new AssertionError("truncated data must be rejected");
  byte[] bad=encoded.clone();bad[0]=0;
  if(MiWidgetSnapshot.decode(bad)!=null) throw new AssertionError("invalid schema must be rejected");
  if(MiWidgetSnapshot.decode(new byte[10000])!=null) throw new AssertionError("oversized data must be rejected");
  if(decoded.hasPalette) throw new AssertionError("legacy snapshot must retain legacy rendering");
  MiWidgetSnapshot themed = new MiWidgetSnapshot("5H", "1%", "周", "2%", 100L, 0xff123456, 0xffeeeeee, 0xffcccccc);
  byte[] themedBytes = themed.encode();
  MiWidgetSnapshot themedCopy = MiWidgetSnapshot.decode(themedBytes);
  if(themedCopy == null || !themedCopy.hasPalette || themedCopy.surface != 0xff123456 || themedCopy.foreground != 0xffeeeeee || themedCopy.muted != 0xffcccccc) throw new AssertionError("theme must survive cross-process snapshot");
  if(MiWidgetSnapshot.decode(java.util.Arrays.copyOf(themedBytes, themedBytes.length-1))!=null) throw new AssertionError("truncated theme rejected");
  if(MiWidgetSnapshot.decode(java.util.Arrays.copyOf(encoded, encoded.length+1))!=null) throw new AssertionError("unexpected trailing bytes rejected");
  System.out.println("PASS snapshot roundtrip, zero, unknown, corruption, size");
 }
}
