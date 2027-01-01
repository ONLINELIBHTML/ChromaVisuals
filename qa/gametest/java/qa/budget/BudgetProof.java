package qa.budget;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Random;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.module.effects.NatureAmbienceModules.FallingLeavesModule;
import net.developer.chromavisuals.module.effects.NatureAmbienceModules.FirefliesModule;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Counters observe real production reads/admissions. Never alters the result of an injected call. */
public final class BudgetProof implements FabricClientGameTest {
    private static final boolean FIXED="candidate".equals(System.getenv("SCENARIO"));
    private static boolean collecting, awaitingManager, inManager;
    private static volatile boolean managerDone;
    private static int reads, accepted, rejected;
    private static boolean originalOptEnabled, originalBudget, originalHide, originalNight, originalLeaves, originalFly;
    private static int originalMode, originalStyle, originalSpent;
    private static float originalDensity;
    private static OptimizationModule opt;
    private static FallingLeavesModule leaves;
    private static FirefliesModule fly;
    private static BooleanSetting limiter,night;
    private static NumberSetting density;
    private static ModeSetting style;
    private static final long LEAF_SEED=343137L;
    private static final StackWalker WALK=StackWalker.getInstance();

    public static void terrain(){if(collecting)reads++;}
    public static void admit(boolean ok){if(collecting){if(ok)accepted++;else rejected++;}}
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what+"; reads="+reads+" accepted="+accepted+" rejected="+rejected);}
    static void start(){reads=accepted=rejected=0;collecting=true;}
    static void finish(String label){collecting=false;System.out.println("CHROMA21_NATIVE_DATA "+label+" reads="+reads+" accepted="+accepted+" denied="+rejected);}
    static Field field(Class<?> c,String n){
        try{Field f=c.getDeclaredField(n);f.setAccessible(true);return f;}
        catch(Exception e){throw new AssertionError(e);}
    }
    static <T>T get(Object o,String key,Class<T> t){
        try{return t.cast(field(o.getClass(),key).get(o));}catch(Exception e){throw new AssertionError(e);}
    }
    static void spent(int value){try{field(opt.getClass(),"spawned").setInt(opt,value);}catch(Exception e){throw new AssertionError(e);}}
    static int limit(){
        try{Method m=opt.getClass().getDeclaredMethod("particleLimit");m.setAccessible(true);return (Integer)m.invoke(opt);}
        catch(Exception e){throw new AssertionError(e);}
    }
    static List<?> pool(){return get(fly,"motes",List.class);}
    static void seed(Object module,long seed){get(module,"random",Random.class).setSeed(seed);}
    static <T>T module(Class<T> type){
        return ModuleManager.all().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }
    // Genuine next regular END_CLIENT_TICK -> ModuleManager.tickAll -> FallingLeaves.onTick.
    // Simulate only prior consumers taking the remainder. Reset occurs before tickAll otherwise.
    public static void beginManagerSample(){
        if(!awaitingManager || !WALK.walk(stack->stack.anyMatch(s->s.getClassName().equals(ModuleManager.class.getName())&&s.getMethodName().equals("tickAll"))))return;
        awaitingManager=false;inManager=true;seed(leaves,LEAF_SEED);spent(limit());start();
    }
    public static void endManagerSample(){
        if(!inManager)return;
        inManager=false;finish("real-END_CLIENT_TICK exhausted leaves");
        check(FIXED?reads==0:reads>=20,"real registered leaf behavior under full quota");
        check(accepted==0,"exhausted real tick accepted a particle");managerDone=true;
    }

    static void terrainPair(Minecraft mc,BlockPos pos,BlockState here,BlockState below,Runnable test){
        var l=mc.level; BlockState origHere=l.getBlockState(pos),origBelow=l.getBlockState(pos.below());
        try{
            l.setBlock(pos.below(),below,18);l.setBlock(pos,here,18);
            check(l.getBlockState(pos).is(here.getBlock())&&l.getBlockState(pos.below()).is(below.getBlock()),"real fixture blocks");
            test.run();
        }finally{l.setBlock(pos,origHere,18);l.setBlock(pos.below(),origBelow,18);}
    }
    static void leafCases(Minecraft mc){
        Random rng=new Random(LEAF_SEED);int dx=rng.nextInt(21)-10,dz=rng.nextInt(21)-10,dy=rng.nextInt(14)-2;
        BlockPos pos=mc.player.blockPosition().offset(dx,dy,dz);
        terrainPair(mc,pos,Blocks.CHERRY_LEAVES.defaultBlockState(),Blocks.AIR.defaultBlockState(),()->{
            for(boolean f1:new boolean[]{false,true}){
                mc.options.hideGui=f1;seed(leaves,LEAF_SEED);spent(limit());start();leaves.onTick();finish("leaves exhausted F1="+f1);
                check(FIXED?reads==0:reads>=20,"leaf scans");check(accepted==0,"budget overflow");
            }
            seed(leaves,LEAF_SEED);spent(limit()-1);start();leaves.onTick();finish("leaf one-slot first valid cherry");
            check(accepted==1 && get(opt,"spawned",Integer.class)==limit(),"last leaf grant");
            check(FIXED?reads==2:reads>2,"stop after last cherry spawn");
            limiter.set(false);seed(leaves,LEAF_SEED);spent(limit());start();leaves.onTick();finish("leaf limiter OFF same fixture");
            check(reads>=20 && accepted>=1&&rejected==0,"unlimited gate");limiter.set(true);
        });
    }
    static void flyCases(Minecraft mc){
        int tier=NeonStudioModule.detailLevel(), radius=8+2*tier;
        long s=0;int dx,dz,dy;
        for(;;s++){
            Random rng=new Random(s);dx=rng.nextInt(2*radius+1)-radius;dz=rng.nextInt(2*radius+1)-radius;
            if(dx*dx+dz*dz<=radius*radius && dx*dx+dz*dz>=9){dy=rng.nextInt(7)-3;break;}
        }
        final long fs=s;BlockPos pos=mc.player.blockPosition().offset(dx,dy,dz);
        terrainPair(mc,pos,Blocks.AIR.defaultBlockState(),Blocks.GRASS_BLOCK.defaultBlockState(),()->{
            for(int sty:new int[]{0,1}){
                style.setIndex(sty);
                for(boolean f1:new boolean[]{false,true}){
                    mc.options.hideGui=f1;seed(fly,fs);spent(limit());start();fly.onTick();finish("firefly style="+sty+" exhausted F1="+f1);
                    check(FIXED?reads==0:reads>=2,"firefly denied reads");check(accepted==0&&pool().isEmpty(),"no denied motes");
                }
                mc.options.hideGui=true;seed(fly,fs);spent(limit()-1);start();fly.onTick();finish("firefly style="+sty+" one-slot in F1");
                check(accepted==1 && get(opt,"spawned",Integer.class)==limit(),"one-slot F1 grant");
                check(FIXED?reads==2:reads>=2,"visible warm-state terrain lookup");
                if(sty==0){check(pool().isEmpty(),"vanilla emitted as custom luminous");continue;}
                check(pool().size()==1,"Luminous denied F1 warm spawn");
                Object mote=pool().get(0);int age=get(mote,"age",Integer.class),life=get(mote,"life",Integer.class);
                mc.options.hideGui=false;seed(fly,fs);spent(limit());start();fly.onTick();finish("reshown existing luminous");
                check(pool().size()==1 && pool().get(0)==mote && get(mote,"age",Integer.class)==age+1,"existing warm mote not retained and aged");
                check(FIXED?reads==0:reads>=2,"check performed before aging / probes");
                mc.options.hideGui=true;
                for(int i=age+1;i<life;i++){spent(limit());fly.onTick();}
                check(pool().isEmpty(),"expired hidden mote not cleaned");
                System.out.println("CHROMA21_NATIVE_DATA admitted luminous age="+age+" life="+life+" kept-on-reshow=1 expired-at-life=true");
            }
        });
    }
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            world.getClientLevel().waitForChunksRender();ctx.waitFor(mc->mc.player!=null&&mc.screen==null,300);
            ctx.runOnClient(mc->{
                opt=module(OptimizationModule.class);leaves=module(FallingLeavesModule.class);fly=module(FirefliesModule.class);
                limiter=get(opt,"budgetFx",BooleanSetting.class);night=get(fly,"nightOnly",BooleanSetting.class);
                style=get(fly,"style",ModeSetting.class);density=get(leaves,"density",NumberSetting.class);
                originalOptEnabled=opt.isEnabled();originalBudget=limiter.get();originalMode=opt.mode.index();
                originalNight=night.get();originalStyle=style.index();originalDensity=density.get();originalHide=mc.options.hideGui;
                originalLeaves=leaves.isEnabled();originalFly=fly.isEnabled();originalSpent=get(opt,"spawned",Integer.class);
                opt.mode.setIndex(4);limiter.set(true);opt.setEnabled(true);night.set(false);density.set(20);
                check(NeonStudioModule.detailLevel()==0,"Potato low-detail fixture");
                fly.setEnabled(true);leafCases(mc);flyCases(mc);fly.setEnabled(false);
                mc.options.hideGui=false;leaves.setEnabled(true);awaitingManager=true;
            });
            ctx.waitFor(mc->managerDone,120);
            ctx.runOnClient(mc->{
                collecting=false;leaves.setEnabled(originalLeaves);fly.setEnabled(originalFly);
                style.setIndex(originalStyle);night.set(originalNight);density.set(originalDensity);
                opt.setEnabled(originalOptEnabled);limiter.set(originalBudget);opt.mode.setIndex(originalMode);spent(originalSpent);
                mc.options.hideGui=originalHide;
            });
        }
        ctx.waitForScreen(TitleScreen.class);
        System.out.println("CHROMA21_NATIVE_PASS "+System.getenv("SCENARIO"));
    }
}
