package net.developer.chromavisuals.friends;
import com.google.gson.*;import java.net.*;import java.net.http.*;import java.nio.file.*;import java.util.*;import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
public final class NicknameJvmProbe {
  static final Minecraft MC=new Minecraft();
  static String origin;
  static final HttpClient HTTP=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
  static void ok(boolean b,String s){if(!b)throw new AssertionError(s);}
  static void await(BooleanSupplier s,String stage)throws Exception{
    long end=System.nanoTime()+80_000_000_000L, next=0;
    do{
      if(System.nanoTime()>=next){SocialClient.refreshSoon();next=System.nanoTime()+4_000_000_000L;}
      SocialClient.tick(MC);if(s.getAsBoolean())return;Thread.sleep(45);
    }while(System.nanoTime()<end);
    throw new AssertionError(stage+" timeout: "+SocialClient.state().error());
  }
  static boolean idle(){return !SocialClient.state().busy();}
  static SocialClient.Peer member(String id){return SocialClient.state().friends().stream().filter(p->id.equals(p.id())).findFirst().orElse(null);}
  static JsonObject call(String path,String token,Map<String,?> body,int expected)throws Exception{
    if(!origin.matches("http://127\\.0\\.0\\.1:[0-9]+"))throw new AssertionError("isolated localhost only");
    var req=HttpRequest.newBuilder(URI.create(origin+"/v1/"+path)).timeout(java.time.Duration.ofSeconds(5)).header("Accept","application/json");
    if(token!=null)req.header("Authorization","Bearer "+token);
    if(body==null)req.GET();else req.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(new Gson().toJson(body)));
    var resp=HTTP.send(req.build(),HttpResponse.BodyHandlers.ofString());
    if(resp.statusCode()!=expected)throw new AssertionError(path.split("[?]")[0]+" unexpected status "+resp.statusCode());
    return JsonParser.parseString(resp.body()).getAsJsonObject();
  }
  record Remote(String id,String token){
    static Remote register(String nick)throws Exception{
      var r=call("register",null,Map.of("name",nick),201);return new Remote(r.get("id").getAsString(),r.get("token").getAsString());
    }
    void accept(String me)throws Exception{call("accept",token,Map.of("id",me),200);}
    void send(String me,String text)throws Exception{call("messages",token,Map.of("id",me,"text",text),201);}
    void online()throws Exception{call("presence",token,Map.of("online",true,"shareServer",true,"server","qa-maple.example.org:25566"),200);}
    void remove(String me)throws Exception{call("remove",token,Map.of("id",me),200);}
    JsonObject state()throws Exception{return call("state",token,null,200);}
  }
  public static void main(String[] args)throws Exception{
    origin=args[0];Path proof=Path.of(args[1]);boolean restart=args.length>2&&args[2].equals("restart");
    MC.player=new Object();MC.level=new Object();MC.server=new Minecraft.Server("qa-cedar.example.org:25565");
    if(restart){
      var lines=Files.readAllLines(proof);String me=lines.get(0),peer=lines.get(1);
      ok(SocialClient.enabled(),"explicit prior opt-in lost on restart");
      await(()->idle()&&SocialClient.state().fresh()&&SocialClient.state().self()!=null&&member(peer)!=null,"restored connection");
      ok(SocialClient.state().self().id().equals(me)&&SocialClient.state().self().name().equals("QAJvmRenamed"),"stable ID/name on restart");
      ok(SocialClient.savedDisplayName(origin).equals("QAJvmRenamed"),"saved display name on restart");
      SocialClient.openChat(peer);
      await(()->SocialClient.messages().stream().anyMatch(m->m.text().equals("Saved history")),"chat history on restart");
      System.out.println("NICK_JVM_PASS_RESTART");return;
    }
    ok(!SocialClient.enabled()&&SocialClient.state().self()==null,"unexpected pre-opt-in network state");
    ok(SocialClient.suggestedOrigin().startsWith("https://"),"default official suggestion missing");
    ok(SocialClient.validNickname("Player_123")&&!SocialClient.validNickname("Player\n"),"nickname grammar");
    SocialClient.configure(origin,"QAJvmCedar");
    await(()->idle()&&SocialClient.state().fresh()&&SocialClient.state().self()!=null,"opt-in");
    String me=SocialClient.state().self().id();
    ok(SocialClient.state().self().name().equals("QAJvmCedar"),"actual chosen game nick changed");
    Remote b=Remote.register("QAJvmMaple");b.online();
    SocialClient.requestByName("qajvmmAPLE");
    await(()->idle()&&SocialClient.state().outgoing().stream().anyMatch(p->p.id().equals(b.id)),"nickname invite");
    ok(SocialClient.state().friends().isEmpty(),"pending invitation falsely friend");
    b.accept(me);
    await(()->member(b.id)!=null&&member(b.id).online()&&"qa-maple.example.org:25566".equals(member(b.id).server()),"accepted by nickname");
    SocialClient.openChat(b.id);
    SocialClient.send(b.id,"From actual Java client");
    await(()->idle()&&SocialClient.messages().stream().anyMatch(m->m.text().equals("From actual Java client")),"outgoing DM");
    b.send(me,"Привет игроку 🌱");
    await(()->SocialClient.messages().stream().anyMatch(m->m.text().equals("Привет игроку 🌱")),"incoming DM");
    SocialClient.renameCurrent("QAJvmRenamed");
    await(()->idle()&&SocialClient.state().self().name().equals("QAJvmRenamed"),"rename");
    ok(me.equals(SocialClient.state().self().id())&&SocialClient.savedDisplayName(origin).equals("QAJvmRenamed")&&member(b.id)!=null,"rename must preserve id/persisted name/graph");
    ok(SocialClient.messages().stream().anyMatch(m->m.text().equals("Привет игроку 🌱")),"rename must preserve current history");
    ok(b.state().getAsJsonArray("friends").get(0).getAsJsonObject().get("name").getAsString().equals("QAJvmRenamed"),"rename not visible to peer");
    System.out.println("NICK_JVM_PASS exact-name invite, actual two-way DM, stable authenticated rename and saved identity");
    SocialClient.remove(b.id);
    await(()->idle()&&member(b.id)==null&&SocialClient.chatPeer().isEmpty(),"friend removed");
    Remote duplicate=Remote.register("qajvmmaple");
    SocialClient.requestByName("QAJvmMaple");
    await(()->idle()&&"ambiguous_name".equals(SocialClient.state().error()),"duplicate nickname refusal");
    ok(SocialClient.state().outgoing().isEmpty()&&SocialClient.state().friends().isEmpty(),"ambiguous request leaked relationship");
    SocialClient.request(b.id);await(()->idle()&&SocialClient.state().outgoing().stream().anyMatch(p->p.id().equals(b.id)),"legacy explicit ID fallback");
    b.accept(me);await(()->idle()&&member(b.id)!=null,"accepted explicit old code");
    SocialClient.openChat(b.id);b.send(me,"Saved history");
    await(()->SocialClient.messages().stream().anyMatch(m->m.text().equals("Saved history")),"history fixture");
    Files.write(proof,List.of(me,b.id));
    System.out.println("NICK_JVM_PASS duplicate refused and legacy ID resolved distinct intended identity");
  }
}
