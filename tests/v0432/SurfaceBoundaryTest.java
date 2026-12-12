package com.shwan.quotaglass;
import java.util.*;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.LegacyQuotaMapper;
public final class SurfaceBoundaryTest {
 static int checks;
 static void eq(String actual,String expected,String why){checks++;if(!actual.equals(expected))throw new AssertionError(why+": "+actual+" != "+expected);}
 public static void main(String[] args){
  MainActivity c=new MainActivity();Store.p(c).edit().putInt("scope",1).putInt("live_mode",0).apply();
  double[] inputs={0,.04,.4,99.96,100};String[] labels={"0%","<0.1%","0.4%",">99.9%","100%"};String[] chips={"0%","<1%","<1%",">99%","100%"};
  for(int i=0;i<inputs.length;i++){
   final String label=labels[i],chip=chips[i];
   QuotaSnapshot old=Store.snapshot(c,System.currentTimeMillis());List<QuotaSnapshot.Period> periods=new ArrayList<>(old.periods);
   periods.set(1,new QuotaSnapshot.Period(LegacyQuotaMapper.id(1),OptionalLong.of(18000),OptionalDouble.of(inputs[i]/100),OptionalLong.empty(),OptionalLong.of(System.currentTimeMillis()),QuotaSnapshot.State.KNOWN,QuotaSnapshot.Source.ACCOUNT_API,QuotaSnapshot.Freshness.FRESH));
   QuotaSnapshot next=new QuotaSnapshot(old.account,periods,OptionalLong.empty(),OptionalLong.empty(),QuotaSnapshot.Error.NONE);
   Store.withSnapshot(next,()->{
    eq(Store.value(c,1),label,"main/store");eq(QuotaWidget.percent(c,1),label,"widget");
    eq(NotificationContent.line(c,1),"5H限额  剩余 "+label,"notification row");eq(NotificationContent.chip(c,1),"5H"+chip,"notification chip");
    eq(new LiveContent(c,false).value(1),label,"live row");eq(new LiveContent(c,false).chip(),"5H"+chip,"live chip");
   });
  }
  System.out.println("PASS V0.43.2 cross-surface boundaries: "+checks+" actual producer outputs, Android recording fixtures only");
 }
}
