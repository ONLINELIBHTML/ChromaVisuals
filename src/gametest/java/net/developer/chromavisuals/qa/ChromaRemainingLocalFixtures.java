package net.developer.chromavisuals.qa;

import java.lang.reflect.*;
import java.util.*;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.module.build.*;
import net.developer.chromavisuals.module.overview.*;
import net.developer.chromavisuals.module.pvp.*;
import net.developer.chromavisuals.module.qol.QolPackModules;
import net.developer.chromavisuals.module.qol.QolPack2Modules;
import net.developer.chromavisuals.module.qol.NotepadModule;
import net.developer.chromavisuals.module.world.*;
import net.developer.chromavisuals.waypoint.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;

/**
 * Specific production-method assertions in a disposable Fabric integrated world.
 * MODEL fixtures call the original local Java logic (not rewritten algorithms).
 * WORLD fixtures use the real production client/player/inventory/texture/waypoint manager.
 * Neither grade claims visual correctness, actual multiplayer, or operating-system/media actions.
 */
public final class ChromaRemainingLocalFixtures implements FabricClientGameTest {
    private static final String PREFIX = "net.developer.chromavisuals.module.";
    private int failures;
    private final Set<String> observed = new TreeSet<>();
    private final Map<String,Module> modules = new LinkedHashMap<>();

