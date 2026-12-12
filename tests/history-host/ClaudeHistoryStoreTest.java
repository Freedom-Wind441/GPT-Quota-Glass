package com.shwan.quotaglass;
import android.content.Context;
import java.util.List;
public final class ClaudeHistoryStoreTest {
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 public static void main(String[] a){
  Context c=new Context();String one="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",two="bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";long now=System.currentTimeMillis();
  ClaudeHistoryStore.record(c,one,now,0,now+10000,100,0);
  ClaudeHistoryStore.record(c,two,now,20,0,-1,0);
  List<ClaudeHistoryStore.Sample> x=ClaudeHistoryStore.load(c,one,100),y=ClaudeHistoryStore.load(c,two,100);
  check(x.size()==2&&y.size()==1,"separate owners and missing window");
  check(x.get(0).used==0||x.get(1).used==0,"true zero preserved");
  check(y.get(0).used==20&&y.get(0).window==1,"correct owner and window");
  ClaudeHistoryStore.record(c,one,now,25,0,-1,0);x=ClaudeHistoryStore.load(c,one,100);
  check(x.size()==2,"same timestamp replaces only matching window");
  check(ClaudeHistoryStore.load(c,two,100).get(0).used==20,"replacement leaves other owner untouched");
  final int[] calls={0};boolean accepted=ClaudeHistoryStore.recordIf(c,one,now+1,90,0,91,0,()->++calls[0]<2);
  check(!accepted&&ClaudeHistoryStore.load(c,one,100).size()==2,"cancellation before commit rolls back both windows");
  calls[0]=0;
  boolean cleared=ClaudeHistoryStore.clearScopeIf(c,one,()->++calls[0]<2);
  check(!cleared&&ClaudeHistoryStore.load(c,one,100).size()==2,"cancelled clear rolls back before committing deletion");
  check(ClaudeHistoryStore.load(c,two,100).size()==1,"cancelled clear leaves other scopes untouched");
  boolean bad=false;try{ClaudeHistoryStore.load(c,"../bad",10);}catch(IllegalArgumentException e){bad=true;}check(bad,"invalid owner rejected");
  System.out.println("PASS Claude history production SQL owner isolation");
 }
}
