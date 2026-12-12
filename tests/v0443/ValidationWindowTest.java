package com.shwan.quotaglass;
import java.util.*;
public class ValidationWindowTest {
 public static void main(String[]a)throws Exception {
  for(int scenario=0;scenario<7;scenario++) {
   final int mode=scenario;List<String> events=new ArrayList<>();
   HyperOsValidationWindow.Port port=new HyperOsValidationWindow.Port(){
    public boolean block(){events.add("block");if(mode==1)throw new IllegalStateException();return mode!=2;}
    public boolean restore(){events.add("restore");return mode!=4;}
    public void pause(long ms)throws InterruptedException{events.add("wait:"+ms);if(mode==3)throw new InterruptedException();}
   };
   boolean posted=HyperOsValidationWindow.run(port,()->mode!=5,()->{events.add("notify");if(mode==6)throw new IllegalStateException();});
   if(events.isEmpty())throw new AssertionError("missing privileged validation window");
   if(!events.get(events.size()-1).equals("restore"))throw new AssertionError("every partial arm restores");
   if(scenario==0&&!events.equals(Arrays.asList("block","notify","wait:200","restore")))throw new AssertionError(events);
   if(posted!=(scenario==0))throw new AssertionError("failure must not count as accepted");
   Thread.interrupted();
  }
  System.out.println("PASS validation window: success, partial arm, denial, interruption, restore failure, cancelled revision, notify failure");
 }
}