    @Override public void runTest(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            context.waitFor(mc -> mc.level != null && mc.player != null && mc.screen == null, 300);
            context.waitTicks(10);
            context.runOnClient(mc -> {
                for (Module m : ModuleManager.all()) {
                    String full = m.getClass().getName();
                    if (full.startsWith(PREFIX) && !(m instanceof ModuleGroup))
                        modules.put(full.substring(PREFIX.length()), m);
                }
                require(modules.size() == 255, "unexpected registered module count " + modules.size());
            });
            // A clean local inventory; only the temporary singleplayer has these items.
            world.getServer().runCommand("clear @a");
            world.getServer().runCommand("item replace entity @a hotbar.0 with minecraft:stone 11");
            world.getServer().runCommand("item replace entity @a hotbar.1 with minecraft:stone 7");
            context.waitFor(mc -> mc.player != null
                    && mc.player.getInventory().getItem(0).is(Items.STONE)
                    && mc.player.getInventory().getItem(0).getCount() == 11
                    && mc.player.getInventory().getItem(1).getCount() == 7, 200);
            context.runOnClient(mc -> runSynchronous(mc));
            runFixture("overview.PotionAlertsModule", "WORLD", () -> {
                Module m=module("overview.PotionAlertsModule");
                context.runOnClient(mc -> {
                    bool(m,"sound").set(false); number(m,"before").set(10);
                    m.setEnabled(true);
                });
                try {
                    world.getServer().runCommand("effect give @a minecraft:speed 8 0 true");
                    context.waitFor(mc -> mc.player != null && !mc.player.getActiveEffects().isEmpty(),100);
                    context.waitTicks(3);
                    context.runOnClient(mc -> require(((Set<?>)read(m,"warned")).size()==1,"short effect warning missing"));
                    world.getServer().runCommand("effect give @a minecraft:speed 60 0 true");
                    context.waitFor(mc -> mc.player.getActiveEffects().stream().anyMatch(effect->effect.getDuration()>400),100);
                    context.waitTicks(3);
                    context.runOnClient(mc -> require(((Set<?>)read(m,"warned")).isEmpty(),"extended effect not rearmed"));
                    world.getServer().runCommand("effect clear @a");
                } finally { context.runOnClient(mc -> m.setEnabled(false)); }
            });
            runFixture("qol.QolPack2Modules$NewDayToastModule", "WORLD", () -> {
                Module m=module("qol.QolPack2Modules$NewDayToastModule");
                context.runOnClient(mc -> m.setEnabled(true));
                try {
                    context.waitTicks(2);
                    long before=context.computeOnClient(mc -> (long)read(m,"lastDay"));
                    require(before>=0,"day baseline unavailable");
                    world.getServer().runCommand("time add 24000");
                    context.waitFor(mc -> mc.level.getDefaultClockTime()/24000L>before,100);
                    context.waitTicks(3);
                    context.runOnClient(mc -> require((long)read(m,"lastDay")>before,"new day not tracked"));
                } finally {context.runOnClient(mc -> m.setEnabled(false));}
                context.runOnClient(mc -> require((long)read(m,"lastDay")==-1&&read(m,"world")==null,"day state retained"));
            });
            // Tick/render a nontrivial live map workload, not just the enable switch.
            runFixture("world.MinimapModule", "WORLD", () -> {
                Module m = module("world.MinimapModule");
                context.runOnClient(mc -> {
                    number(m,"zoom").set(0.5f);
                    m.setEnabled(true);
                });
                try {
                    context.waitTicks(12);
                    context.runOnClient(mc -> {
                        require(read(m,"world") == mc.level, "map world misbound");
                        require(read(m,"texture") != null, "map never uploaded a texture");
                        int[] pixels=(int[])read(m,"pixels");
                        require(pixels.length == 128*128, "map buffer wrong size");
                        require(Arrays.stream(pixels).anyMatch(p -> p != 0 && p != 0xFF1A1B22), "no sampled terrain");
                        require((int)read(m,"centerX") != Integer.MIN_VALUE, "map center unset");
                    });
                } finally {
                    context.runOnClient(mc -> m.setEnabled(false));
                }
                context.runOnClient(mc -> {
                    require(read(m,"texture") == null, "map texture retained after disabling");
                    require(read(m,"world") == null, "map world retained after disabling");
                });
            });
            // Test the actual active toggle teardown on world exit, with no mouse or server input.
            context.runOnClient(mc -> {
                FreeLookModule m=(FreeLookModule)module("overview.FreeLookModule");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                m.activation.setIndex(1);
                m.view.setIndex(0);
                m.setEnabled(true);
                m.onActivationKey(true);
                require(m.isActive(), "Free Look not active before disconnect");
                require(mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "Free Look did not select back camera");
                m.addMouse(100,100);
            });
        }
        context.waitFor(mc -> mc.level == null && mc.player == null, 200);
        context.waitTicks(3);
        runFixture("overview.FreeLookModule#disconnect", "WORLD", () -> context.runOnClient(mc -> {
            FreeLookModule m=(FreeLookModule)module("overview.FreeLookModule");
            try {
                require(!m.isActive(), "Free Look toggle survived leaving world");
                require((float)read(m,"yawOffset") == 0f && (float)read(m,"pitchOffset") == 0f, "stale view rotation");
                require(mc.options.getCameraType() == CameraType.FIRST_PERSON, "forced camera not restored");
                require(read(m,"previousView") == null, "retained prior view");
            } finally { m.setEnabled(false); }
        }));
        System.out.println("CV_LOCAL_FIXTURE_TOTAL cases=" + observed.size() + " failures=" + failures);
        require(failures == 0, failures + " assertion(s) failed");
    }

    private void runSynchronous(Minecraft mc) {
        runFixture("pvp.CpsCounterModule","MODEL", () -> {
            @SuppressWarnings("unchecked") Deque<Long> left=(Deque<Long>)readStatic(ClickTracker.class,"LEFT_CLICKS");
            @SuppressWarnings("unchecked") Deque<Long> right=(Deque<Long>)readStatic(ClickTracker.class,"RIGHT_CLICKS");
            left.clear(); right.clear();
            try {
                ClickTracker.onTick(false,false);
                ClickTracker.onTick(true,false);
                ClickTracker.onTick(true,false); // held is one click
                ClickTracker.onTick(false,true);
                ClickTracker.onTick(true,false);
                require(ClickTracker.leftCps()==2 && ClickTracker.rightCps()==1,"button edge counts");
                require(call(module("pvp.CpsCounterModule"),"text",types()).equals("CPS: 2 | 1"),"CPS HUD readout");
                left.addFirst(System.currentTimeMillis()-2000);
                ClickTracker.onTick(false,false);
                require(ClickTracker.leftCps()==2,"expired click pruned");
            } finally { left.clear(); right.clear(); ClickTracker.onTick(false,false); }
        });
        runFixture("pvp.AttackCooldownModule","MODEL", () -> {
            Module m=module("pvp.AttackCooldownModule");
            int ready=((ColorSetting)read(m,"color")).argb(), charging=((ColorSetting)read(m,"charging")).argb();
            bool(m,"fadeColor").set(false);
            require((int)call(m,"barColor",types(float.class),0.5f)==charging,"static charge color");
            require((int)call(m,"barColor",types(float.class),1f)==ready,"ready color");
            bool(m,"fadeColor").set(true);
            int mid=(int)call(m,"barColor",types(float.class),0.5f);
            require(mid!=ready && mid!=charging,"smooth color midpoint");
        });
        runFixture("overview.ZoomModule","MODEL", () -> {
            Module m=module("overview.ZoomModule");
            for (int type=0;type<6;type++) {
                float last=-1;
                for (int step=0;step<=20;step++) {
                    float value=(float)call(m,"curve",types(int.class,float.class),type,step/20f);
                    require(Float.isFinite(value) && value>=last && value>=0 && value<=1,"curve bounds/monotonicity " + type);
                    last=value;
                }
                require(last==1f && (float)call(m,"curve",types(int.class,float.class),type,-1f)==0f,"curve endpoints " + type);
            }
            mode(m,"inCurve").setIndex(3); mode(m,"outCurve").setIndex(2);
            for(boolean in : new boolean[]{true,false}) for(float value : new float[]{0.1f,0.35f,0.7f,0.95f}) {
                float p=(float)call(m,"matchProgress",types(boolean.class,float.class),in,value);
                near((float)call(m,"shape",types(boolean.class,float.class),in,p),value,0.0001,"zoom reverse continuity");
            }
        });
        runFixture("overview.CameraTweaksModule","WORLD", () -> {
            Module m=module("overview.CameraTweaksModule");
            var options=mc.options;
            boolean bob=options.bobView().get(); double tilt=options.damageTiltStrength().get(), distortion=options.screenEffectScale().get();
            try {
                options.bobView().set(true); options.damageTiltStrength().set(0.75); options.screenEffectScale().set(0.5);
                double setTilt=options.damageTiltStrength().get(), setDistortion=options.screenEffectScale().get();
                m.setEnabled(true); m.onTick();
                require(!options.bobView().get() && options.damageTiltStrength().get()==0 && options.screenEffectScale().get()==0,"camera option override");
                m.setEnabled(false);
                require(options.bobView().get(),"bob not restored");
                near(options.damageTiltStrength().get(),setTilt,0.001,"damage tilt restore");
                near(options.screenEffectScale().get(),setDistortion,0.001,"distortion restore");
            } finally {
                m.setEnabled(false); options.bobView().set(bob);
                options.damageTiltStrength().set(tilt); options.screenEffectScale().set(distortion);
            }
        });
        runFixture("overview.FreeLookModule","WORLD", () -> {
            FreeLookModule m=(FreeLookModule)module("overview.FreeLookModule");
            CameraType prior=mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            m.activation.setIndex(0); m.view.setIndex(0); m.sensitivity.set(1); m.distance.set(5);
            m.setEnabled(true);
            try {
                float playerYaw=mc.player.getYRot();
                m.onActivationKey(true);
                require(m.isActive() && mc.options.getCameraType()==CameraType.THIRD_PERSON_BACK,"hold activates view");
                m.addMouse(240,2000);
                near(FreeLookModule.cameraYawOffset(mc.player),36,0.001,"yaw sensitivity");
                near(FreeLookModule.cameraPitchOffset(mc.player,30),60,0.001,"camera pitch cap");
                near(mc.player.getYRot(),playerYaw,0.001,"body rotation untouched");
                for(int i=0;i<80;i++) require(FreeLookModule.onScroll(1),"scroll not consumed");
                near(FreeLookModule.cameraDistance(),1,0.001,"min distance");
                for(int i=0;i<80;i++) FreeLookModule.onScroll(-1);
                near(FreeLookModule.cameraDistance(),20,0.001,"max distance");
                m.onActivationKey(false);
                require(!m.isActive() && mc.options.getCameraType()==CameraType.FIRST_PERSON,"hold release restores view");
                m.activation.setIndex(1); m.onActivationKey(true); m.onActivationKey(false);
                require(m.isActive(),"toggle release should stay active");
                m.onActivationKey(true);
                require(!m.isActive(),"second toggle should exit");
            } finally { m.setEnabled(false); FreeLookModule.resetOffsets(); mc.options.setCameraType(prior); }
        });
        runFixture("overview.ThirdPersonModule","MODEL", () -> {
            Module m=module("overview.ThirdPersonModule");
            require(ThirdPersonModule.adjust(8)==8,"disabled camera changed");
            m.setEnabled(true);
            try {
                number(m,"distance").set(6);
                near(ThirdPersonModule.adjust(4),6,0.001,"normal size scaling");
                near(ThirdPersonModule.adjust(8),12,0.001,"scaled entity distance");
            } finally {m.setEnabled(false);}
        });
        runFixture("overview.ChatTweaksModule","MODEL", () -> {
            Module m=module("overview.ChatTweaksModule");
            require(!ChatTweaksModule.timestamps(),"disabled timestamp active");
            m.setEnabled(true);
            try {
                bool(m,"timestamps").set(true); bool(m,"stack").set(true);
                mode(m,"format").setIndex(0);
                require(ChatTweaksModule.timestamps() && ChatTweaksModule.stacking(),"enabled chat settings");
                require(ChatTweaksModule.time().matches("\\d{2}:\\d{2}"),"short time format");
                mode(m,"format").setIndex(1);
                require(ChatTweaksModule.time().matches("\\d{2}:\\d{2}:\\d{2}"),"long time format");
                bool(m,"stack").set(false); require(!ChatTweaksModule.stacking(),"stack setting ignored");
            } finally {m.setEnabled(false);}
        });
        runFixture("overview.BetterTooltipsModule","WORLD", () -> {
            Module m=module("overview.BetterTooltipsModule");
            ItemStack sword=new ItemStack(Items.DIAMOND_SWORD);
            sword.setDamageValue(100);
            sword.set(DataComponents.REPAIR_COST,5);
            List<Component> lines=new ArrayList<>();
            call(m,"add",types(ItemStack.class,boolean.class,List.class),sword,false,lines);
            require(lines.stream().anyMatch(c->c.getString().contains((sword.getMaxDamage()-100)+" / "+sword.getMaxDamage())),"durability tooltip");
            require(lines.stream().anyMatch(c->c.getString().contains("5 levels")),"repair tooltip");
            lines.clear();
            call(m,"add",types(ItemStack.class,boolean.class,List.class),sword,true,lines);
            require(lines.stream().noneMatch(c->c.getString().startsWith("Durability:")),"duplicated advanced durability");
            lines.clear(); call(m,"add",types(ItemStack.class,boolean.class,List.class),new ItemStack(Items.APPLE),false,lines);
            require(lines.stream().anyMatch(c->c.getString().contains("+4 hunger")),"food tooltip");
        });
        runFixture("overview.TooltipPackModules$FuelInfoModule","WORLD", () -> {
            Module m=module("overview.TooltipPackModules$FuelInfoModule");
            require(append(m,new ItemStack(Items.COAL)).contains("8"),"coal should smelt eight items");
            require(append(m,new ItemStack(Items.STONE)).isEmpty(),"nonfuel got fuel tooltip");
        });
        runFixture("overview.TooltipPackModules$CompostInfoModule","WORLD", () -> {
            Module m=module("overview.TooltipPackModules$CompostInfoModule");
            require(append(m,new ItemStack(Items.WHEAT_SEEDS)).contains("30%"),"seeds compost chance");
            require(append(m,new ItemStack(Items.STONE)).isEmpty(),"noncompostable got tooltip");
        });
        runFixture("overview.TooltipPackModules$InventoryTotalModule","WORLD", () -> {
            Module m=module("overview.TooltipPackModules$InventoryTotalModule");
            require(append(m,new ItemStack(Items.STONE)).endsWith("18"),"actual inventory total");
            require(append(m,new ItemStack(Items.DIAMOND)).isEmpty(),"missing inventory item got count");
        });
        runFixture("overview.TooltipPackModules$StackSizeModule","WORLD", () -> {
            Module m=module("overview.TooltipPackModules$StackSizeModule");
            require(append(m,new ItemStack(Items.STONE)).endsWith("64"),"stone stack size");
            require(append(m,new ItemStack(Items.DIAMOND_SWORD)).endsWith("1"),"nonstackable max count");
        });
        runFixture("overview.BreakReminderModule","MODEL", () -> {
            Module m=module("overview.BreakReminderModule");
            m.setEnabled(true);
            try {
                require((long)read(m,"playedTicks")==0,"reminder not reset");
                number(m,"every").set(15);
                write(m,"playedTicks",17998L); m.onTick();
                require((long)read(m,"playedTicks")==17999,"early reminder/reset");
                m.onTick();
                require((long)read(m,"playedTicks")==0,"threshold did not reset timer");
            } finally {m.setEnabled(false);}
        });
        runFixture("overview.WorldAlertsModule","MODEL", () -> {
            Module m=module("overview.WorldAlertsModule");
            Class<?>[] sig=types(long.class,long.class,long.class);
            require((boolean)call(m,"crossed",sig,11799L,11800L,11800L),"night crossing");
            require(!(boolean)call(m,"crossed",sig,11800L,11801L,11800L),"duplicate threshold");
            require(!(boolean)call(m,"crossed",sig,5000L,11801L,11800L),"large time jump alerts");
            require(!(boolean)call(m,"crossed",sig,23999L,0L,11800L),"wrap alerts");
        });
        runFixture("overview.DeathRecapModule","WORLD", () -> {
            Module m=module("overview.DeathRecapModule");
            require((int)call(m,"countStacks",types(LocalPlayer.class),mc.player)==2,"counts stacks rather than individual items");
            m.setEnabled(true);
            try {
                m.onTick();
                require((int)read(m,"lastStacks")==2,"alive inventory not captured");
            } finally {m.setEnabled(false);}
            require((int)read(m,"lastStacks")==0,"prior inventory retained");
        });
        runFixture("overview.InventorySearchModule","WORLD", () -> {
            Module m=module("overview.InventorySearchModule");
            Class<?>[] sig=types(ItemStack.class,String.class);
            ItemStack sword=new ItemStack(Items.DIAMOND_SWORD);
            sword.set(DataComponents.CUSTOM_NAME,Component.literal("QA Sample"));
            require((boolean)call(m,"matches",sig,sword,"qa sample"),"display name search");
            require((boolean)call(m,"matches",sig,sword,"diamond sword"),"registry ID normalized search");
            require(!(boolean)call(m,"matches",sig,sword,"unrelated"),"false match");
        });
        runFixture("overview.ChatNotifyModule","WORLD", () -> {
            Module m=module("overview.ChatNotifyModule");
            bool(m,"sound").set(false); text(m,"words").set("Alice"); text(m,"friends").set("FixtureFriend");
            m.setEnabled(true);
            try {
                Component input=Component.literal("[12:30] <FixtureFriend> İ Alice alice_2");
                Component out=ChatNotifyModule.process(input);
                require(out.getString().equals(input.getString()),"text was changed");
                List<String> bold=new ArrayList<>();
                out.visit((style,piece)->{if(style.isBold())bold.add(piece);return Optional.empty();},Style.EMPTY);
                require(bold.contains("FixtureFriend") && bold.contains("Alice"),"expected component marks absent: "+bold);
                require(bold.stream().noneMatch(s->s.contains("alice_2")),"partial-word highlight");
                Component announcement=Component.literal("Teleported Alice to spawn");
                require(ChatNotifyModule.process(announcement)==announcement,"nonchat announcement highlighted");
            } finally {m.setEnabled(false);}
        });
        runFixture("overview.ChatFilterModule","MODEL", () -> {
            Module m=module("overview.ChatFilterModule");
            text(m,"words").set(" advert, promo ,,");
            require(!ChatFilterModule.hide("PROMO",false),"disabled filter active");
            m.setEnabled(true);
            try {
                require(ChatFilterModule.hide("Some PROMO",false),"filter case-insensitive match");
                require(!ChatFilterModule.hide("normal conversation",false),"empty entry filtered all");
                bool(m,"serverOnly").set(true);
                require(!ChatFilterModule.hide("advert",true) && ChatFilterModule.hide("advert",false),"server only restriction");
            } finally {m.setEnabled(false);}
        });
        runFixture("build.RulerModule","MODEL", () -> {
            Module m=module("build.RulerModule");
            m.setEnabled(true);
            try {
                BlockPos first=new BlockPos(1,64,1), second=new BlockPos(4,66,5);
                write(m,"a",first); write(m,"b",second);
                require(call(m,"end",types()).equals(second),"selected end not retained");
            } finally {m.setEnabled(false);}
            require(read(m,"a")==null && read(m,"b")==null && read(m,"world")==null,"ruler points survive disable");
        });
        runFixture("build.ShapeGuideModule","MODEL", () -> {
            Module m=module("build.ShapeGuideModule");
            m.setEnabled(true);
            try {
                BlockPos center=new BlockPos(0,64,0);
                write(m,"center",center);
                mode(m,"shape").setIndex(4); number(m,"radius").set(2); bool(m,"filled").set(true);
                call(m,"rebuild",types());
                List<?> blocks=(List<?>)read(m,"blocks");
                require(blocks.size()==25 && blocks.contains(center),"filled square geometry");
                bool(m,"filled").set(false); call(m,"rebuild",types());
                require(blocks.size()==16 && !blocks.contains(center),"square outline geometry");
                mode(m,"shape").setIndex(5); bool(m,"filled").set(true); call(m,"rebuild",types());
                require(blocks.size()==13 && blocks.contains(center),"diamond geometry");
                mode(m,"shape").setIndex(2); call(m,"rebuild",types());
                require(blocks.stream().allMatch(p->((BlockPos)p).getY()>=64),"dome below base");
                mode(m,"shape").setIndex(1); number(m,"radius").set(64); call(m,"rebuild",types());
                require(blocks.size()==20000,"large shape cap");
            } finally {m.setEnabled(false);}
            require(((List<?>)read(m,"blocks")).isEmpty()&&read(m,"center")==null,"guide retained on disable");
        });
        runFixture("build.BlockPaletteModule","MODEL", () -> {
            BlockPaletteModule m=(BlockPaletteModule)module("build.BlockPaletteModule");
            number(m,"count").set(48); number(m,"steps").set(10); bool(m,"onlyFull").set(false);
            require(m.resultCount()==48 && m.gradientSteps()==10 && !m.onlyFullDefault(),"palette screen settings adapter");
        });
        runFixture("world.WaypointModule","WORLD", () -> {
            // Exercise the real selected-point model consumed by the HUD. Isolated config only.
            List<Waypoint> saved=new ArrayList<>(WaypointManager.all());
            try {
                WaypointManager.all().clear();
                String dim=mc.level.dimension().identifier().toString();
                Waypoint a=WaypointManager.add("QA-A",1,70,1,dim,255,30,30);
                Waypoint b=WaypointManager.add("QA-B",2,71,2,dim,30,255,30);
                WaypointManager.toggleTracked(a);
                require(WaypointManager.tracked()==a,"selection missing");
                WaypointManager.toggleTracked(b);
                require(!a.tracked && WaypointManager.tracked()==b,"selection not unique");
                b.enabled=false; require(WaypointManager.tracked()==null,"disabled selection exposed");
                b.enabled=true; WaypointManager.rename(b,"QA-Renamed");
                WaypointManager.toggleTracked(b);
                require(WaypointManager.tracked()==null,"re-select does not toggle off");
                WaypointManager.load();
                require(WaypointManager.all().stream().anyMatch(w->w.name.equals("QA-Renamed")&&w.x==2&&w.y==71&&dim.equals(w.dimension)),"waypoint persistence");
            } finally {WaypointManager.all().clear(); WaypointManager.all().addAll(saved); WaypointManager.save();}
        });
        runFixture("world.BedWaypointModule","WORLD", () -> {
            Module m=module("world.BedWaypointModule");
            List<Waypoint> saved=new ArrayList<>(WaypointManager.all());
            try {
                WaypointManager.all().clear();
                String dim=mc.level.dimension().identifier().toString();
                WaypointManager.add("Bed",1,2,3,"minecraft:the_nether",1,2,3);
                call(m,"place",types(Minecraft.class,BlockPos.class),mc,new BlockPos(4,70,6));
                call(m,"place",types(Minecraft.class,BlockPos.class),mc,new BlockPos(9,71,8));
                require(WaypointManager.all().size()==2,"duplicate or cross-dimension bed removed");
                require(WaypointManager.all().stream().anyMatch(w->w.name.equals("Bed")&&dim.equals(w.dimension)&&w.x==9.5&&w.y==72&&w.z==8.5),"bed position update");
            } finally {WaypointManager.all().clear(); WaypointManager.all().addAll(saved); WaypointManager.save();}
        });
        runFixture("world.CompassModule","MODEL", () -> {
            CompassModule m=(CompassModule)module("world.CompassModule");
            m.setHudPosition(20,30);
            number(m,"width").set(300); bool(m,"degrees").set(true);
            require(m.hudX()==20 && m.hudY()==30 && m.hudWidth()==300 && m.hudHeight()==29,"compass layout with degrees");
            bool(m,"degrees").set(false);
            require(m.hudHeight()==16,"compass degrees panel height");
        });
        runFixture("pvp.TotemCounterModule","WORLD", () -> {
            TotemCounterModule m=(TotemCounterModule)module("pvp.TotemCounterModule");
            bool(m,"chat").set(false); bool(m,"self").set(true);
            m.setEnabled(true);
            try {
                TotemCounterModule.onPop(mc.player); TotemCounterModule.onPop(mc.player);
                List<String> lines=new ArrayList<>(); m.collectLines(lines);
                require(lines.size()==1 && lines.getFirst().endsWith(": 2"),"local totem count");
                bool(m,"self").set(false); TotemCounterModule.onPop(mc.player);
                lines.clear(); m.collectLines(lines); require(lines.getFirst().endsWith(": 2"),"self disabled ignored");
            } finally {m.setEnabled(false);}
            List<String> lines=new ArrayList<>(); m.collectLines(lines);
            require(lines.equals(List.of("Totems: -")),"prior totem count not cleared");
        });
        runFixture("pvp.PvpInfoModules$ComboCounterModule","MODEL", () -> {
            var m=(PvpInfoModules.ComboCounterModule)module("pvp.PvpInfoModules$ComboCounterModule");
            CombatTracker.resetSession();
            try {
                require(m.line().equals("Combo: -"),"empty combo");
                writeStatic(CombatTracker.class,"combo",1); require(m.line().equals("Combo: -"),"single hit readout");
                writeStatic(CombatTracker.class,"combo",3); require(m.line().equals("Combo: 3x"),"combo HUD readout");
            } finally {CombatTracker.resetSession();}
        });
        runFixture("pvp.PvpInfoModules$ReachDisplayModule","MODEL", () -> {
            var m=(PvpInfoModules.ReachDisplayModule)module("pvp.PvpInfoModules$ReachDisplayModule");
            CombatTracker.resetSession();
            try {
                require(m.line().equals("Reach: -"),"empty range readout");
                writeStatic(CombatTracker.class,"lastReach",2.25);
                writeStatic(CombatTracker.class,"lastReachAt",System.currentTimeMillis());
                require(m.line().equals("Reach: 2.25 bl."),"last observed range formatting");
                writeStatic(CombatTracker.class,"lastReachAt",0L);
                require(m.line().equals("Reach: -"),"expired range readout");
            } finally {CombatTracker.resetSession();}
        });
        runFixture("pvp.CombatTimerModule","WORLD", () -> {
            CombatTimerModule m=(CombatTimerModule)module("pvp.CombatTimerModule");
            m.setEnabled(true);
            try {
                m.onTick(); require(m.line()==null,"combat shown without event");
                write(m,"lastCombat",System.currentTimeMillis()); require(m.line()!=null&&m.line().startsWith("Combat: "),"active timer");
                write(m,"lastCombat",1L); require(m.line()==null,"expired timer");
            } finally {m.setEnabled(false);}
            require((long)read(m,"lastCombat")==0,"timer retained");
        });
        runFixture("qol.QolPackModules$ChatHistoryModule","MODEL", () -> {
            Module m=module("qol.QolPackModules$ChatHistoryModule");
            require(QolPackModules.ChatHistoryModule.limit(100)==100,"disabled history overrides vanilla");
            m.setEnabled(true);
            try {
                number(m,"size").set(750);
                require(QolPackModules.ChatHistoryModule.limit(100)==750,"larger history limit");
                require(QolPackModules.ChatHistoryModule.limit(1000)==1000,"should not shrink higher limit");
            } finally {m.setEnabled(false);}
        });
        runFixture("qol.QolPackModules$SoundFiltersModule","MODEL", () -> {
            Module m=module("qol.QolPackModules$SoundFiltersModule");
            var portal=Identifier.withDefaultNamespace("block.portal.ambient");
            var cow=Identifier.withDefaultNamespace("entity.cow.ambient");
            require(!QolPackModules.SoundFiltersModule.blocked(portal),"disabled sound filtered");
            m.setEnabled(true);
            try {
                require(QolPackModules.SoundFiltersModule.blocked(portal),"portal filter");
                require(!QolPackModules.SoundFiltersModule.blocked(cow),"unrelated sound filtered");
                text(m,"custom").set(" ENTITY.COW , ");
                require(QolPackModules.SoundFiltersModule.blocked(cow),"custom cached filter");
                text(m,"custom").set(" ");
                require(!QolPackModules.SoundFiltersModule.blocked(cow),"custom filter cache not invalidated");
            } finally {m.setEnabled(false);}
        });
        runFixture("qol.QolPackModules$AfkFpsModule","MODEL", () -> {
            Module m=module("qol.QolPackModules$AfkFpsModule");
            number(m,"after").set(10); number(m,"fps").set(15);
            m.setEnabled(true);
            try {
                require(QolPackModules.AfkFpsModule.limit()==0,"initial AFK throttle");
                write(m,"lastActive",System.currentTimeMillis()-11000);
                require(QolPackModules.AfkFpsModule.limit()==15,"AFK limit absent");
                write(m,"lastMouseX",-9999d); m.onTick();
                require(QolPackModules.AfkFpsModule.limit()==0,"activity did not reset AFK");
            } finally {m.setEnabled(false);}
        });
        runFixture("qol.QolPackModules$SkipFrontViewModule","MODEL", () -> {
            Module m=module("qol.QolPackModules$SkipFrontViewModule");
            require(!QolPackModules.SkipFrontViewModule.active(),"disabled front-skip active");
            m.setEnabled(true);
            try {require(QolPackModules.SkipFrontViewModule.active(),"skip activation predicate");}
            finally {m.setEnabled(false);}
        });
        runFixture("qol.QolPack2Modules$ChatEmojisModule","MODEL", () -> {
            Module m=module("qol.QolPack2Modules$ChatEmojisModule");
            require(!QolPack2Modules.ChatEmojisModule.pickerEnabled(),"disabled emoji picker active");
            m.setEnabled(true);
            try {
                require(QolPack2Modules.ChatEmojisModule.pickerEnabled(),"enabled picker absent");
                bool(m,"picker").set(false);
                require(!QolPack2Modules.ChatEmojisModule.pickerEnabled(),"picker setting ignored");
            } finally {m.setEnabled(false);}
        });
        runFixture("qol.QolPack2Modules$ChatCalculatorModule","MODEL", () -> {
            Module m=module("qol.QolPack2Modules$ChatCalculatorModule");
            near(parse(m,"2+3*4"),14,1e-9,"operator precedence");
            near(parse(m,"(2+3)*4"),20,1e-9,"parentheses");
            near(parse(m,"2^3^2"),512,1e-9,"right-associative power");
            near(parse(m,"sqrt(81)+1,5"),10.5,1e-9,"sqrt and comma decimal");
            require(call(m,"format",types(double.class),Double.POSITIVE_INFINITY).equals("∞"),"infinity format");
            require(call(m,"format",types(double.class),Double.NaN).equals("undefined"),"undefined format");
            boolean rejected=false;
            try {parse(m,"2+oops");} catch (RuntimeException expected) {rejected=true;}
            require(rejected,"invalid expression accepted");
        });
        runFixture("qol.QolPack2Modules$TabPingModule","MODEL", () -> {
            Module m=module("qol.QolPack2Modules$TabPingModule");
            require(QolPack2Modules.TabPingModule.color(79)==0xFF5BDA6A,"green ping boundary");
            require(QolPack2Modules.TabPingModule.color(80)==0xFFF2D14A,"yellow ping boundary");
            require(QolPack2Modules.TabPingModule.color(160)==0xFFF59E3D,"orange ping boundary");
            require(QolPack2Modules.TabPingModule.color(300)==0xFFE5484D,"red ping boundary");
            bool(m,"colors").set(false);
            require(QolPack2Modules.TabPingModule.color(300)==0xFFFFFFFF,"disabled colors");
        });
        runFixture("overview.StreamerModeModule","MODEL", () -> {
            Module m=module("overview.StreamerModeModule");
            m.setEnabled(true);
            try {
                require(StreamerModeModule.hideName()&&StreamerModeModule.hideCoords()&&StreamerModeModule.hideServer(),"privacy predicates");
                require(StreamerModeModule.mask("XYZ -123.5 64 23").equals("XYZ *** *** ***"),"coordinate masking");
                text(m,"fake").set(" "); require(StreamerModeModule.fakeName().equals("Streamer"),"empty nickname fallback");
                text(m,"others").set("Alice, Bob, X, "); require(StreamerModeModule.otherNames().equals(List.of("Alice","Bob")),"additional name list");
            } finally {m.setEnabled(false);}
        });
        runFixture("qol.NotepadModule","MODEL", () -> {
            Module m=module("qol.NotepadModule");
            require(!NotepadModule.logsDeaths(),"disabled notepad logs");
            m.setEnabled(true);
            try {require(NotepadModule.logsDeaths(),"notepad logging predicate");
                bool(m,"logDeaths").set(false); require(!NotepadModule.logsDeaths(),"disabled death history ignored");}
            finally {m.setEnabled(false);}
        });
    }

    private static String append(Module m, ItemStack stack) {
        List<Component> out=new ArrayList<>();
        call(m,"append",types(ItemStack.class,List.class),stack,out);
        return String.join(" ",out.stream().map(Component::getString).toList());
    }

    private static double parse(Module m,String expression) {
        try {
            Class<?> parser=Class.forName(m.getClass().getName()+"$Parser");
            Constructor<?> constructor=parser.getDeclaredConstructor(String.class);
            constructor.setAccessible(true);
            Object p=constructor.newInstance(expression);
            return (double)call(p,"parse",types());
        } catch (ReflectiveOperationException failure) {throw new AssertionError("parser fixture unavailable",failure);}
    }

    private void runFixture(String id,String grade,Runnable body) {
        require(observed.add(id),"duplicate fixture "+id);
        System.out.println("CV_LOCAL_FIXTURE_BEGIN "+id+"|"+grade);
        try {body.run(); System.out.println("CV_LOCAL_FIXTURE_PASS "+id+"|"+grade);}
        catch(RuntimeException|AssertionError failure) {
            failures++;
            System.err.println("CV_LOCAL_FIXTURE_FAIL "+id+"|"+grade);
            failure.printStackTrace(System.err);
        }
    }

    private Module module(String id) {
        Module m=modules.get(id); require(m!=null,"module not found "+id); return m;
    }
    private static Class<?>[] types(Class<?>... types){return types;}
    private static BooleanSetting bool(Object owner,String name){return (BooleanSetting)read(owner,name);}
    private static NumberSetting number(Object owner,String name){return (NumberSetting)read(owner,name);}
    private static ModeSetting mode(Object owner,String name){return (ModeSetting)read(owner,name);}
    private static TextSetting text(Object owner,String name){return (TextSetting)read(owner,name);}
    private static Field field(Class<?> owner,String name) {
        try {Field f=owner.getDeclaredField(name); f.setAccessible(true); return f;}
        catch(ReflectiveOperationException failure){throw new AssertionError("fixture field missing "+owner.getName()+"."+name,failure);}
    }
    private static Object read(Object owner,String name) {
        return readField(field(owner.getClass(),name),owner);
    }
    private static Object readStatic(Class<?> owner,String name){return readField(field(owner,name),null);}
    private static Object readField(Field field,Object owner) {
        try{return field.get(owner);}catch(IllegalAccessException failure){throw new AssertionError(failure);}
    }
    private static void write(Object owner,String name,Object value){writeField(field(owner.getClass(),name),owner,value);}
    private static void writeStatic(Class<?> owner,String name,Object value){writeField(field(owner,name),null,value);}
    private static void writeField(Field field,Object owner,Object value) {
        try{field.set(owner,value);}catch(IllegalAccessException failure){throw new AssertionError(failure);}
    }
    private static Object call(Object owner,String name,Class<?>[] sig,Object... args) {
        try{
            Method method=owner.getClass().getDeclaredMethod(name,sig);
            method.setAccessible(true); return method.invoke(owner,args);
        }catch(InvocationTargetException failure){
            if(failure.getCause() instanceof RuntimeException original) throw original;
            if(failure.getCause() instanceof Error original) throw original;
            throw new AssertionError("production call failed "+name,failure.getCause());
        }catch(ReflectiveOperationException failure){throw new AssertionError("fixture method missing "+owner.getClass().getName()+"."+name,failure);}
    }
    private static void near(double actual,double expected,double tolerance,String label) {
        require(Double.isFinite(actual)&&Math.abs(actual-expected)<=tolerance,label+": expected "+expected+", was "+actual);
    }
    private static void require(boolean condition,String message) {
        if(!condition)throw new AssertionError(message);
    }
}
