package net.developer.chromavisuals.client;

import net.developer.chromavisuals.client.HudStyle;

import com.mojang.blaze3d.platform.InputConstants;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.FriendsShortcut;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.client.HudEditor;
import net.developer.chromavisuals.config.LegacyConfigIO;
import net.developer.chromavisuals.config.ModuleConfigStore;
import net.developer.chromavisuals.module.assist.AssistPanelRenderer;
import net.developer.chromavisuals.module.assist.BiomeModule;
import net.developer.chromavisuals.module.assist.ChunkCoordinatesModule;
import net.developer.chromavisuals.module.assist.CoordinatesModule;
import net.developer.chromavisuals.module.assist.DeathCoordinatesModule;
import net.developer.chromavisuals.module.assist.DeathTracker;
import net.developer.chromavisuals.module.assist.DimensionModule;
import net.developer.chromavisuals.module.assist.DirectionModule;
import net.developer.chromavisuals.module.assist.DistanceToDeathModule;
import net.developer.chromavisuals.module.assist.InfoModules;
import net.developer.chromavisuals.module.assist.RegionCoordinatesModule;
import net.developer.chromavisuals.module.assist.ExtraInfoModules;
import net.developer.chromavisuals.module.assist.SessionTimeModule;
import net.developer.chromavisuals.module.assist.SpawnDistanceModule;
import net.developer.chromavisuals.module.assist.TimeModule;
import net.developer.chromavisuals.module.assist.WeatherModule;
import net.developer.chromavisuals.module.effects.FogModule;
import net.developer.chromavisuals.module.hud.AirHudModule;
import net.developer.chromavisuals.module.hud.ArmorHudModule;
import net.developer.chromavisuals.module.hud.HealthHudModule;
import net.developer.chromavisuals.module.hud.HungerHudModule;
import net.developer.chromavisuals.module.hud.KeystrokesHudModule;
import net.developer.chromavisuals.module.hud.MusicWidgetModule;
import net.developer.chromavisuals.module.hud.SaturationHudModule;
import net.developer.chromavisuals.module.hud.XpHudModule;
import net.developer.chromavisuals.module.overview.CameraTweaksModule;
import net.developer.chromavisuals.module.overview.FreeLookModule;
import net.developer.chromavisuals.module.overview.ZoomModule;
import net.developer.chromavisuals.module.pvp.AttackCooldownModule;
import net.developer.chromavisuals.module.pvp.ClickTracker;
import net.developer.chromavisuals.module.pvp.CpsCounterModule;
import net.developer.chromavisuals.module.visuals.CustomCrosshairModule;
import net.developer.chromavisuals.module.visuals.FullbrightModule;
import net.developer.chromavisuals.module.visuals.JumpEffectModule;
import net.developer.chromavisuals.module.visuals.LandingEffectModule;
import net.developer.chromavisuals.module.visuals.ScreenVignetteModule;
import net.developer.chromavisuals.module.world.WaypointModule;
import net.developer.chromavisuals.waypoint.WaypointManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public class ChromaVisualsClient implements ClientModInitializer {

    private static KeyMapping openMenuKey;

    private static final KeyMapping.Category KEY_CATEGORY =
            KeyMapping.Category.register(
                    Identifier.fromNamespaceAndPath("chromavisuals", "general")
            );

    private static final Identifier HUD_ID =
            Identifier.fromNamespaceAndPath("chromavisuals", "hud");

    private static int autosaveTicks = 0;
    private static final int AUTOSAVE_INTERVAL_TICKS = 20 * 30; // раз в 30 секунд

    private static Method hudElementMethod;
    private static Object lastConnection;

    @Override
    public void onInitializeClient() {

        ModFont.registerReloadListener();
        registerModules();
        net.developer.chromavisuals.client.gui.changelog.TitleJournal.register();
        net.developer.chromavisuals.api.module.FeatureGroups.install();
        net.developer.chromavisuals.module.pvp.CombatTracker.register();

        // Загрузка конфига - после регистрации, иначе нечего заполнять
        // Любая проблема с файлами конфигов не должна ронять игру: при ошибке остаются значения по умолчанию
        safely("legacy config", LegacyConfigIO::load);
        ModConfig.sanitize();
        safely("module config", ModuleConfigStore::load);
        ModuleManager.syncGroups();
        // Автопилот никогда не стартует включённым (на старте игрок ещё не на Гасте)
        safely("waypoints", WaypointManager::load);
        safely("hud layout", net.developer.chromavisuals.config.HudLayout::load);

        openMenuKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(
                        "key.chromavisuals.open_menu",
                        InputConstants.Type.KEYSYM,
                        GLFW.GLFW_KEY_J,
                        KEY_CATEGORY
                )
        );

        FriendsShortcut.register(KEY_CATEGORY);

        ZoomModule.zoomKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(
                        "key.chromavisuals.zoom",
                        InputConstants.Type.KEYSYM,
                        GLFW.GLFW_KEY_C,
                        KEY_CATEGORY
                )
        );

        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (connection, client) -> net.developer.chromavisuals.friends.Friends.resetConnection());
        ClientTickEvents.END_CLIENT_TICK.register(ChromaVisualsClient::onClientTick);

        // Плащ ChromaVisuals - отдельный слой модели игрока
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register(
                (type, renderer, helper, context) -> {
                    if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar) {
                        helper.register(new net.developer.chromavisuals.client.render.ChromaCapeLayer(avatar));
                    }
                });

        // При закрытии игры сохраняем конфиг и возвращаем изменённые настройки игры (FOV, гамма и т.д.)
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            net.developer.chromavisuals.friends.SocialClient.shutdown();
            saveAll();
            ModuleManager.shutdownAll();
            net.developer.chromavisuals.media.MediaSession.shutdown();
            net.developer.chromavisuals.media.AudioMeter.shutdown();
            net.developer.chromavisuals.media.CoverArt.shutdown();
            net.developer.chromavisuals.media.player.MusicPlayer.stop();
        });

        // Ванильный прицел скрывается, пока включён Custom Crosshair (без миксина).
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, deltaTracker) -> {
            CustomCrosshairModule crosshair = CustomCrosshairModule.INSTANCE;

            // Ванильный прицел прячем только если свой действительно нарисуется (HUD включён)
            if (crosshair != null && crosshair.isEnabled() && ModConfig.hudEnabled) {
                return;
            }

            invokeHudElement(original, graphics, deltaTracker);
        });

        // Ванильные значки эффектов прячутся, пока Potion Rings заменяет их своей панелью.
        HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, original -> (graphics, deltaTracker) -> {
            net.developer.chromavisuals.module.hud.PotionRingsModule rings = net.developer.chromavisuals.module.hud.PotionRingsModule.INSTANCE;
            if (rings != null && rings.hidesVanilla()) {
                return;
            }
            invokeHudElement(original, graphics, deltaTracker);
        });

        HudElementRegistry.addLast(HUD_ID, ChromaVisualsClient::renderHud);

        // Мировой рендер снежного покрова и следов (функция Winter)
        safely("winter renderer", net.developer.chromavisuals.module.effects.WinterRenderer::register);
    }

    /**
     * Вызывает единственный абстрактный метод HudElement. Имя этого метода
     * менялось между версиями (render / extractRenderState), поэтому
     * находим его один раз через рефлексию, а не привязываемся к имени.
     */
    private static void invokeHudElement(HudElement element, Object graphics, Object deltaTracker) {
        try {
            if (hudElementMethod == null) {
                for (Method method : HudElement.class.getMethods()) {
                    if (Modifier.isAbstract(method.getModifiers())) {
                        hudElementMethod = method;
                        break;
                    }
                }
            }

            if (hudElementMethod != null) {
                hudElementMethod.invoke(element, graphics, deltaTracker);
            }
        } catch (ReflectiveOperationException ignored) {
            // Если вызвать не удалось - просто не рисуем ванильный прицел в этот кадр.
        }
    }

    private void registerModules() {
        // ВИЗУАЛЬНЫЕ
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.NeonStudioModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.DynamicIslandModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.MotionArtModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.DirectorModule());
        ModuleManager.register(new FullbrightModule());
        ModuleManager.register(new CustomCrosshairModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.BlockOutlineModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.HitColorModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.DamageNumbersModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.CustomHandModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ChromaCapeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.CustomSkyModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.MotionBlurModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.BloomModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.MusicVisualizerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ShadersLiteModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.CloudsHazeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticleThemeModule());

        // ВСПОМОГАТЕЛЬНЫЕ (информационная панель)
        ModuleManager.register(new CoordinatesModule());
        ModuleManager.register(new DirectionModule());
        ModuleManager.register(new DimensionModule());
        ModuleManager.register(new BiomeModule());
        ModuleManager.register(new TimeModule());
        ModuleManager.register(new WeatherModule());
        ModuleManager.register(new ChunkCoordinatesModule());
        ModuleManager.register(new RegionCoordinatesModule());
        ModuleManager.register(new SpawnDistanceModule());
        ModuleManager.register(new DeathCoordinatesModule());
        ModuleManager.register(new DistanceToDeathModule());
        ModuleManager.register(new SessionTimeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.PlayerBarsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.TargetHudModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.TrailsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.GlowEffectsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.AmbientMistModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.WinterModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.OptimizationModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ShulkerPreviewModule());
        ModuleManager.register(new ExtraInfoModules.ClockModule());
        ModuleManager.register(new ExtraInfoModules.WorldDayModule());
        ModuleManager.register(new ExtraInfoModules.MoonPhaseModule());
        ModuleManager.register(new ExtraInfoModules.EntityCountModule());
        ModuleManager.register(new ExtraInfoModules.PlayersOnlineModule());
        ModuleManager.register(new ExtraInfoModules.ServerModule());
        ModuleManager.register(new ExtraInfoModules.FallDistanceModule());
        ModuleManager.register(new ExtraInfoModules.VerticalSpeedModule());
        ModuleManager.register(new ExtraInfoModules.ArmorPointsModule());
        ModuleManager.register(new ExtraInfoModules.ArmorDurabilityModule());
        ModuleManager.register(new ExtraInfoModules.PotionEffectsModule());
        ModuleManager.register(new ExtraInfoModules.ItemCountersModule());
        ModuleManager.register(new ExtraInfoModules.NearbyPlayersModule());

        // PvP (только ваши собственные данные)
        ModuleManager.register(new CpsCounterModule());
        ModuleManager.register(new AttackCooldownModule());

        // ОБЗОР
        ModuleManager.register(new ZoomModule());
        ModuleManager.register(new CameraTweaksModule());
        ModuleManager.register(new FreeLookModule());
        ModuleManager.register(new InfoModules.LightLevelModule());

        // HUD
        ModuleManager.register(new HealthHudModule());
        ModuleManager.register(new ArmorHudModule());
        ModuleManager.register(new HungerHudModule());
        ModuleManager.register(new SaturationHudModule());
        ModuleManager.register(new AirHudModule());
        ModuleManager.register(new XpHudModule());
        ModuleManager.register(new KeystrokesHudModule());
        ModuleManager.register(new MusicWidgetModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.LyricsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.NotificationsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.DurabilityWarningModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.PotionRingsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.DamageDirectionModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.ScreenshotsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.media.VideoRecorderModule());
        ModuleManager.register(new net.developer.chromavisuals.module.media.DiscordRpcModule());

        // WORLD
        ModuleManager.register(new WaypointModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.ProfileHotkeysModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.ChatTranslatorModule());

        // BUILD (строителям)
        ModuleManager.register(new net.developer.chromavisuals.module.build.PlacementPreviewModule());
        ModuleManager.register(new net.developer.chromavisuals.module.build.RulerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.build.ShapeGuideModule());
        ModuleManager.register(new net.developer.chromavisuals.module.build.BlockPaletteModule());
        ModuleManager.register(new net.developer.chromavisuals.module.build.SpawnOverlayModule());

        // НОВОЕ: карта, компас, бой, визуал, удобство
        ModuleManager.register(new net.developer.chromavisuals.module.world.MinimapModule());
        ModuleManager.register(new net.developer.chromavisuals.module.world.CompassModule());
        ModuleManager.register(new net.developer.chromavisuals.module.pvp.PvpInfoModules.ComboCounterModule());
        ModuleManager.register(new net.developer.chromavisuals.module.pvp.PvpInfoModules.ReachDisplayModule());
        ModuleManager.register(new net.developer.chromavisuals.module.pvp.TotemCounterModule());
        ModuleManager.register(new net.developer.chromavisuals.module.pvp.FunTimeHelperModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.HitMarkerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.KillEffectsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.MobHealthBarsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.CustomSwordsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.pvp.EnemyArmorModule());
        ModuleManager.register(new net.developer.chromavisuals.module.pvp.FakePlayerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.CustomHotbarModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.InventoryThemeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.GroundAuraModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ChinaHatModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.HandShaderModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.ModBrowserModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ItemLabelsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.WeatherChangerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.OverlayTweaksModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.ThirdPersonModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.ChatTweaksModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.BetterTooltipsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.BreakReminderModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.SessionStatsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.ServerTpsModule());

        ModuleManager.register(new net.developer.chromavisuals.module.assist.MoreInfoModules.PortalCoordsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.MoreInfoModules.DayNightTimerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.MoreInfoModules.StopwatchModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.MoreInfoModules.ElytraInfoModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.MoreInfoModules.HorseStatsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.BreakProgressModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.ItemCooldownsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.DangerWarningsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.FpsGraphModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.BiomeTitleModule());
        ModuleManager.register(new net.developer.chromavisuals.module.world.BedWaypointModule());
        ModuleManager.register(new net.developer.chromavisuals.module.world.CopyCoordinatesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.NatureAmbienceModules.FirefliesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.NatureAmbienceModules.FallingLeavesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.NatureAmbienceModules.ProjectileTrailsModule());

        ModuleManager.register(new net.developer.chromavisuals.module.hud.BowChargeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.InventoryHudModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HotbarDurabilityModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.NotesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.FriendsHudModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.ScoreboardTweaksModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.DeathRecapModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.WorldAlertsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.HeartbeatModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.WorkInfoModules.RedstoneInfoModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.WorkInfoModules.CropGrowthModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.WorkInfoModules.MiningStatsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.WorkInfoModules.AfkTimerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.AuraModule());

        ModuleManager.register(new net.developer.chromavisuals.module.overview.InventorySearchModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.RaritySlotsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.ChatNotifyModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.TntTimerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.ItemPickupFeedModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.PotionAlertsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.pvp.CombatTimerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.world.ChunkBordersModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.BreakEffectsModule());

        ModuleManager.register(new net.developer.chromavisuals.module.effects.SkyExtrasModules.RainbowModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.SkyExtrasModules.ShootingStarsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.CaveDustModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.NightVisionFixModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.ChatFilterModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.WindowTitleModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.LastServerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.WorkInfoModules.BestToolModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.WorkInfoModules.XpInfoModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.WorkInfoModules.RangefinderModule());

        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.ClimateModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.ArmorStatsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.AttackDamageModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.OreLevelsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.MiningTimeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.ParticleCountModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.FrameTimeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.SlimeChunkModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.HeldTotalModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.FullMoonModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.SleepStatusModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.PlacedBlocksModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.BuildLimitModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.LastHitModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.ServerLagModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPackModules.WorldBorderModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.TooltipPackModules.FuelInfoModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.TooltipPackModules.CompostInfoModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.TooltipPackModules.InventoryTotalModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.TooltipPackModules.StackSizeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.RainRipplesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.ColdBreathModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.WetDripsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.PollenModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.BreathBubblesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.PlaceEffectsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.TorchSparksModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.ElytraTrailModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.BigSplashModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.CritStarsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePackModules.LevelUpEffectModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ScreenFxModules.LensFlareModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ScreenFxModules.SpeedLinesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ScreenFxModules.RainOnScreenModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ScreenFxModules.CinematicBarsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPackModules.SpectrumHudModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPackModules.AnalogClockModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPackModules.HotbarNumbersModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPackModules.DayProgressModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPackModules.ThirdPersonCrosshairModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.ReconnectButtonModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.ChatHistoryModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.SoundFiltersModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.AfkFpsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.SkipFrontViewModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.MuteUnfocusedModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.BorderlessWindowModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.ShareCoordinatesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.TrackToastModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.PlayPauseModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.NextTrackModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPackModules.PreviousTrackModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPack2Modules.WeatherForecastModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPack2Modules.CpuUsageModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPack2Modules.PacketsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPack2Modules.RealDateModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPack2Modules.OdometerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPack2Modules.PhantomTimerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPack2Modules.FoodNeededModule());
        ModuleManager.register(new net.developer.chromavisuals.module.assist.InfoPack2Modules.PlacementFacingModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePack2Modules.LavaEmbersModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePack2Modules.HealHeartsModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePack2Modules.EnchantedSparklesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.effects.ParticlePack2Modules.DesertWindModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ScreenFx2Modules.HurtFlashModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ScreenFx2Modules.LightningFlashModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ScreenFx2Modules.FilmGrainModule());
        ModuleManager.register(new net.developer.chromavisuals.module.visuals.ScreenFx2Modules.ScanlinesModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPack2Modules.PaperDollModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPack2Modules.CustomTextModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPack2Modules.WatermarkModule());
        ModuleManager.register(new net.developer.chromavisuals.module.hud.HudPack2Modules.PingGraphModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.ChatEmojisModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.ChatCalculatorModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.ClearChatModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.DeathScreenshotModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.TabPingModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.VolumeUpModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.VolumeDownModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.MutePcModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.ShareTrackModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.PingAlertModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.QolPack2Modules.NewDayToastModule());
        ModuleManager.register(new net.developer.chromavisuals.module.overview.StreamerModeModule());
        ModuleManager.register(new net.developer.chromavisuals.module.media.MusicPlayerModule());
        ModuleManager.register(new net.developer.chromavisuals.module.qol.NotepadModule());
        // PLAYER
        ModuleManager.register(new InfoModules.SpeedModule());
        ModuleManager.register(new InfoModules.RotationModule());
        ModuleManager.register(new InfoModules.PlayerStateModule());

        // ENTITIES
        ModuleManager.register(new InfoModules.EntityInfoModule());

        // BLOCKS
        ModuleManager.register(new InfoModules.BlockInfoModule());

        // ITEMS
        ModuleManager.register(new InfoModules.HeldItemModule());
        ModuleManager.register(new InfoModules.FreeSlotsModule());

        // EFFECTS
        ModuleManager.register(new FogModule());
        ModuleManager.register(new ScreenVignetteModule());
        ModuleManager.register(new JumpEffectModule());
        ModuleManager.register(new LandingEffectModule());

        // PERFORMANCE
        ModuleManager.register(new InfoModules.FpsModule());
        ModuleManager.register(new InfoModules.PingModule());
        ModuleManager.register(new InfoModules.MemoryModule());
    }

    private static void onClientTick(Minecraft client) {
        net.developer.chromavisuals.friends.SocialClient.tick(client);
        WorldPreview.tick(client);
        net.developer.chromavisuals.client.track.PlaceTracker.tick(client);
        while (openMenuKey.consumeClick()) {
            if (client.player != null && client.screen == null) {
                client.setScreen(new MyModMenuScreen());
            }
        }

        FriendsShortcut.tick(client);

        // Скрытая комбинация клавиш секретного меню и замер скорости Гаста
        net.developer.chromavisuals.module.effects.OptimizationModule.clientTick(client);

        if (client.player == null) {
            KeybindManager.clear();
            if (lastConnection!=null) net.developer.chromavisuals.module.overview.ZoomModule.leaveWorld();
            if (lastConnection!=null) net.developer.chromavisuals.client.gui.StudioPanel.connection(false);
            lastConnection = null;
            return;
        }

        // Новое подключение (вход в мир/на сервер) - сбрасываем время сессии
        Object connection = client.getConnection();
        if (connection != lastConnection) {
            KeybindManager.clear();
            lastConnection = connection;
            net.developer.chromavisuals.client.gui.StudioPanel.connection(true);
            SessionTimeModule.reset();
        }

        net.developer.chromavisuals.module.pvp.CombatTracker.tick(client);
        ModuleManager.tickAll();
        KeybindManager.tick();
        DeathTracker.tick();

        autosaveTicks++;
        if (autosaveTicks >= AUTOSAVE_INTERVAL_TICKS) {
            autosaveTicks = 0;
            saveAll();
        }
    }

    /** Нажата ли клавиша открытия меню (чтобы закрывать меню той же клавишей). */
    public static boolean isMenuKey(net.minecraft.client.input.KeyEvent event) {
        return openMenuKey != null && openMenuKey.matches(event);
    }

    /** Сохраняет всё: глобальные настройки, настройки модулей и waypoint'ы. */
    public static void saveAll() {
        safely("legacy config save", LegacyConfigIO::save);
        safely("module config save", ModuleConfigStore::save);
        safely("waypoints save", WaypointManager::save);
        safely("hud layout save", net.developer.chromavisuals.config.HudLayout::save);
    }

    private static void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            System.err.println("[ChromaVisuals] " + what + " failed: " + e);
        }
    }

    private static void renderHud(GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();

        // Клики считаем каждый кадр - так быстрые клики не пропадают между тиками
        ChromaEngine.frame(client, graphics);
        ClickTracker.poll();

        if (client.player == null || client.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        // Под меню HUD рисует само меню поверх размытого фона (см. MenuScreenBase), иначе его не было бы видно
        if (client.screen instanceof net.developer.chromavisuals.client.gui.MenuScreenBase) {
            return;
        }

        drawHud(graphics, deltaTracker);
    }

    /** true, если открытый экран прячет HUD. Наше меню не прячет: HUD видно вокруг окна и при Alt. */
    public static boolean screenHidesHud(Minecraft mc) {
        return mc.screen != null && !(mc.screen instanceof net.developer.chromavisuals.client.gui.MenuScreenBase);
    }

    /** Рисует весь HUD мода. Вызывается из игры и из меню. */
    public static void drawHud(GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.screen == null) {
            WorldPreview.render(graphics, client);
        }
        if (client.player == null || client.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        HudStyle.beginFrame(client);
        ModuleManager.renderHudAll(graphics, deltaTracker);
        HudEditor.render(graphics, client);
        AssistPanelRenderer.render(graphics, deltaTracker);
    }
}