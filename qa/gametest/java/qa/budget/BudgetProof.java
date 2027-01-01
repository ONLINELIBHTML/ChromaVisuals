package qa.budget;

import java.lang.reflect.Field;
import java.util.*;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.client.mixin.LevelWeatherAccessor;
import net.developer.chromavisuals.module.effects.*;
import net.developer.chromavisuals.module.effects.ParticlePackModules.*;
import net.developer.chromavisuals.module.effects.ParticlePack2Modules.LavaEmbersModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Disposable integrated flat world. Mixin observers do not replace terrain or admission. */
public final class BudgetProof implements FabricClientGameTest {
    static final boolean FIXED="candidate".equals(System.getenv("SCENARIO"));
    enum Kind { RAIN(80,"height"), POLLEN(30,"block"), LAVA(120,"fluid");
        final int tries; final String primary; Kind(int n,String p){tries=n;primary=p;} }
    static final EnumMap<Kind,Module> mods=new EnumMap<>(Kind.class);
    static final EnumMap<Kind,Float> densities=new EnumMap<>(Kind.class);
    static OptimizationModule opt;
    static BooleanSetting limiter;
    static boolean collecting;
    static String current;
    static int denied;
    static final Map<String,Integer> counts=new TreeMap<>();
    static final List<String> accepted=new ArrayList<>();
    static void insist(boolean b,String why){if(!b)throw new AssertionError(why+"; reads="+counts+" accepted="+accepted.size()+" denied="+denied);}
    static Field field(Class<?> c,String n){try{Field f=c.getDeclaredField(n);f.setAccessible(true);return f;}catch(Exception e){throw new AssertionError(e);}}
    static Object get(Class<?> c,Object o,String n){try{return field(c,n).get(o);}catch(Exception e){throw new AssertionError(e);}}
    static void spent(int val){try{field(OptimizationModule.class,"spawned").setInt(opt,val);}catch(Exception e){throw new AssertionError(e);}}
    static int spent(){return (Integer)get(OptimizationModule.class,opt,"spawned");}
    static int limit(){try{var m=OptimizationModule.class.getDeclaredMethod("particleLimit");m.setAccessible(true);return (Integer)m.invoke(opt);}catch(Exception e){throw new AssertionError(e);}}
    static void weather(ClientLevel l,float rain){try{field(Level.class,"rainLevel").setFloat(l,rain);}catch(Exception e){throw new AssertionError(e);}insist(((LevelWeatherAccessor)l).chromavisuals$rainLevel()==rain,"fixture rain");}
    static NumberSetting density(Kind k){var m=mods.get(k);return (NumberSetting)get(m.getClass(),m,"density");}
    static <T>T mod(Class<T> type){return ModuleManager.all().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();}
    static Random rng(Kind k){return (Random)get(k==Kind.LAVA?ParticlePack2Modules.class:ParticlePackModules.class,null,"RANDOM");}
    public static void read(String type){if(collecting)counts.merge(type,1,Integer::sum);}
    static int n(String type){return counts.getOrDefault(type,0);}
    public static void attempt(ParticleOptions o,double... coords){
        if(!collecting)return;
        String option;
        if(o==ParticleTypes.SPLASH)option="SPLASH";
        else if(o==ParticleTypes.LAVA)option="LAVA";
        else if(o==ParticleTypes.SMALL_FLAME)option="SMALL_FLAME";
        else if(o instanceof DustParticleOptions d){
            var c=d.getColor();option="DUST:"+Float.toHexString(c.x())+","+Float.toHexString(c.y())+","+Float.toHexString(c.z())+","+Float.toHexString(d.getScale());
        }else throw new AssertionError("unexpected option "+o.getClass());
        var s=new StringBuilder(option);
        for(double v:coords)s.append('/').append(Double.toHexString(v));
        current=s.toString();
    }
    public static void admit(boolean ok){
        if(!collecting)return;
        insist(current!=null,"admission outside real spawn");
        if(ok)accepted.add(current);else denied++;current=null;
    }
    static List<String> sample(Kind k,long seed,String label,boolean parity,Runnable tick){
        rng(k).setSeed(seed);counts.clear();accepted.clear();denied=0;current=null;collecting=true;
        try{tick.run();}finally{collecting=false;}
        insist(current==null,"spawn did not reach actual admission");
        System.out.println("CHROMA22_NATIVE_DATA "+k+" "+label+" reads="+counts+" accepted="+accepted.size()+" denied="+denied);
        if(parity)System.out.println("CHROMA22_NATIVE_PARITY "+k+" "+label+" "+String.join(";",accepted));
        return List.copyOf(accepted);
    }
    static BlockPos probe(Kind k,Random r,BlockPos base){
        return switch(k){
            case RAIN -> base.offset(r.nextInt(24)-12,2,r.nextInt(24)-12);
            case POLLEN -> base.offset(r.nextInt(17)-8,r.nextInt(7)-3,r.nextInt(17)-8);
            case LAVA -> base.offset(r.nextInt(25)-12,r.nextInt(13)-6,r.nextInt(25)-12);
        };
    }
    // Used ONLY to place multiple positive fixture locations. Outputs and results are observed from
    // real modules, and not manufactured by this function or by replacing any game read.
    static void consumeForHabitat(Kind k,Random r){
        if(k==Kind.LAVA)r.nextInt(3);
        int nd=k==Kind.RAIN?2:k==Kind.POLLEN?3:5;
        for(int i=0;i<nd;i++)r.nextDouble();
    }
    record Scene(long seed,List<BlockPos> points){}
    static Scene scene(Kind k,BlockPos base){
        for(int seed=0;seed<50000;seed++){
            Random r=new Random(seed);List<BlockPos> points=new ArrayList<>();
            for(int i=0;i<3;i++){points.add(probe(k,r,base));consumeForHabitat(k,r);}
            // First three fixtures above the flat surface, spread out from each other and the player.
            if(points.stream().anyMatch(p->p.getY()<base.getY()||Math.abs(p.getX()-base.getX())+Math.abs(p.getZ()-base.getZ())<3))continue;
            boolean close=false;
            for(int x=0;x<3;x++)for(int y=x+1;y<3;y++)
                if(Math.abs(points.get(x).getX()-points.get(y).getX())+Math.abs(points.get(x).getZ()-points.get(y).getZ())<3)close=true;
            if(!close)return new Scene(seed,List.copyOf(points));
        }
        throw new AssertionError("no deterministic fixture");
    }
    static void put(ClientLevel l,Map<BlockPos,BlockState> originals,BlockPos p,BlockState s){
        originals.putIfAbsent(p,l.getBlockState(p));l.setBlock(p,s,18);
        insist(l.getBlockState(p).is(s.getBlock()),"fixture not applied "+p+" "+s);
    }
    static void fixture(Minecraft mc,Kind k,Scene sc,boolean cappedLava,Runnable body){
        Map<BlockPos,BlockState> old=new LinkedHashMap<>();var l=mc.level;
        try{
            for(var p:sc.points()){
                switch(k){
                    case RAIN -> put(l,old,p,Blocks.WATER.defaultBlockState());
                    case POLLEN -> {put(l,old,p.below(),Blocks.DIRT.defaultBlockState());put(l,old,p,Blocks.DANDELION.defaultBlockState());}
                    case LAVA -> {put(l,old,p,Blocks.LAVA.defaultBlockState());put(l,old,p.above(),(cappedLava?Blocks.STONE:Blocks.AIR).defaultBlockState());}
                }
            }
            body.run();
        }finally{for(var e:old.entrySet())l.setBlock(e.getKey(),e.getValue(),18);}
    }
    static void primary(Kind k,int expected,String why){insist(n(k.primary)==expected,why);}
    static void mainCases(Minecraft mc,Kind k){
        var m=mods.get(k);var s=scene(k,mc.player.blockPosition());long seed=s.seed();
        weather(mc.level,k==Kind.RAIN?1f:0f);
        fixture(mc,k,s,false,()->{
            limiter.set(false);spent(limit());
            List<String> unlimited=sample(k,seed,"limiter-off",true,m::onTick);
            primary(k,k.tries,"unlimited search");insist(unlimited.size()>=3&&denied==0,"positive fixture");
            limiter.set(true);
            for(boolean hide:new boolean[]{false,true}){
                mc.options.hideGui=hide;spent(limit());sample(k,seed,"exhausted F1="+hide,false,m::onTick);
                primary(k,FIXED?0:k.tries,"exhausted terrain");insist(accepted.isEmpty()&&denied==(FIXED?0:unlimited.size()),"exhaustion");
                if(FIXED)insist(counts.isEmpty(),"no auxiliary reads at exhaustion");
            }
            for(int left:new int[]{1,2}){
                spent(limit()-left);var partial=sample(k,seed,"remaining-"+left,true,m::onTick);
                primary(k,FIXED?left:k.tries,"partial terrain");insist(partial.equals(unlimited.subList(0,left))&&spent()==limit(),"same admitted prefix");
                insist(denied==(FIXED?0:unlimited.size()-left),"missing denial or extra admission");
            }
            // A real dispatch through the mod's registered module, all unrelated modules disabled.
            m.setEnabled(true);spent(limit());sample(k,seed,"registered-manager exhausted",false,ModuleManager::tickAll);
            primary(k,FIXED?0:k.tries,"manager path");insist(accepted.isEmpty(),"registered exhaustion");m.setEnabled(false);
        });
        mc.options.hideGui=false;limiter.set(true);spent(limit());
    }
    static void noOutput(Minecraft mc,Kind k,String label,boolean expectSearch,boolean withHabitat,boolean cappedLava){
        limiter.set(true);spent(0);Scene s=scene(k,mc.player.blockPosition());
        Runnable t=()->{sample(k,s.seed(),label,false,mods.get(k)::onTick);primary(k,expectSearch?k.tries:0,"gate search");insist(accepted.isEmpty()&&denied==0,"gate allowed spawn");};
        if(withHabitat)fixture(mc,k,s,cappedLava,t);else t.run();
    }
    static void biome(TestSingleplayerContext w,ClientGameTestContext c,String name){
        w.getServer().runCommand("execute at @p run fillbiome ~-16 -64 ~-16 ~16 -40 ~16 minecraft:"+name);
        c.waitFor(mc->mc.level.getBiome(mc.player.blockPosition()).unwrapKey().orElseThrow().identifier().toString().equals("minecraft:"+name),350);
    }
    @Override public void runTest(ClientGameTestContext c){
        c.waitForScreen(TitleScreen.class);
        try(TestSingleplayerContext w=c.worldBuilder().create()){
            w.getClientLevel().waitForChunksRender();c.waitFor(mc->mc.player!=null&&mc.screen==null,300);
            c.runOnClient(mc->{
                for(var m:ModuleManager.all())if(m.isEnabled())m.setEnabled(false);
                opt=mod(OptimizationModule.class);mods.put(Kind.RAIN,mod(RainRipplesModule.class));
                mods.put(Kind.POLLEN,mod(PollenModule.class));mods.put(Kind.LAVA,mod(LavaEmbersModule.class));
                for(Kind k:Kind.values()){densities.put(k,density(k).get());density(k).set(k==Kind.RAIN?20:10);}
                opt.mode.setIndex(0);opt.setEnabled(true);limiter=(BooleanSetting)get(OptimizationModule.class,opt,"budgetFx");limiter.set(true);
                insist(limit()>=3,"Balanced limit leaves multiple grants even if pressure tier rises");
            });
            w.getServer().runCommand("time set 1000");
            c.waitFor(mc->mc.level.getDefaultClockTime()%24000<12000,100);
            biome(w,c,"plains");
            for(Kind k:Kind.values()){
                c.runOnClient(mc->mainCases(mc,k));c.waitTicks(2);
                c.runOnClient(mc->{
                    insist(spent()==0,"ordinary new client tick did not reset spent quota");
                    weather(mc.level,k==Kind.RAIN?1f:0f);var sc=scene(k,mc.player.blockPosition());
                    fixture(mc,k,sc,false,()->{
                        sample(k,sc.seed(),"natural-next-tick recovery",false,mods.get(k)::onTick);
                        insist(accepted.size()>=3&&spent()==accepted.size(),"full recovery");
                    });
                });
            }
            c.runOnClient(mc->{
                weather(mc.level,0.2f);noOutput(mc,Kind.RAIN,"at rainfall threshold",false,true,false);
                weather(mc.level,1);noOutput(mc,Kind.POLLEN,"raining",false,true,false);
                noOutput(mc,Kind.RAIN,"no water",true,false,false);
                noOutput(mc,Kind.LAVA,"covered lava",true,true,true);
                weather(mc.level,0);noOutput(mc,Kind.POLLEN,"no flowers",true,false,false);
            });
            w.getServer().runCommand("time set 18000");
            c.waitFor(mc->mc.level.getDefaultClockTime()%24000>12000,120);
            c.runOnClient(mc->{weather(mc.level,0);noOutput(mc,Kind.POLLEN,"night",false,true,false);});
            biome(w,c,"desert");
            c.runOnClient(mc->{weather(mc.level,1);noOutput(mc,Kind.RAIN,"desert rainfall over water",true,true,false);insist(n("biome")>0,"precipitation actually read");});
            biome(w,c,"snowy_plains");
            c.runOnClient(mc->{weather(mc.level,1);noOutput(mc,Kind.RAIN,"snowfall over water",true,true,false);insist(n("biome")>0,"snow precipitation actually read");});
            w.getServer().runCommand("execute as @p in minecraft:the_nether run tp @s 0 90 0");
            c.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.level.dimension()==Level.NETHER,400);
            c.runOnClient(mc->{
                weather(mc.level,0);noOutput(mc,Kind.POLLEN,"Nether",false,false,false);
                for(Kind k:Kind.values())density(k).set(densities.get(k));opt.setEnabled(false);
            });
        }
        c.waitForScreen(TitleScreen.class);
        c.runOnClient(mc->{for(Kind k:Kind.values()){sample(k,1L,"title/disconnected",false,mods.get(k)::onTick);insist(counts.isEmpty()&&accepted.isEmpty(),"title touch");}});
        System.out.println("CHROMA22_NATIVE_PASS "+System.getenv("SCENARIO"));
    }
}
