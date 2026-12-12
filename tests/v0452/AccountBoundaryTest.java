package com.shwan.quotaglass;
import android.content.Context;
import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.core.QuotaSnapshot.*;
import com.shwan.quotaglass.repository.QuotaRepository;
import java.util.*;
public final class AccountBoundaryTest {
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    public static void main(String[] args) throws Exception {
      try {
        Context c=new Context();Store.p(c).edit().putString("session","synthetic-session-A").putString(QuotaHistoryStore.ACCOUNT,"local-owner-A").apply();
        AndroidQuotaCache cache=new AndroidQuotaCache(c);long epoch=cache.generation();
        Period p=new Period("openai:codex:primary",OptionalLong.of(18000),OptionalDouble.of(.8),OptionalLong.empty(),OptionalLong.of(100),State.KNOWN,Source.ACCOUNT_API,Freshness.FRESH);
        boolean rejected=false;try {cache.commit(epoch,new QuotaRepository.Batch("openai:codex:",Arrays.asList(p)),QuotaSnapshot.Error.NONE,100);}catch(IllegalArgumentException ex){rejected=true;}
        check(rejected,"ownerless batch rejected before write");
        check(!Store.p(c).contains("v1"),"ownerless batch never writes");
        Account wrong=new Account("openai",Optional.of("local-owner-B"),Authentication.AUTHENTICATED);rejected=false;
        try{cache.commit(epoch,new QuotaRepository.Batch("openai:codex:",Arrays.asList(p),wrong),QuotaSnapshot.Error.NONE,100);}catch(IllegalArgumentException ex){rejected=true;}
        check(rejected,"different account rejected");
        Account foreign=new Account("other",Optional.of("local-owner-A"),Authentication.AUTHENTICATED);rejected=false;
        try{cache.commit(epoch,new QuotaRepository.Batch("openai:codex:",Arrays.asList(p),foreign),QuotaSnapshot.Error.NONE,100);}catch(IllegalArgumentException ex){rejected=true;}
        check(rejected,"different provider rejected before write");
        Account good=new Account("openai",Optional.of("local-owner-A"),Authentication.AUTHENTICATED);
        check(cache.commit(epoch,new QuotaRepository.Batch("openai:codex:",Arrays.asList(p),good),QuotaSnapshot.Error.NONE,100)!=null,"matching owner accepted");
        Store.p(c).edit().putString(QuotaHistoryStore.ACCOUNT,"local-owner-B").apply();
        check(cache.commit(epoch,new QuotaRepository.Batch("openai:codex:",Arrays.asList(p),good),QuotaSnapshot.Error.NONE,101)==null,"old epoch rejected on owner change");
        System.out.println("PASS actual cache requires and fences owner identity");
      } finally {java.lang.reflect.Field f=QuotaHistoryStore.class.getDeclaredField("WORKER");f.setAccessible(true);((java.util.concurrent.ExecutorService)f.get(null)).shutdown();}
    }
}
