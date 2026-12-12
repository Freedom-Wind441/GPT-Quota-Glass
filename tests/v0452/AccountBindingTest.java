package com.shwan.quotaglass;
import android.content.Context;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
public final class AccountBindingTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 static String token(String subject,String account){String json="{\"sub\":\""+subject+"\",\"https://api.openai.com/auth\":{\"chatgpt_account_id\":\""+account+"\"}}";return "x."+Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8))+".sig";}
 public static void main(String[] args) throws Exception {
  try {
   Context c=new Context();Store.p(c).edit().putString("session","synthetic-encrypted-A").apply();long epoch=QueryState.generation(c);String old=QuotaHistoryStore.currentAccount(c);
   String firstToken=token("user-a","account-a");
   check(!CodexAccountBinding.bindVerified(c,firstToken,epoch),"first observation keeps owner");
   String persisted=Store.p(c).getAll().toString();
   check(!persisted.contains(firstToken) && !persisted.contains("user-a") && !persisted.contains("account-a"),"binding does not persist token or raw claims");
   Store.p(c).edit().putString("session","synthetic-encrypted-new").remove(QuotaHistoryStore.ACCOUNT).apply();long newEpoch=QueryState.generation(c);String provisional=QuotaHistoryStore.currentAccount(c);
   check(!old.equals(provisional),"new auth starts isolated");
   check(CodexAccountBinding.bindVerified(c,token("user-a","account-a"),newEpoch),"validated same account rebound");
   check(old.equals(QuotaHistoryStore.currentAccount(c)),"same account retrieves old owner");
   check(epoch!=QueryState.generation(c),"old operations fenced");
   Store.p(c).edit().putString("session","synthetic-third").remove(QuotaHistoryStore.ACCOUNT).apply();long third=QueryState.generation(c);String separate=QuotaHistoryStore.currentAccount(c);
   check(!CodexAccountBinding.bindVerified(c,token("user-b","account-b"),third),"new account remains isolated");
   check(separate.equals(QuotaHistoryStore.currentAccount(c)) && !old.equals(separate),"new owner independent");
   check(!CodexAccountBinding.bindVerified(c,"malformed",third),"missing claims never binds");
   check(!CodexAccountBinding.bindVerified(c,token("user-a","account-a"),epoch),"stale query never binds");
   System.out.println("PASS verified account rebinding and stale request fence");
  }finally{java.lang.reflect.Field f=QuotaHistoryStore.class.getDeclaredField("WORKER");f.setAccessible(true);((ExecutorService)f.get(null)).shutdown();}
 }
}
