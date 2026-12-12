package com.shwan.quotaglass;

import java.util.*;
import java.net.*;
import java.security.*;
import com.shwan.quotaglass.core.QuotaSnapshot;

/** Actual ROM policy/catalogue and actual query/cache/publish path; Android/HTTP are recording adapters. */
public final class DeviceContract {
    static int checks;
    static void check(boolean ok, String why) { checks++; if (!ok) throw new AssertionError(why); }
    static Map<String,String> props(String... values) {
        Map<String,String> p = new HashMap<>();
        for (int i=0; i<values.length; i+=2) p.put(values[i],values[i+1]);
        return p;
    }
    static DeviceProfile device(String brand,String display,int sdk,Map<String,String> p) {
        return DeviceProfile.resolve(brand,brand,"MODEL",display,sdk,p);
    }
    public static void main(String[] args) throws Exception {
        Map<String,String> color=props("ro.build.version.oplusrom","V17.0","ro.vendor.oplus.regionmark","CN");
        for (int sdk=31;sdk<=37;sdk++) {
            Object[][] cases={
                {"OPPO","BUILD",color,DeviceProfile.SystemFamily.COLOR_OS},
                {"OnePlus","BUILD(CN01)",color,DeviceProfile.SystemFamily.COLOR_OS},
                {"OnePlus","BUILD",props(),DeviceProfile.SystemFamily.UNKNOWN},
                {"OPPO","BUILD",props(),DeviceProfile.SystemFamily.UNKNOWN},
                {"OnePlus","OxygenOS",color,DeviceProfile.SystemFamily.OXYGEN_OS},
                {"OnePlus","BUILD",props("ro.oxygen.version","15","ro.build.version.oplusrom","V15","ro.vendor.oplus.regionmark","CN"),DeviceProfile.SystemFamily.OXYGEN_OS},
                {"realme","BUILD",props("ro.build.version.realmeui","V6","ro.build.version.oplusrom","V15"),DeviceProfile.SystemFamily.REALME_UI},
                {"Xiaomi","BUILD",props("ro.mi.os.version.name","OS3","ro.build.version.oplusrom","V17"),DeviceProfile.SystemFamily.HYPER_OS},
                {"OnePlus","BUILD",props("ro.build.version.oplusrom","V17"),DeviceProfile.SystemFamily.UNKNOWN},
                {"OPPO","BUILD",props("ro.build.version.oplusrom"," unknown "),DeviceProfile.SystemFamily.UNKNOWN},
                {"OnePlus","BUILD(EX01)",color,DeviceProfile.SystemFamily.UNKNOWN},
                {"OPPO","LineageOS",color,DeviceProfile.SystemFamily.OTHER},
                {"Google","BUILD",props(),DeviceProfile.SystemFamily.UNKNOWN},
                {"Other","ColorOS 17",props(),DeviceProfile.SystemFamily.COLOR_OS}
            };
            for (Object[] row:cases) {
                @SuppressWarnings("unchecked") Map<String,String> evidence=(Map<String,String>)row[2];
                DeviceProfile p=device((String)row[0],(String)row[1],sdk,evidence);
                boolean supported=row[3]==DeviceProfile.SystemFamily.COLOR_OS && sdk>=36;
                check(p.system==row[3] && p.fluidCloudSupported()==supported
                        && (SystemSurfaces.resolve(p)!=null)==(supported || p.system==DeviceProfile.SystemFamily.HYPER_OS),
                        "ROM matrix: "+row[0]+"/"+row[1]+"/API"+sdk);
            }
        }
        DeviceProfile hyper=device("Xiaomi","HyperOS",37,props());
        check(SystemSurfaces.resolve(hyper)!=null,"HyperOS has a shipped integration");
        SystemSurfaceAdapter fake=new FutureSurface();
        check(SystemSurfaces.resolve(hyper,Arrays.asList(fake)).title().equals("超级岛"),
                "future registered adapter owns its name; synthetic adapter only");
        check(SystemSurfaces.resolve(hyper,Arrays.asList(fake,fake))==null,"ambiguous adapters fail closed");
        FeatureModule module=new FeatureModule(){
            public String id(){return "example.test";} public int route(){return 1000;}
            public String title(){return "Example";} public Placement placement(){return Placement.UPDATES;}
            public void settings(FeatureUi ui){}
        };
        FeatureRegistry registry=new FeatureRegistry(Arrays.asList(module));
        check(registry.route(1000)==module && registry.route(7)==null,"module has stable independent route");
        try { new FeatureRegistry(Arrays.asList(module,module));throw new AssertionError("duplicate accepted"); }
        catch(IllegalArgumentException expected){checks++;}
        try {registry.available(FeatureModule.Placement.UPDATES,hyper).clear();throw new AssertionError("mutable result");}
        catch(UnsupportedOperationException expected){checks++;}
        check(AppFeatures.REGISTRY.available(FeatureModule.Placement.DISPLAY,hyper).size()==3,
                "adapted HyperOS offers widget, notifications and island");

        Security.addProvider(new HostSafety.Provider());
        URL.setURLStreamHandlerFactory(protocol -> "https".equals(protocol) ? new URLStreamHandler(){
            protected URLConnection openConnection(URL url){return new SafetyRegression.Connection(url);}
        }:null);
        DeviceProfile[] environments={device("OnePlus","BUILD(CN01)",36,color),
                device("Google","BUILD",37,props()),hyper,device("OPPO","BUILD",35,color)};
        for(DeviceProfile p:environments){
            android.os.Build.VERSION.SDK_INT=p.sdk;DeviceCapabilities.override=p;
            MainActivity c=new MainActivity();ArchitectureRegression.setup(c);
            Store.p(c).edit().putBoolean("flash",true).apply();SafetyRegression.paths.clear();
            com.shwan.quotaglass.repository.QuotaRepository.Receipt r=QueryClient.queryManual(c,true);
            android.os.Handler.drain();
            check(r!=null&&r.snapshot.error==QuotaSnapshot.Error.NONE&&SafetyRegression.paths.size()==1,
                    "ROM gate cannot change successful query "+p.system);
            check(c.manager.active.containsKey(Surfaces.ID),"regular quota notification retained "+p.system);
            check(c.manager.active.containsKey(Surfaces.LIVE)==p.fluidCloudSupported(),
                    "real live publication eligibility "+p.system+"/"+p.sdk);
            check(Store.p(c).getBoolean("flash",false),"fallback preserves saved user intent "+p.system);
        }
        MainActivity owner=new MainActivity();ArchitectureRegression.setup(owner);
        QuotaRevision first=QuotaRevision.capture(owner);final int[] publications={0};
        check(first.isCurrent()&&first.runIfCurrent(()->publications[0]++),"current public revision can execute");
        QueryClient.queryManual(owner,false);
        check(!first.isCurrent()&&!first.runIfCurrent(()->publications[0]++),"new query invalidates older public revision");
        QuotaRevision second=QuotaRevision.capture(owner);Vault.clear(owner);
        check(!second.runIfCurrent(()->publications[0]++)&&publications[0]==1,"logout rejects deferred publication");
        QuotaRevision current=QuotaRevision.capture(owner);
        check(!current.runIfCurrent(()->{throw new IllegalStateException("fixture service failure");}),
                "optional feature failure is contained by revision guard");
        check(current.isCurrent(),"optional publication failure cannot change quota revision");
        System.out.println("PASS V0.41.8 device/registry/publication "+checks+" assertions; ROM fixtures, real coordinator, no physical device");
    }
    static class FutureSurface implements SystemSurfaceAdapter {
        public String id(){return "test.hyper";} public String title(){return "超级岛";}
        public boolean supports(DeviceProfile d){return d.system==DeviceProfile.SystemFamily.HYPER_OS;}
        public String explanation(){return "test-only integration";}public void settings(FeatureUi ui){ui.note(title());}
        public void show(android.content.Context c,QuotaRevision r,String n){}public void refresh(android.content.Context c,QuotaRevision r){}
        public void querying(android.content.Context c,QuotaRevision r){}public void completed(android.content.Context c,QuotaRevision r){}
        public String status(android.content.Context c){return "test only";}
    }
}
