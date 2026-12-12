package com.shwan.quotaglass;
import com.shwan.quotaglass.core.QuotaSnapshot;
public final class FrameContract {
 static int checks;static void check(boolean value,String label){checks++;if(!value)throw new AssertionError(label);}
 public static void main(String[] args)throws Exception {
  java.security.Security.addProvider(new HostSafety.Provider());MainActivity context=new MainActivity();ArchitectureRegression.setup(context);
  Store.frame(context,()->{
   check(!Thread.holdsLock(Vault.class),"render callback outside account lock");
   QuotaSnapshot snapshot=Store.snapshot(context,1);long version=Store.frameVersion(context),generation=Store.frameGeneration(context);
   synchronized(Vault.class){QueryState.changed(context);}
   check(Store.snapshot(context,2)==snapshot,"nested render immutable snapshot");
   QuotaRevision revision=QuotaRevision.capture(context);
   check(revision.snapshot==snapshot&&revision.version==version&&revision.generation==generation,"revision keeps captured frame metadata");
   check(!revision.isCurrent(),"new data invalidates old frame");check(!revision.runIfCurrent(()->{throw new AssertionError("stale frame published");}),"stale frame cannot publish");
   Store.withSnapshot(snapshot,()->check(Store.frameVersion(context)!=version,"explicit publication does not inherit frame metadata"));
   check(Store.frameVersion(context)==version,"nested frame metadata restored");
  });
  synchronized(Vault.class){check(Store.frameVersion(context)==QueryState.version(context),"threadlocal frame released");}
  try{Store.frame(context,()->{throw new IllegalStateException("fixture");});}catch(IllegalStateException expected){}
  Store.frame(context,()->check(!Thread.holdsLock(Vault.class),"exception releases frame and lock"));
  System.out.println("PASS "+checks+" production Store/QuotaRevision frame consistency and lock assertions");
 }
}
