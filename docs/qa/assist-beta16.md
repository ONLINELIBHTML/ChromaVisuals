# QA: information panels (74 registrations)

Base: `cd131923d8caa492646c46642a42ef34cb3f5edd` (beta.16 preview). All 74 concrete registrations under `module/assist` were matched to the client registration code. Source review also covered `AssistModule`, `AssistPanelRenderer`, `HudPanels` and `DeathTracker`. The shared panel renderer was not changed in this branch.

**PASS — 721 checks**: `python3 scripts/qa/assist_fixture.py` (Python 3 and Java 21+ with the compiler module). Builds the production information-module files against deliberately small API doubles. It runs each registered module's enable/tick/collect/color callbacks across menu, player, block hit, entity hit, negative clock, Nether, disconnect and rejoin, then toggles its real module logic and probes conditional output. All 74 had a visible readout on this JVM. Real elapsed time is used for the AFK and heartbeat warnings.

**Baseline FAIL**: the same entry fixture on the previous production sources reported 14 failures across 720 completed assertions, including an out-of-bounds lunar phase index. After the fix that assertion also runs: 721/721 pass.

**PASS — 38 checks**: `net.developer.chromavisuals.module.assist.AssistChecks`, compiled from production helpers with Java 21 locally; intended to run with the release checks on Java 25. Verifies coordinates, time, durability, unavailable sensors and the state machines, including session replacement before the first tick, duplicate deaths, heartbeat gaps and pause.

**NOT RUN by this suite**: launching Minecraft, driving the actual menu, font/icon layout, screenshots, GPU/FPS performance, real server packet cadence and a live server reconnect. A fixture PASS is not a real-game PASS. Optional settings, every biome/item type and exhaustive vanilla mechanics are not claimed. The actual Fabric/vanilla API build is separate (see the exact commit’s Actions run).

