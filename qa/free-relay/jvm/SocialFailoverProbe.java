package net.developer.chromavisuals.friends;
import java.util.*;
import net.minecraft.client.Minecraft;
public final class SocialFailoverProbe {
  static Minecraft mc=new Minecraft();
  static void ok(boolean yes,String why){if(!yes)throw new AssertionError(why);}
  static void poll(java.util.function.BooleanSupplier condition,String stage)throws Exception{
    long end=System.nanoTime()+35_000_000_000L;
    do{SocialClient.tick(mc);if(condition.getAsBoolean())return;Thread.sleep(35);}while(System.nanoTime()<end);
    throw new AssertionError(stage+" timeout "+SocialClient.state().error());
  }
  public static void main(String[] args)throws Exception{
    SocialClient.configure(args[0],"FailoverProbe");
    poll(()->SocialClient.enabled()&&!SocialClient.state().busy(),"configure");
    String expected=args[1];
    if(expected.equals("fresh"))poll(()->SocialClient.state().fresh(),"legacy/fresh");
    else {
      poll(()->!SocialClient.state().fresh()&&!SocialClient.state().error().isEmpty(),"error on sync");
      ok(SocialClient.state().error().equals(expected),"error code mismatch: "+SocialClient.state().error());
    }
    System.out.println("CV_SYNC_NEGOTIATION_"+expected+"_PASS");
    // Don't call disable here: its intentional legacy /presence logout is not fallback.
  }
}