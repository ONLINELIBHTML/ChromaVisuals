package net.developer.chromavisuals.qa;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.module.assist.*;
import net.developer.chromavisuals.module.assist.ExtraInfoModules.*;
import net.developer.chromavisuals.module.assist.InfoModules.*;
import net.developer.chromavisuals.module.assist.InfoPackModules.*;
import net.developer.chromavisuals.module.assist.InfoPack2Modules.*;
import net.developer.chromavisuals.module.assist.MoreInfoModules.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Actual client functional checks. Only local, disposable integrated worlds. */
public final class ChromaAssistFunctional implements FabricClientGameTest {
    private static Object previousConnection;
    private static final String LONG_NAME = "Explicitly long local test item " + "ABCDEFGHIJ".repeat(30);

    @Override public void runTest(ClientGameTestContext ctx) {
        Locale.setDefault(Locale.ROOT);
        ctx.waitForScreen(TitleScreen.class);
        ctx.waitTicks(5);
        ctx.runOnClient(c -> {
            require(c.getConnection() == null && c.player == null, "title unexpectedly connected");
            require(rows(module(PlayersOnlineModule.class)).isEmpty(), "title player list");
            require(module(PingModule.class).line() == null, "title ping");
            require(module(PacketsModule.class).line() == null, "title packets");
            require(module(ServerTpsModule.class).line() == null, "title TPS");
            require(module(ServerLagModule.class).line() == null, "title lag");
            require(rows(module(NearbyPlayersModule.class)).isEmpty(), "title nearby");
        });
        mark("TITLE_EMPTY_TELEMETRY");
        try (TestSingleplayerContext world = open(ctx)) {
            localTelemetry(ctx, world);
            locationAndClock(ctx, world);
            hudAndDurability(ctx, world);
            deathAndDisconnect(ctx, world);
            previousConnection=ctx.computeOnClient(c -> c.getConnection());
            require(previousConnection!=null, "prior connection fixture");
        }
        ctx.waitFor(c -> c.level == null && c.player == null && c.getConnection() == null, 240);
        ctx.waitTicks(6);
        ctx.runOnClient(c -> {
            require(rows(module(PlayersOnlineModule.class)).isEmpty(), "online list survives disconnect");
            require(rows(module(NearbyPlayersModule.class)).isEmpty(), "nearby survives disconnect");
            require(module(PingModule.class).line() == null, "ping survives disconnect");
            require(module(PacketsModule.class).line() == null, "packets survive disconnect");
            require(module(ServerTpsModule.class).line() == null, "TPS survives disconnect");
            require(module(ServerLagModule.class).line() == null, "lag survives disconnect");
            require(!DeathTracker.hasDeathPoint(), "death data carried across disconnected session");
            require(HudPanels.draggables().isEmpty(), "disconnect left active info panels: "+HudPanels.draggables().size());
            require(owned("connection")==null && owned("world")==null && owned("player")==null,
                    "disconnect retained owned world/player/connection references");
            System.out.println("CV_ASSIST_DISCONNECTED_PANELS count=" + HudPanels.draggables().size());
        });
        mark("DISCONNECT_TELEMETRY_CLEAR");
        mark("DISCONNECT_HUD_OWNER_RELEASE");
        try (TestSingleplayerContext second = open(ctx)) {
            ctx.runOnClient(c -> {
                require(c.getConnection() != null && c.level != null, "rejoin failed");
                require(module(DeathCoordinatesModule.class).line().equals("Death: no data"), "death leaked across local worlds");
                require(module(DistanceToDeathModule.class).line().equals("To death: no data"), "distance leaked across local worlds");
                require(rows(module(PlayersOnlineModule.class)).getFirst().equals("Players: 1"), "new local session counter");
                require(rows(module(NearbyPlayersModule.class)).isEmpty(), "new local world nearby includes self");
                require(c.getConnection()!=previousConnection, "world transition used prior connection");
                require(owned("connection")==c.getConnection() && owned("world")==c.level && owned("player")==c.player,
                        "new HUD owner not installed");
                require(!HudPanels.draggables().isEmpty(), "no new session HUD fixture");
                // Deliver the previous real connection's pending callback at the worst possible
                // ordering, on the actual client thread, after new panels are rendered.
                List<HudDraggable> before=List.copyOf(HudPanels.draggables());
                try {
                    var release=HudPanels.class.getDeclaredMethod("releaseDisconnected",Object.class);
                    release.setAccessible(true);
                    release.invoke(null,previousConnection);
                } catch(ReflectiveOperationException ex) { throw new AssertionError("old callback fixture",ex); }
                require(owned("connection")==c.getConnection() && owned("world")==c.level && owned("player")==c.player &&
                        HudPanels.draggables().equals(before), "late old connection cleared new session HUD");
                previousConnection=null;
            });
        }
        ctx.waitFor(c -> c.level == null && c.player == null, 240);
        mark("NEW_WORLD_NO_STALE_DEATH");
        mark("LATE_DISCONNECT_PRESERVES_NEW_HUD");
        mark("FUNCTIONAL_DONE");
    }

