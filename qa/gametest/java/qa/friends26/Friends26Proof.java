package qa.friends26;

import net.developer.chromavisuals.ModConfig;
import com.mojang.authlib.GameProfile;
import net.developer.chromavisuals.module.pvp.dummy.DummyServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.gui.*;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.friends.*;
import net.developer.chromavisuals.module.hud.FriendsHudModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Independent QA mod: both builds see the same production methods, names, scale and 2D lighting card.
 * The independent in-world shot also uses the real registered in-game HUD element. No real accounts. */
public final class Friends26Proof implements FabricClientGameTest {
    private static final String KEY="key.chromavisuals.open_friends";
    private static final boolean CANDIDATE="candidate".equals(System.getenv("CV_MODE"));
    private final Path proof=Path.of(System.getenv("CV_PROOF")), relay=Path.of(System.getenv("CV_RELAY"));
    private ClientGameTestContext ctx;
    private static void ok(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static void data(String s){System.out.println("CHROMA26_NATIVE_DATA "+s);}
    private static String read(Path p){try{return Files.readString(p).strip();}catch(Exception e){throw new AssertionError(e);}}
    private void snap(String name){
        ctx.getInput().setCursorPos(3,3);ctx.waitTicks(10);
        AtomicBoolean done=new AtomicBoolean();
        ctx.runOnClient(mc->Screenshot.takeScreenshot(mc.getMainRenderTarget(),img->{
            try(img){img.writeToFile(proof.resolve(name+".png"));done.set(true);}catch(Exception e){throw new AssertionError(e);}
        }));
        ctx.waitFor(mc->done.get(),400);
    }
    private void press(int key){ctx.getInput().pressKey(key);ctx.waitTicks(5);}
    private void noScreen(){ctx.waitFor(mc->mc.screen==null,450);}
    private void expect(Class<? extends Screen> k){ctx.waitFor(mc->k.isInstance(mc.screen),450);}
    private static KeyMapping mapping(Minecraft mc){
        return Arrays.stream(mc.options.keyMappings).filter(k->KEY.equals(k.getName())).findFirst().orElse(null);
    }
    private static void selectRowForRebind(KeyBindsScreen screen, KeyMapping mapping){
        // Isolate row selection from scrolling/localization. The following physical key is handled
        // by vanilla's own KeyBindsScreen rather than by setKey(), a synthetic click or test dispatch.
        try{
            var f=KeyBindsScreen.class.getDeclaredField("selectedKey");
            f.setAccessible(true);f.set(screen,mapping);
        }catch(ReflectiveOperationException e){throw new AssertionError("vanilla selected binding row",e);}
    }
    static void injectTab(Minecraft mc){
        var server=mc.getSingleplayerServer();ok(server!=null,"integrated server");
        final double x=mc.player.getX(),y=mc.player.getY(),z=mc.player.getZ();
        server.execute(()->{
            // A real TAB entry is broadcast by the embedded server, not a mocked Friends.book() row.
            var bot=DummyServerPlayer.spawn(server,server.overworld(),
                new GameProfile(UUID.fromString("249ea5c2-1df0-46a6-aac1-2e8ab6b0cc0e"),"MapleEcho"),
                new DummyServerPlayer.Brain(){public void tick(DummyServerPlayer p){}public boolean onDeath(DummyServerPlayer p,DamageSource src){return true;}public boolean knockback(){return false;}},
                x+4,y,z+3,0);
            bot.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        });
    }
    private static Object member(Object o,String member){
        for(Class<?> t=o.getClass();t!=null;t=t.getSuperclass()){
            try {var f=t.getDeclaredField(member);f.setAccessible(true);return f.get(o);}
            catch(NoSuchFieldException ignored){}catch(ReflectiveOperationException e){throw new AssertionError(e);}
        }
        throw new AssertionError("Missing "+member);
    }
    private void typingCheck(Screen screen){
        double[] xy=ctx.computeOnClient(mc->{
            TextField e=(TextField)member(screen,"input");float scale=(float)member(screen,"ui")*mc.getWindow().getGuiScale();
            return new double[]{(e.x+e.w*.5)*scale,(e.y+e.h*.5)*scale};
        });
        ctx.getInput().setCursorPos(xy[0],xy[1]);ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);ctx.waitTicks(3);
        ctx.runOnClient(mc->ok(((TextField)member(screen,"input")).isFocused(),"field did not receive focus"));
        String before="";
        for(var ch:List.of("j","g")){
            press(ch.equals("j")?GLFW.GLFW_KEY_J:GLFW.GLFW_KEY_G);
            // Key and character events are independent in GLFW. Fabric may emulate keys without a character.
            String v=ctx.computeOnClient(mc->{ok(mc.screen==screen,"typing replaced Friends");return ((TextField)member(screen,"input")).value();});
            if(v.equals(before))ctx.getInput().typeChars(ch);
            before+=ch;
        }
        ctx.waitTicks(12);
        ctx.runOnClient(mc->ok(mc.screen==screen&&((TextField)member(screen,"input")).value().equals("jg"),"J/G did not type cleanly"));
        press(GLFW.GLFW_KEY_ESCAPE);
        ctx.runOnClient(mc->ok(mc.screen==screen&&!((TextField)member(screen,"input")).isFocused(),"first Escape did not only defocus"));
    }
    private void keyChecks(){
        ctx.runOnClient(mc->ok((mapping(mc)!=null)==CANDIDATE,"unexpected Controls binding registry entry"));
        press(GLFW.GLFW_KEY_G);
        if(!CANDIDATE){noScreen();data("Friends.25 control: G did not open Friends; no separate vanilla Controls binding.");return;}
        expect(FriendsScreen.class);
        ok(!SocialClient.enabled()&&read(relay.resolve("count")).equals("0"),"direct entry enabled network");
        Screen old=ctx.computeOnClient(mc->mc.screen);
        press(GLFW.GLFW_KEY_G);
        ctx.runOnClient(mc->ok(mc.screen==old,"typing shortcut closed/replaced Friends screen"));
        snap("friends-direct");
        typingCheck(old);
        press(GLFW.GLFW_KEY_ESCAPE);noScreen();
        // A bind press while another GUI is active must not be held over after closing it.
        press(GLFW.GLFW_KEY_J);expect(MyModMenuScreen.class);
        press(GLFW.GLFW_KEY_G);expect(MyModMenuScreen.class);press(GLFW.GLFW_KEY_ESCAPE);noScreen();
        ctx.waitTicks(8);ctx.runOnClient(mc->ok(mc.screen==null,"queued G reopened on returning to play"));
        ctx.runOnClient(mc->{
            KeyMapping mapping=mapping(mc);
            ok(mapping!=null&&mapping.isDefault()&&mapping.getDefaultKey().getValue()==GLFW.GLFW_KEY_G,"default physical G");
            KeyBindsScreen bindings=new KeyBindsScreen(null,mc.options);
            mc.setScreen(bindings);selectRowForRebind(bindings,mapping);
        });
        expect(KeyBindsScreen.class);press(GLFW.GLFW_KEY_K);
        ctx.runOnClient(mc->{ok(mc.screen instanceof KeyBindsScreen&&!mapping(mc).isDefault(),"vanilla remap");mc.options.save();mc.setScreen(null);});
        String options=read(FabricLoader.getInstance().getGameDir().resolve("options.txt"));
        ok(options.lines().anyMatch(l->l.contains(KEY)&&l.contains("key.keyboard.k")),"remapped key not persisted");
        press(GLFW.GLFW_KEY_G);noScreen();press(GLFW.GLFW_KEY_K);expect(FriendsScreen.class);
        press(GLFW.GLFW_KEY_ESCAPE);noScreen();
        ok(read(relay.resolve("count")).equals("0"),"local mode unexpectedly contacted server");
        String origin=read(relay.resolve("origin"));
        ok(origin.matches("http://127[.]0[.]0[.]1:[1-9][0-9]{0,4}"),"not loopback");
        ctx.runOnClient(mc->SocialClient.configure(origin,"LumenQA"));
        ctx.waitFor(mc->SocialClient.enabled()&&SocialClient.state().self()!=null&&SocialClient.state().fresh(),1800);
        press(GLFW.GLFW_KEY_K);expect(SocialScreen.class);snap("friends-cloud-direct");
        press(GLFW.GLFW_KEY_ESCAPE);noScreen();
        ctx.runOnClient(mc->{ok(SocialClient.enabled(),"back disabled cloud");SocialClient.disable();});
        press(GLFW.GLFW_KEY_K);expect(FriendsScreen.class);press(GLFW.GLFW_KEY_ESCAPE);noScreen();
        data("G opened local Friends directly. Vanilla Controls captured K and persisted options.txt; old G stopped, new K opened local/cloud by opt-in. Escape returned directly to play. J/G typed both letters into focused Friends field, first Escape defocused, next returned to play. G did not interrupt J/Friends or fire after leaving it.");
    }

