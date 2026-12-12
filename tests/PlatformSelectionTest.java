import com.shwan.quotaglass.core.PlatformSelection;

public final class PlatformSelectionTest {
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args){
        check(PlatformSelection.normalize(null).equals("codex"),"upgrades preserve Codex");
        check(PlatformSelection.normalize("claude").equals("claude"),"Claude selected");
        check(PlatformSelection.normalize("unknown").equals("codex"),"unknown does not select imaginary platform");
        check(PlatformSelection.forCodexNotification("claude",true).equals("codex"),"Codex notification selects Codex");
        check(PlatformSelection.forCodexNotification("claude",false).equals("claude"),"unrelated intent preserves platform");
        check(PlatformSelection.normalize("gemini").equals("gemini"),"Gemini selected");
        check(PlatformSelection.forCodexNotification("gemini",false).equals("gemini"),"Gemini preserved");
        PlatformSelection.Drag three = new PlatformSelection.Drag();
        check(three.move(50,70,10,10,90,10,50,70,15)==2,"enter Gemini target");
        check(three.release()==2,"release selects Gemini");
        PlatformSelection.Drag d=new PlatformSelection.Drag();
        check(d.move(10,10,10,10,70,10,15)==0,"enter first target");
        check(d.move(11,10,10,10,70,10,15)==-1,"remaining in target is silent");
        check(d.move(40,40,10,10,70,10,15)==-1,"leaving has no tick");
        check(d.move(70,10,10,10,70,10,15)==1,"enter second target");
        check(d.release()==1,"release selects current target");
        check(d.release()==-1,"duplicate release inert");
        d.move(10,10,10,10,70,10,15);d.cancel();check(d.release()==-1,"cancel cannot select");
        System.out.println("PASS platform selection state and drag");
    }
}
