package net.developer.chromavisuals.friends;
import java.nio.file.*;import java.util.*;import java.util.function.*;
import net.minecraft.client.Minecraft;
public final class SocialJvmProbe {
  static Minecraft mc=new Minecraft();static Path sync;static String who,other,peer;
  static void ok(boolean x,String task){if(!x)throw new AssertionError(who+": "+task);}
  static void mark(String k,String v)throws Exception{var tmp=sync.resolve(who+"."+k+".tmp");Files.writeString(tmp,v);Files.move(tmp,sync.resolve(who+"."+k),StandardCopyOption.ATOMIC_MOVE);}
  static void waitFor(BooleanSupplier test,String s)throws Exception{long dl=System.nanoTime()+125_000_000_000L;do{SocialClient.tick(mc);if(test.getAsBoolean())return;Thread.sleep(30);}while(System.nanoTime()<dl);throw new AssertionError(who+": "+s+" timeout ["+SocialClient.state().error()+"]");}
  static void otherMarked(String k)throws Exception{waitFor(()->Files.exists(sync.resolve(other+"."+k)),k);}
  static SocialClient.Peer friend(){return SocialClient.state().friends().stream().filter(p->p.id().equals(peer)).findFirst().orElse(null);}
  static void syncOp(String k)throws Exception{mark(k,"ok");otherMarked(k);}
  static void cmdReady()throws Exception{waitFor(()->!SocialClient.state().busy(),"idle");}
  public static void main(String[] args)throws Exception{
    who=args[0];other=who.equals("A")?"B":"A";boolean a=who.equals("A");sync=Path.of(args[1]);
    mc.player=new Object();mc.level=new Object();mc.server=new Minecraft.Server(a?"cedar.skies.example.org:25565":"maple.skies.example.org:25566");
    SocialClient.tick(mc);ok(!SocialClient.enabled()&&!SocialClient.shareServer()&&SocialClient.state().self()==null,"fresh installation must not have relay/account");
    SocialClient.configure(args[2],a?"CedarTown":"MapleGrove");
    waitFor(()->SocialClient.state().self()!=null&&SocialClient.state().fresh()&&!SocialClient.state().busy(),"opt in");
    mark("id",SocialClient.state().self().id());otherMarked("id");peer=Files.readString(sync.resolve(other+".id"));ok(!peer.equals(SocialClient.state().self().id()),"independent identities");
    if(a){SocialClient.request(peer);waitFor(()->SocialClient.state().outgoing().stream().anyMatch(p->p.id().equals(peer)),"outgoing");mark("requested","ok");}
    else{otherMarked("requested");waitFor(()->SocialClient.state().incoming().stream().anyMatch(p->p.id().equals(peer)),"incoming");ok(friend()==null,"request not friendship");SocialClient.accept(peer);}
    waitFor(()->SocialClient.state().fresh()&&friend()!=null&&friend().online(),"accepted, online");ok(friend().server()==null,"default server hidden");
    syncOp("initial");SocialClient.setShareServer(true);
    String expect=a?"maple.skies.example.org:25566":"cedar.skies.example.org:25565";
    waitFor(()->friend()!=null&&expect.equals(friend().server()),"distinct public server: "+expect);
    System.out.println(who+" PASS independent identity/exact other server/opt-in visibility");
    syncOp("visible");SocialClient.openChat(peer);waitFor(()->SocialClient.chatPeer().equals(peer),"chat opened");
    String sent=a?"Привет с Cedar!":"Got it, Maple here 🌲";cmdReady();SocialClient.send(peer,sent);
    String received=a?"Got it, Maple here 🌲":"Привет с Cedar!";
    waitFor(()->SocialClient.messages().stream().anyMatch(m->m.from().equals(peer)&&m.text().equals(received))&&SocialClient.messages().stream().anyMatch(m->m.to().equals(peer)&&m.text().equals(sent)),"each direction and speaker");
    System.out.println(who+" PASS both directions, UTF-8 DM");
    syncOp("dm");
    if(a){
      net.developer.chromavisuals.module.overview.StreamerModeModule.hidden=true;
      mark("mask","ok");otherMarked("seenmask");
      ok(SocialClient.shareServer(),"mask must not silently revoke explicit contact sharing setting");
      net.developer.chromavisuals.module.overview.StreamerModeModule.hidden=false;
      mark("unmask","ok");
    } else {
      otherMarked("mask");waitFor(()->friend()!=null&&friend().online()&&friend().server()==null,"streamer override hides own server on relay");
      mark("seenmask","ok");otherMarked("unmask");waitFor(()->friend()!=null&&"cedar.skies.example.org:25565".equals(friend().server()),"sharing resumes after leaving streamer mode");
    }
    syncOp("strprivacy");System.out.println(who+" PASS streamer overrides disclosed server without changing consent");
    if(a){SocialClient.setShareServer(false);mark("hid","ok");}
    else{otherMarked("hid");waitFor(()->friend()!=null&&friend().online()&&friend().server()==null,"hide server without losing online");mc.server=new Minecraft.Server("lobby.skies.example.org:25570");}
    if(a)waitFor(()->friend()!=null&&"lobby.skies.example.org:25570".equals(friend().server()),"live server change");
    syncOp("switched");if(!a){cmdReady();SocialClient.remove(peer);}
    waitFor(()->SocialClient.state().friends().isEmpty()&&SocialClient.chatPeer().isEmpty()&&SocialClient.messages().isEmpty(),"remove revokes visible chat and history");
    cmdReady();SocialClient.send(peer,"no longer friends");ok("not_friends".equals(SocialClient.state().error()),"DM must be rejected");
    System.out.println(who+" PASS hide/switch server, friend removal, cleared conversation, no-DM-after-remove");
    syncOp("finished");SocialClient.disable();ok(!SocialClient.enabled()&&!SocialClient.shareServer(),"disable");System.out.println("SOCIAL_DUAL_JVM_PASS_"+who);
  }
}