    private static final int X=110,Y=145,IX=365,IY=145,IW=102,IH=27;
    private static final class LightingCard extends Screen {
        LightingCard(){super(Component.literal("HUD shadow calibration"));}
        @Override public boolean isPauseScreen(){return false;}
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
            Minecraft mc=Minecraft.getInstance();
            // A fixed backdrop isolates the alpha profile from moving clouds, mobs and player arm.
            // All HUD ink below is extracted by the actual shipped classes, not a recreated panel.
            g.fill(0,0,width,height,0xFFDFE7F0);
            g.fill(0,0,width,65,0xFFD3DEE9);
            g.fill(0,292,width,height,0xFFD3DEE9);
            g.text(mc.font,"CHROMAVISUALS   /   HUD",32,30,0xFF344056,false);
            g.text(mc.font,"LOCAL TAB",X,113,0xFF58677E,false);
            g.text(mc.font,"GLASS ISLAND",IX,113,0xFF58677E,false);
            g.text(mc.font,"Minecraft framebuffer   /   fixed lighting reference",32,height-40,0xFF46566C,false);
            g.nextStratum();UiTheme.resetTheme();HudStyle.beginFrame(mc);
            FriendsHudModule.INSTANCE.renderHud(g,mc.getDeltaTracker());
            HudStyle.island(g,IX,IY,IW,IH,1f);
            HudStyle.text(g,mc.font,"20 / 20",IX+10,IY+9,0xFFF2F3FA,1f);
        }
    }
    @Override public void runTest(ClientGameTestContext context){
        ctx=context;ctx.waitForScreen(TitleScreen.class);
        press(GLFW.GLFW_KEY_G);expect(TitleScreen.class);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();ctx.waitFor(mc->mc.player!=null&&mc.screen==null,450);
            ctx.runOnClient(mc->{ModConfig.descriptionsRussian=true;mc.options.guiScale().set(2);injectTab(mc);});
            ctx.getInput().resizeWindow(1240,800);
            ctx.waitFor(mc->mc.getConnection()!=null&&mc.getConnection().getListedOnlinePlayers().stream().anyMatch(p->"MapleEcho".equals(p.getProfile().name())),700);
            ctx.waitTicks(12);
            ctx.runOnClient(mc->{
                ModConfig.hudStyle=HudStyle.GLASS;ModConfig.hudEnabled=true;ModConfig.hudOpacity=1f;
                ModConfig.hudRadius=5;ModConfig.hudShadow=true;ModConfig.hudSyncAccent=false;ModConfig.hudRainbow=false;
                var h=FriendsHudModule.INSTANCE;h.hudSource.setIndex(FriendsHudRoster.LOCAL);
                h.showOffline.set(true);h.setHudPosition(X,Y);
                Friends.sync(true);
                String localName="MapleEcho";
                ok(Friends.book().add(localName)==FriendBook.Result.ADDED,"synthetic local player");
                ok(Friends.book().add("NightMoss")==FriendBook.Result.ADDED,"synthetic absent player");Friends.sync(true);
                ok(Friends.book().size()==2&&Friends.book().onlineCount()==1,"expected 1 visible + 1 absent");
                data("roster="+localName+" + NightMoss; GUI="+mc.getWindow().getGuiScaledWidth()+"x"+mc.getWindow().getGuiScaledHeight()+"; hud="+h.hudX()+","+h.hudY()+","+h.hudWidth()+","+h.hudHeight());
                ok(h.hudX()==X&&h.hudY()==Y&&h.hudWidth()==150&&h.hudHeight()==51&&mc.getWindow().getGuiScale()==2,"fixed fixture dimensions");
            });
            keyChecks();
            snap("hud-world");
            ctx.runOnClient(mc->mc.setScreen(new LightingCard()));expect(LightingCard.class);
            snap("hud-on");ctx.runOnClient(mc->ModConfig.hudShadow=false);snap("hud-off");
            ctx.runOnClient(mc->{ModConfig.hudShadow=true;mc.setScreen(null);});noScreen();
            ok(!Files.exists(relay.resolve("leaked")),"local nick leaked");
            data("Actual integrated-world HUD and matched production panel/island RGB calibration captures; local nicks not in loopback traffic.");
        }
        ctx.waitForScreen(TitleScreen.class);System.out.println("CHROMA26_NATIVE_PASS");
    }
}
