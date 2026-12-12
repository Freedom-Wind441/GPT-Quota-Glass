package com.shwan.quotaglass;

import android.content.Context;
import android.view.*;
import android.widget.*;

public class PreviewTest {
    static int checks;
    static void check(boolean value,String message) { checks++;if(!value)throw new AssertionError(message); }
    static void contents(LivePreview preview,Context c) {
        int expected=c.mode==2?2:1;
        check(preview.rendered.getChildCount()==expected,"selected content count");
        for(int i=0;i<expected;i++) {
            int scope=c.mode==1?2:i+1;
            LinearLayout item=(LinearLayout)preview.rendered.getChildAt(i);
            check(item.getChildAt(0).content.equals("scope"+scope+" "+(c.unknown?"—":scope==1?"18%":"35%")),"quota label follows selection");
            QuotaMeter meter=(QuotaMeter)item.getChildAt(1);
            check(meter.scope==scope&&meter.unknown==c.unknown,"bar follows the same snapshot");
            LinearLayout.LayoutParams bar=(LinearLayout.LayoutParams)meter.params;
            check(bar.width==-1&&bar.height==6&&bar.topMargin==8&&bar.bottomMargin==8,"bar fills card content with shared spacing");
            check(item.getChildAt(2).content.equals("reset"+scope)&&item.getChildAt(3).content.equals("freshness"+scope),"metadata stays below bar");
        }
    }
    public static void main(String[] args) {
        Context c=new Context();LivePreview p=new LivePreview(c);p.onAttachedToWindow();
        TextView title=p.title;GlassLayout card=p.card;LinearLayout initial=p.rendered;
        check(c.prefs.listeners==1,"one attached preference listener");
        check(p.state.visibility==View.GONE,"normal status does not duplicate quota label");
        contents(p,c);p.update();check(p.rendered==initial,"unchanged frame retains views");
        c.remaining=.184;p.update();check(p.rendered!=initial,"fresh progress refreshes even when the rounded label is unchanged");c.remaining=.18;
        for(int i=0;i<60;i++) {
            c.mode=i%3;p.onSharedPreferenceChanged(c.prefs,"live_mode");p.onSharedPreferenceChanged(c.prefs,"quota");
            check(View.queue.size()==1,"callbacks coalesced");View.drain();contents(p,c);
            check(p.title==title&&p.card==card&&card.getChildCount()==2,"header and card retained, one rendered content group");
        }
        c.error=true;p.update();check(p.state.visibility==View.VISIBLE&&p.state.content.equals("Network unavailable"),"error state is visible");
        c.unknown=true;p.update();contents(p,c);c.error=false;p.update();check(p.state.visibility==View.GONE,"error state clears on recovery");
        for(int mode=0;mode<3;mode++){LinearLayout before=p.rendered;c.material=mode;p.update();if(mode>0)check(p.rendered!=before,"material changes refresh preview fingerprint");}
        LinearLayout before=p.rendered;c.font=3;p.update();check(p.rendered!=before,"font change refreshes text");
        before=p.rendered;c.transparency=80;p.update();check(p.rendered!=before,"transparency change refreshes material");
        before=p.rendered;c.seed=45;p.update();check(p.rendered!=before,"color change refreshes preview");
        c.mode=2;for(int i=0;i<100;i++)p.onSharedPreferenceChanged(c.prefs,"live_mode");
        check(View.queue.size()==1,"one pending update after rapid changes");p.onDetachedFromWindow();
        check(View.queue.isEmpty()&&c.prefs.listeners==0,"detach releases listener and pending work");
        check(p.clears==0&&card.clears==0,"no clear-all intermediate frame");
        check(RemoteViews.applies==0&&RemoteViews.reapplies==0,"preview does not inflate system notification UI");
        check(c.frames>0&&!c.framed,"snapshot frame always closes");
        System.out.println("PASS "+checks+" production LivePreview content/lifecycle/coalescing/theme checks; framework/content/meter substitutes, no Android layout or GPU evidence");
    }
}
