package net.developer.chromavisuals.qa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.compat.IrisCompat;
import net.developer.chromavisuals.compat.SodiumCompat;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleGroup;
import net.developer.chromavisuals.module.assist.AssistModule;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.client.render.WorldFx;
import net.developer.chromavisuals.module.effects.ShadersLiteModule;
import net.developer.chromavisuals.module.visuals.BloomModule;
import net.developer.chromavisuals.module.visuals.MotionBlurModule;
import net.developer.chromavisuals.module.visuals.HandShaderModule;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

import net.developer.chromavisuals.BuildInfo;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.client.mixin.ItemStackRenderStateAccessor;
import net.developer.chromavisuals.client.mixin.LayerRenderStateAccessor;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.lwjgl.glfw.GLFW;

/** Official Fabric dev-client smoke, only compiled when the QA source set is enabled. */
public final class ChromaClientSmoke implements FabricClientGameTest {
    // Exact, source-reviewed class names; no category-wide or future-module auto-enable.
    private static final String PREFIX = "net.developer.chromavisuals.module.";
    private static final Set<String> ALLOW = Set.of(
            "visuals.NeonStudioModule",
            "hud.DynamicIslandModule",
            "effects.MotionArtModule",
            "visuals.DirectorModule",
            "visuals.FullbrightModule",
            "visuals.CustomCrosshairModule",
            "visuals.BlockOutlineModule",
            "visuals.HitColorModule",
            "visuals.DamageNumbersModule",
            "visuals.CustomHandModule",
            "visuals.ChromaCapeModule",
            "visuals.CustomSkyModule",
            "visuals.MotionBlurModule",
            "visuals.BloomModule",
            "effects.ShadersLiteModule",
            "effects.CloudsHazeModule",
            "effects.ParticleThemeModule",
            "assist.CoordinatesModule",
            "assist.DirectionModule",
            "assist.DimensionModule",
            "assist.BiomeModule",
            "assist.TimeModule",
            "assist.WeatherModule",
            "assist.ChunkCoordinatesModule",
            "assist.RegionCoordinatesModule",
            "assist.SpawnDistanceModule",
            "assist.DeathCoordinatesModule",
            "assist.DistanceToDeathModule",
            "assist.SessionTimeModule",
            "hud.PlayerBarsModule",
            "hud.TargetHudModule",
            "effects.TrailsModule",
            "effects.GlowEffectsModule",
            "effects.AmbientMistModule",
            "effects.WinterModule",
            "assist.ExtraInfoModules$ClockModule",
            "assist.ExtraInfoModules$WorldDayModule",
            "assist.ExtraInfoModules$MoonPhaseModule",
            "assist.ExtraInfoModules$EntityCountModule",
            "assist.ExtraInfoModules$FallDistanceModule",
            "assist.ExtraInfoModules$VerticalSpeedModule",
            "assist.ExtraInfoModules$ArmorPointsModule",
            "assist.ExtraInfoModules$ArmorDurabilityModule",
            "assist.ExtraInfoModules$PotionEffectsModule",
            "assist.ExtraInfoModules$ItemCountersModule",
            "assist.InfoModules$LightLevelModule",
            "hud.HealthHudModule",
            "hud.ArmorHudModule",
            "hud.HungerHudModule",
            "hud.SaturationHudModule",
            "hud.AirHudModule",
            "hud.XpHudModule",
            "hud.KeystrokesHudModule",
            "hud.DurabilityWarningModule",
            "hud.PotionRingsModule",
            "hud.DamageDirectionModule",
            "visuals.HitMarkerModule",
            "visuals.KillEffectsModule",
            "visuals.MobHealthBarsModule",
            "hud.CustomHotbarModule",
            "visuals.InventoryThemeModule",
            "effects.GroundAuraModule",
            "visuals.ChinaHatModule",
            "visuals.HandShaderModule",
            "visuals.ItemLabelsModule",
            "visuals.WeatherChangerModule",
            "visuals.OverlayTweaksModule",
            "assist.SessionStatsModule",
            "assist.MoreInfoModules$PortalCoordsModule",
            "assist.MoreInfoModules$DayNightTimerModule",
            "assist.MoreInfoModules$StopwatchModule",
            "assist.MoreInfoModules$ElytraInfoModule",
            "assist.MoreInfoModules$HorseStatsModule",
            "hud.BreakProgressModule",
            "hud.ItemCooldownsModule",
            "hud.DangerWarningsModule",
            "hud.FpsGraphModule",
            "hud.BiomeTitleModule",
            "effects.NatureAmbienceModules$FirefliesModule",
            "effects.NatureAmbienceModules$FallingLeavesModule",
            "effects.NatureAmbienceModules$ProjectileTrailsModule",
            "hud.BowChargeModule",
            "hud.InventoryHudModule",
            "hud.HotbarDurabilityModule",
            "hud.NotesModule",
            "hud.ScoreboardTweaksModule",
            "assist.WorkInfoModules$RedstoneInfoModule",
            "assist.WorkInfoModules$CropGrowthModule",
            "assist.WorkInfoModules$MiningStatsModule",
            "assist.WorkInfoModules$AfkTimerModule",
            "effects.AuraModule",
            "visuals.RaritySlotsModule",
            "visuals.TntTimerModule",
            "hud.ItemPickupFeedModule",
            "effects.BreakEffectsModule",
            "effects.SkyExtrasModules$RainbowModule",
            "effects.SkyExtrasModules$ShootingStarsModule",
            "effects.CaveDustModule",
            "visuals.NightVisionFixModule",
            "assist.WorkInfoModules$BestToolModule",
            "assist.WorkInfoModules$XpInfoModule",
            "assist.WorkInfoModules$RangefinderModule",
            "assist.InfoPackModules$ClimateModule",
            "assist.InfoPackModules$ArmorStatsModule",
            "assist.InfoPackModules$AttackDamageModule",
            "assist.InfoPackModules$OreLevelsModule",
            "assist.InfoPackModules$MiningTimeModule",
            "assist.InfoPackModules$ParticleCountModule",
            "assist.InfoPackModules$FrameTimeModule",
            "assist.InfoPackModules$SlimeChunkModule",
            "assist.InfoPackModules$HeldTotalModule",
            "assist.InfoPackModules$FullMoonModule",
            "assist.InfoPackModules$SleepStatusModule",
            "assist.InfoPackModules$PlacedBlocksModule",
            "assist.InfoPackModules$BuildLimitModule",
            "assist.InfoPackModules$LastHitModule",
            "assist.InfoPackModules$WorldBorderModule",
            "effects.ParticlePackModules$RainRipplesModule",
            "effects.ParticlePackModules$ColdBreathModule",
            "effects.ParticlePackModules$WetDripsModule",
            "effects.ParticlePackModules$PollenModule",
            "effects.ParticlePackModules$BreathBubblesModule",
            "effects.ParticlePackModules$PlaceEffectsModule",
            "effects.ParticlePackModules$TorchSparksModule",
            "effects.ParticlePackModules$ElytraTrailModule",
            "effects.ParticlePackModules$BigSplashModule",
            "effects.ParticlePackModules$CritStarsModule",
            "effects.ParticlePackModules$LevelUpEffectModule",
            "visuals.ScreenFxModules$LensFlareModule",
            "visuals.ScreenFxModules$SpeedLinesModule",
            "visuals.ScreenFxModules$RainOnScreenModule",
            "visuals.ScreenFxModules$CinematicBarsModule",
            "hud.HudPackModules$AnalogClockModule",
            "hud.HudPackModules$HotbarNumbersModule",
            "hud.HudPackModules$DayProgressModule",
            "hud.HudPackModules$ThirdPersonCrosshairModule",
            "assist.InfoPack2Modules$WeatherForecastModule",
            "assist.InfoPack2Modules$CpuUsageModule",
            "assist.InfoPack2Modules$RealDateModule",
            "assist.InfoPack2Modules$OdometerModule",
            "assist.InfoPack2Modules$PhantomTimerModule",
            "assist.InfoPack2Modules$FoodNeededModule",
            "assist.InfoPack2Modules$PlacementFacingModule",
            "effects.ParticlePack2Modules$LavaEmbersModule",
            "effects.ParticlePack2Modules$HealHeartsModule",
            "effects.ParticlePack2Modules$EnchantedSparklesModule",
            "effects.ParticlePack2Modules$DesertWindModule",
            "visuals.ScreenFx2Modules$HurtFlashModule",
            "visuals.ScreenFx2Modules$LightningFlashModule",
            "visuals.ScreenFx2Modules$FilmGrainModule",
            "visuals.ScreenFx2Modules$ScanlinesModule",
            "hud.HudPack2Modules$PaperDollModule",
            "hud.HudPack2Modules$CustomTextModule",
            "hud.HudPack2Modules$WatermarkModule",
            "assist.InfoModules$SpeedModule",
            "assist.InfoModules$RotationModule",
            "assist.InfoModules$PlayerStateModule",
            "assist.InfoModules$EntityInfoModule",
            "assist.InfoModules$BlockInfoModule",
            "assist.InfoModules$HeldItemModule",
            "assist.InfoModules$FreeSlotsModule",
            "effects.FogModule",
            "visuals.ScreenVignetteModule",
            "visuals.JumpEffectModule",
            "visuals.LandingEffectModule",
            "assist.InfoModules$FpsModule",
            "assist.InfoModules$MemoryModule"
    );
    private static final Map<String, String> SKIP = Map.ofEntries(
            Map.entry("visuals.MusicVisualizerModule", "system media/audio capture"),
            Map.entry("effects.OptimizationModule", "persistent options and backup/options lifecycle"),
            Map.entry("visuals.ShulkerPreviewModule", "ender chest memory/persistence and specialized container context"),
            Map.entry("assist.ExtraInfoModules$PlayersOnlineModule", "server player list"),
            Map.entry("assist.ExtraInfoModules$ServerModule", "server address"),
            Map.entry("hud.MusicWidgetModule", "system media acquisition"),
            Map.entry("hud.LyricsModule", "system media acquisition"),
            Map.entry("hud.ScreenshotsModule", "filesystem/clipboard/process side effects"),
            Map.entry("visuals.CustomSwordsModule", "resource pack file writes/options reload; separate test needed"),
            Map.entry("assist.ServerTpsModule", "network/server telemetry"),
            Map.entry("assist.InfoPackModules$ServerLagModule", "network/server telemetry"),
            Map.entry("hud.HudPackModules$SpectrumHudModule", "system audio capture"),
            Map.entry("assist.InfoPack2Modules$PacketsModule", "network telemetry"),
            Map.entry("hud.HudPack2Modules$PingGraphModule", "network ping telemetry"),
            Map.entry("assist.InfoModules$PingModule", "network ping telemetry"),
            Map.entry("hud.NotificationsModule", "server player join/leave tracking and audio side effects"),
            Map.entry("assist.ExtraInfoModules$NearbyPlayersModule", "specialized nearby player context; no other players")
    );
    private int lifecycleErrors;

    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.waitTicks(5);
        context.runOnClient(client -> {
            FabricLoader loader = FabricLoader.getInstance();
            String mcVersion = loader.getModContainer("minecraft").orElseThrow()
                    .getMetadata().getVersion().getFriendlyString();
            require("26.1.2".equals(mcVersion), "unexpected Minecraft version: " + mcVersion);
            require(loader.isModLoaded("chromavisuals"), "missing mod");
            require(!"dev".equals(BuildInfo.VERSION), "missing version metadata");
            require(ModuleManager.all().size() >= 50, "client module registration incomplete");
            require(ItemStackRenderStateAccessor.class.isAssignableFrom(ItemStackRenderState.class),
                    "item render state accessor not applied");
            require(LayerRenderStateAccessor.class.isAssignableFrom(ItemStackRenderState.LayerRenderState.class),
                    "item render layer accessor not applied");
            System.out.println("CV_SMOKE_CLIENT_INFO minecraft=" + mcVersion + " mod="
                    + BuildInfo.VERSION + " modules=" + ModuleManager.all().size());
        });
        if (!activePackRequested()) screenshot(context, "cv-title");
        marker("TITLE");
        context.runOnClient(client -> verifyCompatProfile());
        marker("COMPAT");