    private static TestSingleplayerContext open(ClientGameTestContext ctx) {
        TestSingleplayerContext w = ctx.worldBuilder().create();
        w.getClientLevel().waitForChunksRender();
        ctx.waitFor(c -> c.level != null && c.player != null && c.screen == null && c.getConnection() != null, 300);
        ctx.waitTicks(20);
        return w;
    }

    private static void localTelemetry(ClientGameTestContext ctx, TestSingleplayerContext world) {
        ctx.runOnClient(c -> {
            require(c.getSingleplayerServer() != null && c.getCurrentServer() == null, "not a disposable integrated world");
            PlayersOnlineModule online = module(PlayersOnlineModule.class);
            BooleanSetting names = (BooleanSetting) online.settings().stream().filter(x -> x.name().equals("Show Names")).findFirst().orElseThrow();
            names.set(false);
            require(c.getConnection().getOnlinePlayers().size() == 1, "expected one local player");
            require(rows(online).equals(List.of("Players: 1")), "counter actual list");
            names.set(true);
            require(rows(online).equals(List.of("Players: 1", "  " + c.player.getGameProfile().name())), "actual account display name row");
            names.set(false);
            require(module(ServerModule.class).line().equals("Server: singleplayer"), "integrated-server label");
            require(rows(module(NearbyPlayersModule.class)).isEmpty(), "nearby must exclude local player");
            String ping = module(PingModule.class).line();
            require(ping != null && ping.matches("Ping: [0-9]+ ms"), "local Ping sample unavailable: "+ping);
            String packets = module(PacketsModule.class).line();
            require(packets != null && packets.matches("Packets: in [0-9]+/s, out [0-9]+/s"), "local packet units: "+packets);
            System.out.println("CV_ASSIST_TELEMETRY " + ping + " | " + packets);
            module(ServerTpsModule.class).setEnabled(true);
            module(ServerLagModule.class).setEnabled(true);
        });
        mark("LOCAL_LIST_NAME_SERVER_SELF_PING_PACKETS");
        ctx.waitFor(c -> tps(module(ServerTpsModule.class).line()) > 0, 360);
        ctx.runOnClient(c -> {
            double measured=tps(module(ServerTpsModule.class).line());
            require(measured > 0 && measured <= 20, "finite local tick estimate: "+measured);
            require(module(ServerLagModule.class).line() == null, "healthy recent heartbeat reports lag");
            System.out.println("CV_ASSIST_NORMAL_TPS "+measured);
        });
        mark("REAL_TIME_SYNC_TPS");
        // Slow only this disposable server via the supported tick command. Actual time-sync heartbeat
        // is delayed; no synthetic packet or external connection is introduced.
        world.getServer().runCommand("tick rate 5");
        try {
            ctx.waitFor(c -> module(ServerLagModule.class).line() != null, 400);
            ctx.runOnClient(c -> {
                String text=module(ServerLagModule.class).line();
                require(text != null && text.matches("Server lag: [0-9]+\\.[0-9]s"), "lag units: "+text);
                System.out.println("CV_ASSIST_SLOW_HEARTBEAT "+text);
            });
            mark("REAL_SLOW_HEARTBEAT_LAG");
        } finally {
            world.getServer().runCommand("tick rate 20");
        }
        ctx.waitFor(c -> module(ServerLagModule.class).line() == null && tps(module(ServerTpsModule.class).line()) > 0, 400);
        mark("REAL_HEARTBEAT_RECOVERY");
    }

