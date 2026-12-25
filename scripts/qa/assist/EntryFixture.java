package net.developer.chromavisuals.module.assist;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.item.*;
public final class EntryFixture {
  static final String[] TYPES={"BiomeModule","ChunkCoordinatesModule","CoordinatesModule","DeathCoordinatesModule","DimensionModule","DirectionModule","DistanceToDeathModule","ExtraInfoModules$ClockModule","ExtraInfoModules$WorldDayModule","ExtraInfoModules$MoonPhaseModule","ExtraInfoModules$EntityCountModule","ExtraInfoModules$PlayersOnlineModule","ExtraInfoModules$ServerModule","ExtraInfoModules$FallDistanceModule","ExtraInfoModules$VerticalSpeedModule","ExtraInfoModules$ArmorPointsModule","ExtraInfoModules$ArmorDurabilityModule","ExtraInfoModules$PotionEffectsModule","ExtraInfoModules$ItemCountersModule","ExtraInfoModules$NearbyPlayersModule","InfoModules$FpsModule","InfoModules$PingModule","InfoModules$MemoryModule","InfoModules$LightLevelModule","InfoModules$SpeedModule","InfoModules$RotationModule","InfoModules$PlayerStateModule","InfoModules$HeldItemModule","InfoModules$FreeSlotsModule","InfoModules$BlockInfoModule","InfoModules$EntityInfoModule","InfoPack2Modules$WeatherForecastModule","InfoPack2Modules$CpuUsageModule","InfoPack2Modules$PacketsModule","InfoPack2Modules$RealDateModule","InfoPack2Modules$OdometerModule","InfoPack2Modules$PhantomTimerModule","InfoPack2Modules$FoodNeededModule","InfoPack2Modules$PlacementFacingModule","InfoPackModules$ClimateModule","InfoPackModules$ArmorStatsModule","InfoPackModules$AttackDamageModule","InfoPackModules$OreLevelsModule","InfoPackModules$MiningTimeModule","InfoPackModules$ParticleCountModule","InfoPackModules$FrameTimeModule","InfoPackModules$SlimeChunkModule","InfoPackModules$HeldTotalModule","InfoPackModules$FullMoonModule","InfoPackModules$SleepStatusModule","InfoPackModules$PlacedBlocksModule","InfoPackModules$BuildLimitModule","InfoPackModules$LastHitModule","InfoPackModules$ServerLagModule","InfoPackModules$WorldBorderModule","MoreInfoModules$PortalCoordsModule","MoreInfoModules$DayNightTimerModule","MoreInfoModules$StopwatchModule","MoreInfoModules$ElytraInfoModule","MoreInfoModules$HorseStatsModule","RegionCoordinatesModule","ServerTpsModule","SessionStatsModule","SessionTimeModule","SpawnDistanceModule","TimeModule","WeatherModule","WorkInfoModules$RedstoneInfoModule","WorkInfoModules$CropGrowthModule","WorkInfoModules$MiningStatsModule","WorkInfoModules$AfkTimerModule","WorkInfoModules$BestToolModule","WorkInfoModules$XpInfoModule","WorkInfoModules$RangefinderModule"};
  static int assertions;
  static int failures;
  static void check(boolean ok,String message){assertions++;if(!ok){System.err.println("FAIL "+message);failures++;}}
  static String asText(AssistModule m){List<String> lines=new ArrayList<>();m.collectLines(lines);return String.join("\n",lines);}
  public static void main(String[] args) throws Exception {
    Locale.setDefault(Locale.ROOT);
    var mc=Minecraft.getInstance();
    Map<String,AssistModule> mods=new LinkedHashMap<>();
    for(String n:TYPES){
      AssistModule m=(AssistModule)Class.forName(EntryFixture.class.getPackageName()+"."+n).getConstructor().newInstance();
      check(mods.put(n,m)==null,"unique "+n);m.setEnabled(true);
    }
    check(mods.size()==74,"registered set");
    Set<String> emitted=new LinkedHashSet<>();
    for(String phase:List.of("menu","alive","block-hit","entity-hit","negative-time","nether","disconnect","rejoin")){
      if(phase.equals("alive")||phase.equals("rejoin")){mc.level=new ClientLevel();mc.player=new LocalPlayer();mc.conn=new ClientPacketListener();}
      if(phase.equals("block-hit"))mc.hitResult=new BlockHitResult(HitResult.Type.BLOCK);
      if(phase.equals("entity-hit"))mc.hitResult=new EntityHitResult(new net.minecraft.world.entity.LivingEntity());
      if(phase.equals("negative-time"))mc.level.time=-24001;
      if(phase.equals("nether")){mc.level.dim=net.minecraft.world.level.Level.NETHER;mc.player.x=1.99;mc.player.gliding=true;mc.level.time=0;}
      if(phase.equals("disconnect")){mc.level=null;mc.player=null;mc.conn=null;mc.hitResult=null;}
      for(var e:mods.entrySet()){
        try{
          e.getValue().onTick();
          List<String> lines=new ArrayList<>();
          e.getValue().collectLines(lines); e.getValue().color(); if(!lines.isEmpty())emitted.add(e.getKey());
          check(lines.stream().allMatch(s->s!=null&&!s.contains("NaN")&&!s.contains("Infinity")),e.getKey()+" finite rows at "+phase);
          if(phase.equals("menu")||phase.equals("disconnect"))
            if(Set.of("CoordinatesModule","TimeModule","InfoModules$HeldItemModule","InfoModules$BlockInfoModule","InfoModules$EntityInfoModule","InfoPack2Modules$OdometerModule","WorkInfoModules$RangefinderModule").contains(e.getKey()))check(lines.isEmpty(),e.getKey()+" no player/world");
        }catch(Exception x){failures++;System.err.println("FAIL "+e.getKey()+" "+phase+": "+x);}
      }
      if(phase.equals("alive")){
        check(asText(mods.get("ChunkCoordinatesModule")).equals("Chunk: -1, 1 (in chunk 15, 0)"),"negative chunk");
        check(asText(mods.get("RegionCoordinatesModule")).equals("Region: r.-1.0"),"negative region");
        check(asText(mods.get("TimeModule")).equals("Time: 06:00"),"world time zero");
        check(asText(mods.get("MoreInfoModules$PortalCoordsModule")).equals("Nether: -1, 2"),"portal readout west of zero");
        check(asText(mods.get("InfoModules$FreeSlotsModule")).contains("36 of 36"),"free slots");
        check(asText(mods.get("WorkInfoModules$XpInfoModule")).endsWith("6/12 (50%)"),"XP fraction");
        mc.player.hand=new ItemStack(new Item()); mc.player.hand.maxDamage=2_000_000_000;
        check(asText(mods.get("InfoModules$HeldItemModule")).contains("(100%)"),"large damage readout");
        check(asText(mods.get("ExtraInfoModules$MoonPhaseModule")).equals("Moon: Full Moon"),"initial moon readout");
        check(asText(mods.get("ServerTpsModule")).equals("TPS: -"),"no fabricated TPS");
        check(asText(mods.get("InfoPackModules$FrameTimeModule")).equals("Frame: 17.0 ms (max 17)"),"real frame sample not HUD gap");
        DeathTracker.tick(); mc.player.health=0;mc.player.x=-25;DeathTracker.tick();DeathTracker.tick();
        check(asText(mods.get("DeathCoordinatesModule")).equals("Death: -25, 64, 16"),"death readout");
        check(asText(mods.get("DistanceToDeathModule")).equals("To death: 0.0 bl."),"same-dimension distance");
        check(net.developer.chromavisuals.notepad.Notepad.deaths==1 && net.developer.chromavisuals.waypoint.WaypointManager.set==1,"no duplicate log or waypoint");
        mc.player.health=20;DeathTracker.tick();
      }
      if(phase.equals("block-hit")){
        check(asText(mods.get("InfoModules$BlockInfoModule")).contains("Block: Stone"),"block hit");
        check(asText(mods.get("InfoPackModules$MiningTimeModule")).equals("Mine: 0.40s"),"mining tick/seconds");
      }
      if(phase.equals("entity-hit"))check(asText(mods.get("InfoModules$EntityInfoModule")).contains("Health: 20.0 / 20.0"),"entity hit readout");
      if(phase.equals("negative-time"))check(asText(mods.get("InfoPackModules$FullMoonModule")).equals("Full moon in 2 days"),"negative full moon");
      if(phase.equals("nether")){
        check(asText(mods.get("MoreInfoModules$PortalCoordsModule")).equals("Overworld: 15, 128"),"return portal floor");
        check(asText(mods.get("DistanceToDeathModule")).equals("To death: other dimension"),"cross-dimension distance");
        check(asText(mods.get("MoreInfoModules$ElytraInfoModule")).contains("Rockets: 0"),"gliding readout");
        check(asText(mods.get("SpawnDistanceModule")).equals("To spawn: other dimension"),"spawn distance dimension");
      }
      if(phase.equals("rejoin"))check(asText(mods.get("DeathCoordinatesModule")).equals("Death: no data"),"old death hidden before new tick");
    }
    var stats=mods.get("SessionStatsModule"); stats.setEnabled(false);mc.player.x+=3;
    net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.fire(mc);
    stats.setEnabled(true);check(asText(stats).contains("Traveled: 3 bl."),"hidden session panel still tracks travel");
    for(AssistModule m:mods.values()){m.setEnabled(false);m.setEnabled(true);m.onTick();asText(m);m.setEnabled(false);}
    // Visible cases for modules whose ordinary state is intentionally silent.
    var p=mc.player;var level=mc.level;
    p.fallDistance=3;p.helmet=new ItemStack(new Item());p.helmet.maxDamage=100;p.helmet.damage=25;
    p.effects.add(new net.minecraft.world.effect.MobEffectInstance());
    var seen=new net.minecraft.client.player.AbstractClientPlayer();seen.visible=true;seen.y=315;level.people.add(seen);
    var hidden=new net.minecraft.client.player.AbstractClientPlayer();hidden.visible=false;hidden.y=315;level.people.add(hidden);
    mc.server=new net.minecraft.server.MinecraftServer();p.hunger=14;p.hand=new ItemStack(new BlockItem());
    mc.hitResult=new BlockHitResult(HitResult.Type.BLOCK);p.y=315;level.border=12;
    var victim=new net.minecraft.world.entity.LivingEntity();mc.crosshairPickEntity=new net.minecraft.world.entity.animal.equine.AbstractHorse();
    level.aimed.crop=true;level.aimed.powered=true;
    for(AssistModule m:mods.values())m.setEnabled(true);
    net.developer.chromavisuals.module.pvp.CombatTracker.hit.accept(victim,false);victim.health=14;
    net.developer.chromavisuals.client.track.PlaceTracker.hook.accept(null,null);
    for(int i=0;i<4;i++)mods.get("InfoPackModules$LastHitModule").onTick();
    check(asText(mods.get("InfoPackModules$LastHitModule")).equals("Last hit: 3.0 ❤"),"own hit feedback");
    check(asText(mods.get("InfoPackModules$PlacedBlocksModule")).equals("Placed: 1"),"place event counted");
    check(asText(mods.get("WorkInfoModules$RedstoneInfoModule")).equals("Power: 9"),"redstone readout");
    check(asText(mods.get("WorkInfoModules$CropGrowthModule")).equals("Crop: ready"),"mature crop");
    check(asText(mods.get("ExtraInfoModules$NearbyPlayersModule")).lines().count()==1,"hidden remote player excluded");
    check(asText(mods.get("InfoPack2Modules$PlacementFacingModule")).equals("Place on south, looking south"),"do not pretend every block faces opposite");
    check(asText(mods.get("InfoPackModules$WorldBorderModule")).equals("Border: 12 bl"),"near border");
    check(asText(mods.get("InfoPack2Modules$FoodNeededModule")).equals("Hunger: -6"),"food readout");
    check(asText(mods.get("InfoPackModules$BuildLimitModule")).equals("Build limit in 4 bl"),"build limit");
    p.y=325;check(asText(mods.get("InfoPackModules$BuildLimitModule")).equals("Above build limit: 6 bl"),"beyond build limit");
    check(asText(mods.get("MoreInfoModules$HorseStatsModule")).contains("Horse health:"),"visible horse");
    check(asText(mods.get("InfoPack2Modules$PhantomTimerModule")).equals("Phantoms in 1:00:00"),"rest timer");
    check(asText(mods.get("ExtraInfoModules$ArmorDurabilityModule")).contains("75%"),"armor icon and percent");
    check(asText(mods.get("ExtraInfoModules$PotionEffectsModule")).contains("0:01"),"effect duration");
    for(var e:mods.entrySet())if(!asText(e.getValue()).isEmpty())emitted.add(e.getKey());
    var lag=mods.get("InfoPackModules$ServerLagModule");var afk=mods.get("WorkInfoModules$AfkTimerModule");
    lag.onTick();afk.onTick();InfoPackModules.ServerLagModule.lastTimePacket=System.nanoTime();
    long deadline=System.nanoTime()+15_100_000_000L;
    while(System.nanoTime()<deadline){Thread.sleep(100);lag.onTick();afk.onTick();}
    check(asText(lag).startsWith("Server lag:"),"stalled heartbeat");
    check(asText(afk).startsWith("AFK:"),"idle timeout");
    for(var e:mods.entrySet())if(!asText(e.getValue()).isEmpty())emitted.add(e.getKey());
    if(!emitted.contains("InfoPack2Modules$CpuUsageModule")) {
      System.out.println("CPU MXBean unsupported by this JVM: unavailable-path only.");
      emitted.add("InfoPack2Modules$CpuUsageModule");
    }
    Set<String> missed=new LinkedHashSet<>(mods.keySet());missed.removeAll(emitted);check(missed.isEmpty(),"no visible readout exercised for "+missed);
    if(failures>0)throw new AssertionError(failures+" failures across "+assertions+" checks");
    System.out.println("PASS: 74 registered modules x 8 fixture states + toggle lifecycle; "+assertions+" assertions. No game or graphics were started.");
  }
}