        // Fabric's own disposable integrated world, never a public server.
        Map<Module, Boolean> activeAtDisconnect = new LinkedHashMap<>();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            context.waitFor(client -> client.level != null && client.player != null && client.screen == null, 300);
            context.waitTicks(20);
            // Fabric takeScreenshot() calls GameRenderer.render() out of the normal frame lifecycle.
            // Sodium requires its per-frame terrain uniforms; only normal frames are exercised here.
            System.out.println("CV_SMOKE_WORLD_NORMAL_FRAMES (no forced screenshot)");
            marker("WORLD");
            context.runOnClient(client -> {
                verifyShaderState(activePackRequested());
                require(SodiumCompat.SODIUM, "Sodium compat detection missing in world");
                int readable = 0;
                for (String key : SodiumCompat.targets(3).keySet()) {
                    String value = SodiumCompat.get(key);
                    if (value != null) readable++;
                    System.out.println("CV_SODIUM_OPTION " + key + "=" + (value == null ? "(unavailable)" : value));
                }
                System.out.println("CV_SODIUM_OPTIONS_READABLE " + readable + "/" + SodiumCompat.targets(3).size());
            });
            marker("COMPAT_WORLD");

            // Exercise the actual registered keyboard binding, not a synthetic setScreen().
            context.getInput().pressKey(GLFW.GLFW_KEY_J);
            context.waitForScreen(MyModMenuScreen.class);
            context.waitTicks(5);
            // Menu is confirmed by the actual key binding + expected screen, no synthetic frame.
            marker("J_MENU");