    private static void locationAndClock(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("gamemode spectator @a");
        world.getServer().runCommand("tp @a -0.25 110 -8.25");
        ctx.waitFor(c -> c.player != null && Math.abs(c.player.getX()+.25) < .01 && Math.abs(c.player.getZ()+8.25)<.01, 240);
        ctx.runOnClient(c -> {
            require(module(ChunkCoordinatesModule.class).line().equals("Chunk: -1, -1 (in chunk 15, 7)"), "negative chunk local coords");
            require(module(RegionCoordinatesModule.class).line().equals("Region: r.-1.-1"), "negative region coords");
            require(module(PortalCoordsModule.class).line().equals("Nether: -1, -2"), "negative portal floor");
            require(module(SpawnDistanceModule.class).line().matches("To spawn: [0-9]+\\.[0-9] bl\\."), "same dimension spawn block units");
        });
        mark("NEGATIVE_XZ_CHUNK_REGION_PORTAL_SPAWN");
        world.getServer().runCommand("time set 6000");
        ctx.waitFor(c -> module(TimeModule.class).line().startsWith("Time: 12:0"), 200);
        mark("CLOCK_NOON");
        world.getServer().runCommand("time set 18000");
        ctx.waitFor(c -> module(TimeModule.class).line().startsWith("Time: 00:0"), 200);
        mark("CLOCK_MIDNIGHT");
        world.getServer().runCommand("execute in minecraft:the_nether run tp @a 1.99 110 -0.25");
        ctx.waitFor(c -> c.level != null && c.level.dimension() == Level.NETHER && c.player != null && Math.abs(c.player.getX()-1.99)<.02, 400);
        ctx.runOnClient(c -> {
            require(module(DimensionModule.class).line().equals("Dimension: Nether"), "nether dimension label");
            require(module(PortalCoordsModule.class).line().equals("Overworld: 15, -2"), "return portal floor");
            require(module(SpawnDistanceModule.class).line().equals("To spawn: other dimension"), "spawn distance cross-dimension false");
            require(module(SlimeChunkModule.class).line() == null, "slime chunk readout in nether");
        });
        mark("REAL_NETHER_DIMENSION_AND_SPAWN_GUARD");
        world.getServer().runCommand("execute in minecraft:overworld run tp @a -0.25 110 -8.25");
        ctx.waitFor(c -> c.level != null && c.level.dimension() == Level.OVERWORLD, 400);
        mark("REAL_RETURN_OVERWORLD");
    }

