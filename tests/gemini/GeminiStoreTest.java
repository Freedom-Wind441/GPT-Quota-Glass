package com.shwan.quotaglass;
import android.content.*;
import com.shwan.quotaglass.core.GeminiReading;
import com.shwan.quotaglass.data.GeminiWebParser;
import org.json.*;
import java.util.*;

public final class GeminiStoreTest {
    static final class Memory extends Context {
        final Map<String,Map<String,String>> files = new HashMap<>();
        @Override public SharedPreferences getSharedPreferences(String file, int mode) {
            Map<String,String> values = files.computeIfAbsent(file, ignored -> new HashMap<>());
            return new SharedPreferences() {
                public String getString(String key,String fallback) { return values.getOrDefault(key,fallback); }
                public Editor edit() {
                    return new Editor() {
                        final Map<String,String> edits = new HashMap<>();
                        final Set<String> removals = new HashSet<>();
                        public Editor putString(String key,String value) { edits.put(key,value);return this; }
                        public Editor remove(String key) { removals.add(key);return this; }
                        public void apply() { for(String key:removals)values.remove(key);values.putAll(edits); }
                    };
                }
            };
        }
    }
    static void check(boolean value,String why) { if(!value)throw new AssertionError(why); }
    public static void main(String[] args) {
        Memory context = new Memory();
        GeminiReading first = new GeminiReading("one@example.test","",20d,30d,0,0,100);
        GeminiReading second = new GeminiReading("two@example.test","",70d,80d,0,0,200);
        check(GeminiStore.current(context)==null,"empty remains unknown");
        context.getSharedPreferences("gemini_observations_v1", 0).edit().putString(
                "history_" + first.accountKey(),
                new JSONArray().put(new JSONObject(GeminiWebParser.save(
                        new GeminiReading(first.account, "", 10d, null, 0, 0, 50)))).toString()).apply();
        GeminiStore.save(context,first,"https://gemini.google.com/u/1/usage");
        GeminiStore.save(context,second,"https://gemini.google.com/u/2/usage");
        check(GeminiStore.route(context,first).isEmpty(),"reader never reuses a different account route");
        check(GeminiStore.route(context,second).endsWith("/u/2/usage"),"exact bound route");
        try {
            GeminiStore.save(context,first);
            throw new AssertionError("stale write accepted");
        } catch (IllegalArgumentException expected) {
            check(GeminiStore.published(context).account.equals(second.account),"stale write fenced");
        }
        check(GeminiStore.current(context).account.equals(second.account),"latest account selected");
        check(GeminiStore.observations(context,first).size()==2,"first account history preserved");
        check(GeminiStore.observations(context,second).size()==1,"second history isolated");
        for(int i=1;i<=105;i++)GeminiStore.save(context,new GeminiReading(first.account,"",0d,null,0,0,300+i));
        GeminiReading latest = GeminiStore.current(context);
        check(GeminiStore.observations(context,latest).size()==107,"new format retains more than 100 samples");
        check(GeminiStore.observations(context,latest).get(0).observedAt==50,"legacy data retained");
        check(GeminiStore.current(context).fiveUsed==0 && GeminiStore.current(context).weekUsed==null,"cache zero and unknown preserved");
        GeminiStore.disconnect(context);
        check(GeminiStore.current(context)==null,"logout removes current selection");
        check(GeminiStore.observations(context,latest).size()==107,"logout retains history");
        check(context.files.size()==1 && context.files.containsKey("gemini_observations_v1"),"writes only Gemini namespace");
        System.out.println("PASS production Gemini store account isolation, zero, retention and logout");
    }
}
