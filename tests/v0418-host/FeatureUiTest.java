package com.shwan.quotaglass;

import android.view.*;
import android.widget.*;
import java.util.*;

/** Actual SettingsPages/FeaturePage and example module; recording View callbacks, not Android dispatch. */
public final class FeatureUiTest {
    static int checks;
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static View find(View v,String s){
        if(v.getVisibility()==View.GONE)return null;
        if(v instanceof TextView&&((TextView)v).getText().toString().equals(s))return v;
        if(v instanceof ViewGroup)for(View child:((ViewGroup)v).children){View found=find(child,s);if(found!=null)return found;}
        return null;
    }
    static void click(View root,String name){View v=find(root,name);check(v!=null,"visible: "+name);
        while(v.click==null&&!(v instanceof CompoundButton)&&v.parent!=null)v=v.parent;v.performClick();}
    static DeviceProfile device(String brand,String display){return DeviceProfile.resolve(brand,brand,"MODEL",display,37,Collections.emptyMap());}
    public static void main(String[] args){
        boolean future=args.length>0;
        DeviceProfile[] profiles={device("OnePlus","ColorOS 17"),device("OnePlus","OxygenOS 17"),
                device("Xiaomi","HyperOS 3"),device("Samsung","BUILD")};
        for(DeviceProfile p:profiles){
            DeviceCapabilities.override=p;MainActivity a=new MainActivity();
            a.pref.edit().putBoolean("flash",true).apply();Map<String,?> before=new HashMap<>(a.pref.getAll());
            SettingsPages.display(a);
            String expected=p.system==DeviceProfile.SystemFamily.COLOR_OS?"流体云"
                    :p.system==DeviceProfile.SystemFamily.HYPER_OS?"超级岛":null;
            check((find(a.page,"流体云")!=null)=="流体云".equals(expected),"display page ColorOS-only label "+p.system);
            check((find(a.page,"超级岛")!=null)=="超级岛".equals(expected),"display page adapter name "+p.system);
            check(find(a.page,"通知栏")!=null&&find(a.page,"桌面组件")!=null,"regular surfaces available "+p.system);
            check(a.pref.getAll().equals(before),"building hidden UI does not alter preferences "+p.system);
            a.page=new LinearLayout(a);a.currentScroll=a.page;SettingsPages.onboarding(a,a.page);
            check((find(a.page,"流体云")!=null)=="流体云".equals(expected),"OOBE shares ColorOS gate "+p.system);
            check((find(a.page,"超级岛")!=null)=="超级岛".equals(expected),"OOBE shares adapter name "+p.system);
            check(a.wizardSurfaceTitle().contains("流体云")=="流体云".equals(expected),"OOBE subtitle has no unsupported vendor name");
            a.section=-1;a.openSection(7);check((a.section==7)==(expected!=null),"direct route uses same gate "+p.system);
            if(p.system==DeviceProfile.SystemFamily.HYPER_OS){
                SettingsSurfacePage hyperPage=new SettingsSurfacePage(a,7);
                check(find(hyperPage,"显示样式")==null,"Xiaomi page has no ColorOS style selector");
                check(find(hyperPage,"测试超级岛")!=null,"Xiaomi preview action available");
            }
            if(expected==null){SettingsSurfacePage blocked=new SettingsSurfacePage(a,7);
                check(blocked.getVisibility()==View.GONE&&blocked.getChildCount()==0,"defensive surface constructor hides controls");}
        }
        DeviceCapabilities.override=profiles[0];MainActivity a=new MainActivity();
        FeatureModule controls=new FeatureModule(){
            public String id(){return "test.controls";}public int route(){return 1001;}
            public String title(){return "Controls";}public Placement placement(){return Placement.UPDATES;}
            public void settings(FeatureUi ui){ui.heading("Host controls");ui.note("Details");
                ui.toggle("Test toggle","example.toggle",false,on->{});
                ui.choice("Choice","example.choice",new String[]{"One","Two"},0,()->{});
                ui.value("Value",()->ui.snapshot().error.name());ui.action("Request",ui::refreshQuota);}
        };
        FeaturePage page=new FeaturePage(a,controls,false);a.page.addView(page);page.onAttachedToWindow();
        click(page,"Test toggle");check(a.pref.getBoolean("example.toggle",false),"host toggle writes user intent");
        click(page,"Two");check(a.pref.getInt("example.choice",0)==1,"host choice saves selection");
        click(page,"Request");check(a.queries==1,"host refresh reaches central query entry");
        a.pref.edit().putBoolean("example.toggle",false).apply();int writes=a.pref.commits;page.bind();
        check(!((CompoundButton)find(page,"Test toggle")).isChecked()&&a.pref.commits==writes,
                "programmatic rebinding cannot write preferences");
        a.paging=true;click(page,"Test toggle");click(page,"One");click(page,"Request");
        check(!a.pref.getBoolean("example.toggle",false)&&a.pref.getInt("example.choice",0)==1&&a.queries==1,
                "navigation transition rejects stale actions");
        a.paging=false;page.onDetachedFromWindow();page.attached=false;click(page,"Request");
        check(a.queries==1,"detached owner rejects late action");
        page.attached=true;page.onAttachedToWindow();click(page,"Request");check(a.queries==2,"reattach recovers current owner");
        FeaturePage example=new FeaturePage(a,new examples.RemainingFeature(),false);a.page.addView(example);
        check(find(example,"Quota snapshot")!=null&&find(example,"Refresh quota")!=null,
                "external-package source example builds with public interfaces and native host");
        System.out.println("PASS V0.41.8 feature UI "+checks+" assertions; future="+future+"; actual constructors, recording framework only");
    }
}