    private static void hudAndDurability(ClientGameTestContext ctx, TestSingleplayerContext world) {
        world.getServer().runCommand("gamemode creative @a");
        // Construct actual inventory item on the server thread; inventory sync carries it to the client.
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            ItemStack item=new ItemStack(Items.DIAMOND_SWORD);
            item.set(DataComponents.CUSTOM_NAME, Component.literal(LONG_NAME));
            item.setDamageValue(item.getMaxDamage()/2);
            player.setItemInHand(InteractionHand.MAIN_HAND,item);
        });
        ctx.waitFor(c -> c.player != null && c.player.getMainHandItem().getHoverName().getString().equals(LONG_NAME), 240);
        ctx.runOnClient(c -> {
            HeldItemModule held=module(HeldItemModule.class);
            String line=held.line();
            int maximum=c.player.getMainHandItem().getMaxDamage();
            int left=maximum-c.player.getMainHandItem().getDamageValue();
            require(line.startsWith("Holding: "+LONG_NAME+" x1"), "long held item was lost before HUD renderer");
            require(line.endsWith("durability "+left+"/"+maximum+" ("+(100L*left/maximum)+"%)"), "actual item damage percent");
            ModConfig.hudEnabled=true;
            ModConfig.descriptionsRussian=false;
            c.options.hideGui=false;
            List<AssistModule> tested=List.of(held, module(CoordinatesModule.class), module(ChunkCoordinatesModule.class),
                module(RegionCoordinatesModule.class), module(TimeModule.class), module(DirectionModule.class),
                module(DimensionModule.class), module(ArmorPointsModule.class), module(PlayersOnlineModule.class),
                module(PacketsModule.class), module(PingModule.class), module(ServerModule.class),
                module(FpsModule.class), module(MemoryModule.class), module(SessionTimeModule.class),
                module(PortalCoordsModule.class), module(WorldDayModule.class), module(MoonPhaseModule.class),
                module(EntityCountModule.class), module(FreeSlotsModule.class), module(WeatherModule.class));
            for (AssistModule m:tested) { HudPanels.attach(m, 4); m.setEnabled(true); }
            HudPanels.detach(held, -1000, -1000);
        });
        ctx.waitTicks(12);
        ctx.runOnClient(c -> {
            HeldItemModule held=module(HeldItemModule.class);
            HudDraggable p=HudPanels.draggables().stream().filter(x -> x.hudId().equals("module:"+held.name())).findFirst().orElseThrow();
            p.setHudScale(3f);
        });
        ctx.waitTicks(6);
        ctx.runOnClient(c -> {
            HeldItemModule held=module(HeldItemModule.class);
            HudDraggable p=HudPanels.draggables().stream().filter(x -> x.hudId().equals("module:"+held.name())).findFirst().orElseThrow();
            int w=c.getWindow().getGuiScaledWidth();
            int scaled=Math.round(p.hudWidth()*p.hudScale());
            require(scaled<=w && scaled>=w-3 && p.hudDrawX()==0 && p.hudDrawY()==0, "long line did not clamp to viewport");
            require(HudPanels.lineBounds(p,held)!=null, "standalone long item row missing");
            System.out.println("CV_ASSIST_LONG_HUD viewport="+w+" scaledWidth="+scaled+" sourceLength="+held.line().length());
            HudPanels.attach(held,4);
            HudDraggable g=group4();
            g.setHudScale(3f); g.setHudPosition(Integer.MAX_VALUE,Integer.MAX_VALUE);
        });
        ctx.waitTicks(8);
        ctx.runOnClient(c -> {
            HudDraggable g=group4();
            int w=c.getWindow().getGuiScaledWidth(), h=c.getWindow().getGuiScaledHeight();
            int tw=Math.round(g.hudWidth()*g.hudScale()), th=Math.round(g.hudHeight()*g.hudScale());
            require(tw>0 && th>0 && g.hudDrawX()>=0 && g.hudDrawY()>=0, "invalid group size");
            require(g.hudDrawX()+tw<=w && g.hudDrawY()+th<=h, "oversized HUD group "+tw+"x"+th+" viewport "+w+"x"+h);
            int visible=0, missing=0;
            for (var m:ModuleManager.all()) if (m instanceof AssistModule assist && assist.isEnabled() && assist.group()==4) {
                int[] bounds=HudPanels.lineBounds(g,assist);
                if(bounds==null){missing++;continue;}
                visible++;
                require(bounds[1]>0 && bounds[0]>=g.hudDrawY(), "row outside group");
                int center=bounds[0]+bounds[1]/2;
                require(HudPanels.ownerAt(g,g.hudDrawX()+1,center)==assist, "wrong hit owner");
            }
            require(visible>0 && missing>0, "fixture did not exercise vertical overflow");
            require(HudPanels.ownerAt(g,g.hudDrawX()-1,g.hudDrawY()+1)==null, "out-of-panel hit");
            System.out.println("CV_ASSIST_HUD_LAYOUT viewport="+w+"x"+h+" scaled="+tw+"x"+th+" visibleModules="+visible+" clippedModules="+missing);
        });
        mark("ACTUAL_HELD_DURABILITY_AND_OVERFLOW_HUD");
        System.out.println("CV_ASSIST_SCREENSHOT "+ctx.takeScreenshot("assist-overflow"));
        ctx.runOnClient(c -> {
            HeldItemModule held=module(HeldItemModule.class);
            HudPanels.detach(held, -1000, -1000);
        });
        ctx.waitTicks(8);
        ctx.runOnClient(c -> {
            HeldItemModule held=module(HeldItemModule.class);
            HudDraggable panel=HudPanels.draggables().stream().filter(x->x.hudId().equals("module:"+held.name())).findFirst().orElseThrow();
            require(panel.hudDrawX()==0 && panel.hudDrawY()==0, "standalone negative position not clamped");
            require(HudPanels.lineBounds(panel,held)!=null, "detach removed held row");
            HudPanels.attach(held, 4);
        });
        mark("REAL_PANEL_DETACH_ATTACH");
    }

    private static void deathAndDisconnect(ClientGameTestContext ctx, TestSingleplayerContext world) {
        ctx.runOnClient(c -> {
            require(!DeathTracker.hasDeathPoint(), "test world already contains stale death");
            ModConfig.autoDeathWaypoint=false;
        });
        world.getServer().runCommand("setblock 0 100 0 minecraft:stone");
        world.getServer().runCommand("tp @a 0.5 101 0.5");
        world.getServer().runCommand("gamemode survival @a");
        ctx.waitFor(c -> c.player != null && c.player.onGround() && Math.abs(c.player.getX()-0.5)<0.02
                && Math.abs(c.player.getZ()-0.5)<0.02, 240);
        world.getServer().runCommand("kill @a");
        ctx.waitFor(c -> c.player != null && c.player.getHealth() <= 0 && DeathTracker.hasDeathPoint(), 240);
        ctx.runOnClient(c -> {
            String expected=String.format(Locale.ROOT,"Death: %.0f, %.0f, %.0f",c.player.getX(),c.player.getY(),c.player.getZ());
            require(module(DeathCoordinatesModule.class).line().equals(expected), "actual death coordinates not same player death frame");
            require(DeathTracker.dimension().equals(c.level.dimension().identifier().toString()), "death dimension mismatch");
            require(module(DistanceToDeathModule.class).line().equals("To death: 0.0 bl."), "same death position distance");
            System.out.println("CV_ASSIST_DEATH "+expected);
        });
        mark("ACTUAL_LOCAL_DEATH");
    }

    private static Object owned(String name) {
        try {
            var field=HudPanels.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch(ReflectiveOperationException ex) { throw new AssertionError("inspect HUD lifecycle", ex); }
    }

    private static HudDraggable group4() {
        return HudPanels.draggables().stream().filter(d->HudPanels.groupOf(d)==4).findFirst().orElseThrow();
    }

    private static <T extends AssistModule> T module(Class<T> type) {
        return ModuleManager.all().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static List<String> rows(AssistModule a) {
        List<String> out=new ArrayList<>();a.collectLines(out);return out;
    }

    private static double tps(String text) {
        return text != null && text.startsWith("TPS: ~") ? Double.parseDouble(text.substring(6)) : -1;
    }

    private static void mark(String marker) { System.out.println("CV_ASSIST_"+marker+"_PASS"); }
    private static void require(boolean ok,String message) { if(!ok) throw new AssertionError(message); }
}