| Panel | Registered class | Source review / fixture | Covered case (besides common lifecycle) |
|---|---|---|---|
| Biome | `BiomeModule` | reviewed / PASS | unknown registry fallback |
| Chunk Coordinates | `ChunkCoordinatesModule` | reviewed / PASS | negative chunk and local coordinates |
| Coordinates | `CoordinatesModule` | reviewed / PASS | no-player guard; formatted XYZ |
| Death Coordinates | `DeathCoordinatesModule` | reviewed / PASS | death frame; no stale coordinates before first tick on new server |
| Dimension | `DimensionModule` | reviewed / PASS | overworld/nether label |
| Direction | `DirectionModule` | reviewed / PASS | cardinal heading from yaw |
| Distance to Death | `DistanceToDeathModule` | reviewed / PASS | same dimension zero and different dimension |
| Clock | `ExtraInfoModules.ClockModule` | reviewed / PASS | non-empty local clock output |
| World Day | `ExtraInfoModules.WorldDayModule` | reviewed / PASS | clock zero and negative time |
| Moon Phase | `ExtraInfoModules.MoonPhaseModule` | reviewed / PASS | negative time cannot index below zero |
| Entity Count | `ExtraInfoModules.EntityCountModule` | reviewed / PASS | empty rendered-entity collection |
| Players Online | `ExtraInfoModules.PlayersOnlineModule` | reviewed / PASS | empty online collection/counter, no connection |
| Server | `ExtraInfoModules.ServerModule` | reviewed / PASS | singleplayer label |
| Fall Distance | `ExtraInfoModules.FallDistanceModule` | reviewed / PASS | falling vs not falling |
| Vertical Speed | `ExtraInfoModules.VerticalSpeedModule` | reviewed / PASS | signed zero velocity |
| Armor Points | `ExtraInfoModules.ArmorPointsModule` | reviewed / PASS | armor attribute display |
| Armor Durability | `ExtraInfoModules.ArmorDurabilityModule` | reviewed / PASS | worn helmet produces 75% and an icon token |
| Potion Effects | `ExtraInfoModules.PotionEffectsModule` | reviewed / PASS | one-second effect and icon token |
| Item Counters | `ExtraInfoModules.ItemCountersModule` | reviewed / PASS | zero/default stacks and selected item counters |
| Nearby Players | `ExtraInfoModules.NearbyPlayersModule` | reviewed / PASS | one visible and one hidden remote player; only one row |
| FPS | `InfoModules.FpsModule` | reviewed / PASS | 60 FPS sample |
| Ping | `InfoModules.PingModule` | reviewed / PASS | missing player info over a connection |
| Memory | `InfoModules.MemoryModule` | reviewed / PASS | non-empty JVM heap sizes in MiB |
| Light Level | `InfoModules.LightLevelModule` | reviewed / PASS | block/sky samples |
| Speed | `InfoModules.SpeedModule` | reviewed / PASS | horizontal velocity display |
| Rotation | `InfoModules.RotationModule` | reviewed / PASS | normalized zero yaw/pitch |
| Player State | `InfoModules.PlayerStateModule` | reviewed / PASS | ground flag |
| Held Item | `InfoModules.HeldItemModule` | reviewed / PASS | empty stack; 2,000,000,000 max durability is 100% |
| Free Slots | `InfoModules.FreeSlotsModule` | reviewed / PASS | 36 empty slots |
| Block Info | `InfoModules.BlockInfoModule` | reviewed / PASS | MISS, entity hit and aimed stone |
| Entity Info | `InfoModules.EntityInfoModule` | reviewed / PASS | block vs aimed living entity; HP 20/20 |
| Weather Forecast | `InfoPack2Modules.WeatherForecastModule` | reviewed / PASS | missing integrated server then fake weather timers |
| CPU Usage | `InfoPack2Modules.CpuUsageModule` | reviewed / PASS | actual host MXBean output; failure values are covered by AssistChecks |
| Packets | `InfoPack2Modules.PacketsModule` | reviewed / PASS | missing connection and network-rate sample |
| Date | `InfoPack2Modules.RealDateModule` | reviewed / PASS | default date format |
| Odometer | `InfoPack2Modules.OdometerModule` | reviewed / PASS | player/world changes and ordinary movement baseline |
| Phantom Timer | `InfoPack2Modules.PhantomTimerModule` | reviewed / PASS | integrated player with zero time since rest = 1:00:00 |
| Food Needed | `InfoPack2Modules.FoodNeededModule` | reviewed / PASS | full hunger and hunger missing six with no food |
| Placement Facing | `InfoPack2Modules.PlacementFacingModule` | reviewed / PASS | block item and aimed face give side and view direction (not universal block prediction) |
| Climate | `InfoPackModules.ClimateModule` | reviewed / PASS | biome base temperature and precipitation |
| Armor Stats | `InfoPackModules.ArmorStatsModule` | reviewed / PASS | local armor/toughness estimate |
| Attack Damage | `InfoPackModules.AttackDamageModule` | reviewed / PASS | local damage/speed attributes |
| Ore Levels | `InfoPackModules.OreLevelsModule` | reviewed / PASS | overworld and nether height bands |
| Mining Time | `InfoPackModules.MiningTimeModule` | reviewed / PASS | one eighth block per tick -> 0.40s |
| Particle Count | `InfoPackModules.ParticleCountModule` | reviewed / PASS | seven alive particles |
| Frame Time | `InfoPackModules.FrameTimeModule` | reviewed / PASS | 17 ms engine sample independent of time between HUD callbacks |
| Slime Chunk | `InfoPackModules.SlimeChunkModule` | reviewed / PASS | no server and integrated server; region visibility only (double RNG is not vanilla parity) |
| Held Item Total | `InfoPackModules.HeldTotalModule` | reviewed / PASS | empty hand vs nonempty stack name/count |
| Full Moon In | `InfoPackModules.FullMoonModule` | reviewed / PASS | negative and positive clock including days to next full moon |
| Sleep Status | `InfoPackModules.SleepStatusModule` | reviewed / PASS | negative and daytime clocks |
| Placed Blocks | `InfoPackModules.PlacedBlocksModule` | reviewed / PASS | one enabled placement event increments counter |
| Build Limit | `InfoPackModules.BuildLimitModule` | reviewed / PASS | 4 blocks inside vs 6 above ceiling |
| Last Hit Damage | `InfoPackModules.LastHitModule` | reviewed / PASS | one observed own hit; 6 HP -> 3 hearts after four ticks |
| Server Lag | `InfoPackModules.ServerLagModule` | reviewed / PASS | missing heartbeat alert after threshold, reconnect/paused checks in AssistChecks |
| World Border | `InfoPackModules.WorldBorderModule` | reviewed / PASS | far suppressed; near = 12 blocks |
| Portal Coords | `MoreInfoModules.PortalCoordsModule` | reviewed / PASS | negative fraction to Nether and return conversion by floor |
| Day/Night Timer | `MoreInfoModules.DayNightTimerModule` | reviewed / PASS | clock normalization and dimension guards |
| Stopwatch | `MoreInfoModules.StopwatchModule` | reviewed / PASS | enable, elapsed time, restart |
| Elytra Info | `MoreInfoModules.ElytraInfoModule` | reviewed / PASS | gliding on/off; no rockets |
| Horse Stats | `MoreInfoModules.HorseStatsModule` | reviewed / PASS | horse under cursor |
| Region Coordinates | `RegionCoordinatesModule` | reviewed / PASS | negative region file coordinate |
| Server TPS | `ServerTpsModule` | reviewed / PASS | no invented TPS without heartbeat; 20->10 tick/s inputs in AssistChecks |
| Session Stats | `SessionStatsModule` | reviewed / PASS | disabled panel still tracks travel; rejoin/player/dimension baselines |
| Session Time | `SessionTimeModule` | reviewed / PASS | wall duration uses monotonic time |
| Distance to Spawn | `SpawnDistanceModule` | reviewed / PASS | same vs different dimension |
| Time of Day | `TimeModule` | reviewed / PASS | clock zero = 06:00 |
| Weather | `WeatherModule` | reviewed / PASS | clear world vs no level |
| Redstone Info | `WorkInfoModules.RedstoneInfoModule` | reviewed / PASS | aimed powered block = 9 |
| Crop Growth | `WorkInfoModules.CropGrowthModule` | reviewed / PASS | aimed fully grown crop |
| Mining Stats | `WorkInfoModules.MiningStatsModule` | reviewed / PASS | empty ore counts + rate; real Fabric event dispatch not exercised |
| AFK Timer | `WorkInfoModules.AfkTimerModule` | reviewed / PASS | idle threshold reached after 15 real seconds and restarts on enable |
| Best Tool | `WorkInfoModules.BestToolModule` | reviewed / PASS | default recommendation for untagged block |
| XP Info | `WorkInfoModules.XpInfoModule` | reviewed / PASS | 6 of 12 points / 50% |
| Rangefinder | `WorkInfoModules.RangefinderModule` | reviewed / PASS | target miss and toggling/cache lifecycle |