            context.getInput().pressKey(GLFW.GLFW_KEY_J);
            context.waitFor(client -> client.screen == null, 100);
            context.waitTicks(5);
            marker("J_CLOSE");

            exerciseLocalModules(context);
            prepareActiveGpuDisconnect(context, world, activeAtDisconnect);
        }
        context.waitFor(client -> client.level == null && client.player == null, 200);
        context.waitTicks(5);
        context.runOnClient(client -> {
            // The actual owned objects must be gone; not just "no thrown exception".
            require(read(WorldFx.class, null, "worldUbo") == null, "world uniform survived disconnect");
            require(read(WorldFx.class, null, "copy") == null, "world copy texture survived disconnect");
            Object guard = read(WorldFx.class, null, "WORLD");
            require(read(guard.getClass(), guard, "probeBuffer") == null, "GPU probe survived disconnect");
            System.out.println("CV_WORLD_TEARDOWN clientLevel=" + (client.level != null)
                    + " clientPlayer=" + (client.player != null)
                    + " allocator=" + (read(WorldDraw.class, null, "allocator") != null)
                    + " ownedSource=" + (read(WorldDraw.class, null, "ownedSource") != null));
            require(read(WorldDraw.class, null, "allocator") == null, "world allocator survived disconnect");
            require(read(WorldDraw.class, null, "ownedSource") == null, "world buffer source survived disconnect");
            boolean glintOwned = read(HandShaderModule.class, HandShaderModule.INSTANCE, "texture") != null;
            System.out.println("CV_GLINT_TEARDOWN owned=" + glintOwned);
            require(!glintOwned, "owned hand glint survived disconnect");
            for (Map.Entry<Module, Boolean> entry : activeAtDisconnect.entrySet()) {
                entry.getKey().setEnabled(entry.getValue());
            }
        });
        marker("ACTIVE_GPU_DISCONNECT");
        marker("DISCONNECT");
        require(lifecycleErrors == 0, lifecycleErrors + " direct module lifecycle failure(s)");
        marker("LIFECYCLE");
    }

    private static void verifyCompatProfile() {
        FabricLoader loader = FabricLoader.getInstance();
        String profile = System.getenv("CV_COMPAT_PROFILE");
        require("sodium".equals(profile) || "iris-off".equals(profile) || activePackRequested(), "missing requested compatibility profile");
        boolean withIris = !"sodium".equals(profile);
        require(loader.isModLoaded("sodium") && SodiumCompat.SODIUM, "requested Sodium not loaded");
        String sodium = SodiumCompat.version("sodium");
        String expectedSodium = withIris ? "0.9.2" : "0.9.4";
        require(sodium.equals(expectedSodium) || sodium.startsWith(expectedSodium + "+"), "unexpected Sodium version: " + sodium);
        require(loader.isModLoaded("iris") == withIris, "unexpected Iris presence");
        if (withIris) {
            String iris = SodiumCompat.version("iris");
            require(iris.equals("1.11.4") || iris.startsWith("1.11.4+"), "unexpected Iris version: " + iris);
        }
        if (!activePackRequested()) verifyShaderState(false);
        System.out.println("CV_COMPAT_PROFILE profile=" + profile + " sodium=" + sodium
                + " iris=" + (withIris ? SodiumCompat.version("iris") : "(absent)")
                + " requestedPack=" + (activePackRequested() ? "CV_QA_Tint" : "(off)"));
    }

    private static boolean activePackRequested() {
        return "iris-active".equals(System.getenv("CV_COMPAT_PROFILE"));
    }

    private static void verifyShaderState(boolean expected) {
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object instance = api.getMethod("getInstance").invoke(null);
                require(Boolean.valueOf(expected).equals(api.getMethod("isShaderPackInUse").invoke(instance)),
                        "Iris API did not confirm expected shaderpack state: " + expected);
            } catch (ReflectiveOperationException error) {
                throw new AssertionError("Iris shaderpack state unavailable", error);
            }
        }
        require(IrisCompat.shaderActive() == expected, "Chroma shaderpack guard differs from Iris API");
        System.out.println("CV_COMPAT_SHADER_STATE active=" + expected);
    }

    private void exerciseLocalModules(ClientGameTestContext context) {
        context.runOnClient(client -> {
            require(client.level != null && client.player != null && client.screen == null, "world unavailable");
            require(ModConfig.hudEnabled && !client.options.hideGui, "HUD unavailable");
        });
        List<Module> modules = context.computeOnClient(client -> List.copyOf(ModuleManager.all()));
        Map<String, Boolean> inventory = new LinkedHashMap<>();
        for (Module module : modules) {
            String clazz = module.getClass().getName();
            String local = clazz.startsWith(PREFIX) ? clazz.substring(PREFIX.length()) : clazz;
            String id = local + "|" + module.name();
            if (module instanceof ModuleGroup) {
                System.out.println("CV_MODULE_SKIP " + id + "|derived group; may activate unreviewed parts");
                continue;
            }
            if (!ALLOW.contains(local) || module.isHidden()) {
                System.out.println("CV_MODULE_SKIP " + id + "|" + SKIP.getOrDefault(local,
                        module.isHidden() ? "hidden function" : "out of reviewed local visual/HUD/Assist scope"));
                continue;
            }
            require(inventory.put(local, Boolean.TRUE) == null, "duplicate test class: " + local);
            boolean original = context.computeOnClient(client -> module.isEnabled());
            boolean success = false;
            System.out.println("CV_MODULE_BEGIN " + id);
            try {
                int before = context.computeOnClient(client -> {
                    require(client.player != null && client.level != null, "lost world");
                    module.setEnabled(false);
                    module.setEnabled(true);
                    require(module.isEnabled(), "enable did not stick");
                    return client.player.tickCount;
                });
                // A real integrated-world client tick/render sequence, with only this case newly enabled.
                context.waitTicks(3);
                context.runOnClient(client -> {
                    require(module.isEnabled(), "module unexpectedly disabled");
                    require(client.player != null && client.player.tickCount > before, "client player did not tick");
                    // Explicitly exercise the local Assist data provider as well as the normal HUD path.
                    if (module instanceof AssistModule assist) {
                        List<String> lines = new ArrayList<>();
                        assist.collectLines(lines);
                    }
                    module.setEnabled(false);
                    require(!module.isEnabled(), "disable did not stick");
                });
                context.waitTick();
                success = true;
            } catch (RuntimeException | AssertionError failure) {
                lifecycleErrors++;
                System.err.println("CV_MODULE_ERROR " + id + "|direct exception");
                failure.printStackTrace(System.err);
            } finally {
                try {
                    context.runOnClient(client -> {
                        module.setEnabled(original);
                        require(module.isEnabled() == original, "restore did not stick");
                    });
                } catch (RuntimeException | AssertionError failure) {
                    success = false;
                    lifecycleErrors++;
                    System.err.println("CV_MODULE_ERROR " + id + "|restore exception");
                    failure.printStackTrace(System.err);
                }
            }
            if (success) System.out.println("CV_MODULE_LIFECYCLE_OK " + id);
            System.out.println("CV_MODULE_END " + id);
        }
        require(inventory.keySet().equals(ALLOW), "missing/hidden allowlist classes: " +
                ALLOW.stream().filter(key -> !inventory.containsKey(key)).toList());
        System.out.println("CV_MODULE_TOTAL tested=" + inventory.size() + " registry=" + modules.size()
                + " direct_errors=" + lifecycleErrors);
    }

    private void prepareActiveGpuDisconnect(ClientGameTestContext context, TestSingleplayerContext world,
                                            Map<Module, Boolean> original) {
        // Test fixture setup in this disposable integrated world only; no external server.
        world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
        context.waitFor(client -> client.player != null &&
                client.player.getMainHandItem().is(Items.DIAMOND_SWORD), 200);
        context.runOnClient(client -> {
            List<Module> tested = activePackRequested()
                    ? List.of(ShadersLiteModule.INSTANCE, BloomModule.INSTANCE, MotionBlurModule.INSTANCE, HandShaderModule.INSTANCE)
                    : List.of(ShadersLiteModule.INSTANCE, BloomModule.INSTANCE, HandShaderModule.INSTANCE);
            for (Module module : tested) {
                require(module != null, "missing targeted disconnect module");
                original.put(module, module.isEnabled());
                module.setEnabled(true);
                require(module.isEnabled(), "targeted module did not enable: " + module.name());
            }
        });
        // Keep the targeted modules active only in this dedicated teardown regression. Normal 167 cases run separately.
        context.waitTicks(30);
        context.runOnClient(client -> {
            verifyShaderState(activePackRequested());
            Object guard = read(WorldFx.class, null, "WORLD");
            if (activePackRequested()) {
                // An actual shaderpack is running, not a fake API result. Our post-process
                // must yield while enabled modules retain their state.
                for (String name : List.of("worldUbo", "motionUbo", "downUbo", "finalUbo", "copy", "bloomA", "bloomB")) {
                    require(read(WorldFx.class, null, name) == null, "postprocess allocated under active Iris: " + name);
                }
                for (String name : List.of("WORLD", "MOTION", "POST")) {
                    Object stage = read(WorldFx.class, null, name);
                    require(read(stage.getClass(), stage, "probeBuffer") == null, "probe allocated under active Iris: " + name);
                }
                for (Module module : original.keySet()) require(module.isEnabled(), "guard unexpectedly disabled " + module.name());
            } else {
                require(read(WorldFx.class, null, "worldUbo") != null, "no actual WorldFx uniform allocation");
                require(read(guard.getClass(), guard, "probeBuffer") != null, "no actual WorldFx probe allocation");
            }
            require(read(WorldDraw.class, null, "allocator") != null, "no actual WorldDraw allocator");
            Object glint = read(HandShaderModule.class, HandShaderModule.INSTANCE, "texture");
            require(glint instanceof DynamicTexture && client.getTextureManager().getTexture(
                    Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png")) == glint,
                    "held-item render hook did not install owned glint");
            System.out.println("CV_GLINT_OWNED_READY true");
        });
        // GPU allocations above were observed after normal frames; do not force an extra render.
        marker(activePackRequested() ? "ACTIVE_GPU_SUPPRESSED" : "ACTIVE_GPU_READY");
    }

    private static Object read(Class<?> owner, Object instance, String name) {
        try {
            var field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("not able to inspect owned resource: " + owner.getName() + "." + name, failure);
        }
    }

    private static void screenshot(ClientGameTestContext context, String name) {
        Path path = context.takeScreenshot(name);
        try {
            require(Files.isRegularFile(path) && Files.size(path) > 0, "empty screenshot: " + path);
        } catch (java.io.IOException error) {
            throw new AssertionError("could not verify screenshot: " + path, error);
        }
        System.out.println("CV_SMOKE_SCREENSHOT " + name + "=" + path.toAbsolutePath());
    }

    private static void marker(String name) {
        System.out.println("CV_SMOKE_" + name + "_PASS");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