### Regressions and reading changes

* A death is stored for its connection and the position/dimension at the actual death tick. No origin/stale point, duplicate notebook record or cross-server distance. Later deaths in one world still work.
* Portal destination block conversion now floors; day, moon, night and sleep use floor-based wrapping. Spawn/death distances never combine coordinates from different dimensions.
* A detached panel no longer measures the time since it was last drawn as a slow frame. The CPU sensor no longer reports an unavailable PC value as 0%, nor samples every HUD draw when the process value is unavailable. TPS is labelled approximate, samples actual time-sync heartbeats, and stays unavailable until sampled. Packet timing is not authoritative server telemetry.
* Session travel resets its measurement baseline on player/dimension replacement; movement and deaths are tracked consistently even while the session panel is hidden. The panel does not reset another feature's combat statistics when first opened.
* Percentage math uses a wide numerator; allocated binary memory quantities are labelled MiB. Elapsed stopwatch/AFK timing uses a monotonic clock. The placement hint describes the clicked side and the player's orientation instead of predicting an incorrect universal placement orientation.
* Out-of-world height labels never print a negative remaining distance, slime readouts are restricted to the Overworld, and short-lived hit/range readings no longer reuse the previous player/world.

Game API doubles live only under `scripts/qa/assist`, outside the mod source and packaged JAR. They do not contain game assets and do not connect to any server.
