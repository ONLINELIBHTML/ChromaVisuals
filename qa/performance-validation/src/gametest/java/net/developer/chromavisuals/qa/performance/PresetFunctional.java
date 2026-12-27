package net.developer.chromavisuals.qa.performance;

import java.lang.reflect.*;
import java.util.*;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.module.qol.QolPackModules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.OptionInstance;

/** Actual module + game options, synthetic reported FPS and time solely for deterministic policy coverage. */
public final class PresetFunctional {
    private static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private static Object field(Object o,String name){
        try{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void write(Object o,String name,long value){
        try{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.setLong(o,value);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static int detail(OptimizationModule m){return (Integer)field(field(m,"controller"),"detail");}
    private static int pressure(OptimizationModule m){return (Integer)field(field(m,"pressure"),"level");}
    @SuppressWarnings("unchecked")
    private static Map<String,Object> snapshot(Options o){
        try{
            var f=OptimizationModule.class.getDeclaredMethod("options",Options.class);f.setAccessible(true);
            var opts=(Map<String,OptionInstance<?>>)f.invoke(null,o);
            Map<String,Object> values=new LinkedHashMap<>();opts.forEach((k,v)->values.put(k,v.get()));return values;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void restored(Map<String,Object> expected,Options o){
        var actual=snapshot(o);
        for(var e:expected.entrySet())require(Objects.equals(e.getValue(),actual.get(e.getKey())),"option not restored: "+e.getKey());
    }
    private static void steps(OptimizationModule m,Minecraft mc,long[] now,int fps,int n){
        PerfInputs.FPS=fps;
        try{
            var f=OptimizationModule.class.getDeclaredMethod("samplePerformance",Minecraft.class,long.class);f.setAccessible(true);
            for(int i=0;i<n;i++){now[0]+=1_000_000_000L;f.invoke(m,mc,now[0]);}
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static int particleAllowance(Minecraft mc){
        OptimizationModule.clientTick(mc);
        int n=0;
        while(n<1000 && OptimizationModule.allowModParticle())n++;
        return n;
    }
    private static double heapLoad(){
        var r=Runtime.getRuntime();return (double)(r.totalMemory()-r.freeMemory())/r.maxMemory();
    }

    public static void check(Minecraft mc){
        OptimizationModule m=OptimizationModule.INSTANCE;
        require(m!=null,"Optimization absent");
        require(mc.isWindowActive() && mc.screen==null && !mc.isPaused(),"test must be foreground");
        m.setEnabled(false);
        ModConfig.battery=false;
        mc.options.renderDistance().set(16);
        mc.options.simulationDistance().set(12);
        mc.options.framerateLimit().set(30);
        m.blockEntityDistance.set(160);
        m.targetFps.set(60);
        m.minRender.set(4);
        int[] chunks={12,8,5,12,3,4},sim={8,6,5,6,5,5},blocks={96,48,32,64,16,32};
        int[] tier={2,1,0,1,0,0},particles={64,32,12,24,4,16};
        Map<String,Object> original=snapshot(mc.options);
        PerfInputs.FPS=30;
        try {
            for(int i=0;i<6;i++){
                m.mode.setIndex(i);m.setEnabled(true);m.onTick();
                require((Boolean)field(m,"applied"),"profile failed "+m.mode.get());
                require(mc.options.renderDistance().get()==chunks[i],"render cap "+m.mode.get()+" actual="+mc.options.renderDistance().get());
                require(mc.options.simulationDistance().get()==sim[i],"simulation cap "+m.mode.get()+" actual="+mc.options.simulationDistance().get());
                require(OptimizationModule.blockEntityLimitSqr()==(double)blocks[i]*blocks[i],"block-entity cap "+m.mode.get());
                require(OptimizationModule.neonDetail(2)==tier[i],"initial detail "+m.mode.get());
                require(OptimizationModule.skipHeavyPasses()==(i==2||i==4||i==5),"heavy effect cap "+m.mode.get());
                require(particleAllowance(mc)==particles[i],"particle budget "+m.mode.get());
                System.out.println("CV_PROFILE "+m.mode.get()+" render="+chunks[i]+" simulation="+sim[i]+" detail="+tier[i]+" particles="+particles[i]);
                m.setEnabled(false);restored(original,mc.options);
            }
            mc.options.renderDistance().set(3);
            m.mode.setIndex(0);m.setEnabled(true);m.onTick();
            require(mc.options.renderDistance().get()==3,"profile increased an originally lower user setting");
            m.setEnabled(false);
            require(mc.options.renderDistance().get()==3,"lower original setting lost");
            mc.options.renderDistance().set(16);
            restored(original,mc.options);
            System.out.println("CV_PRESETS_PASS profiles=6 restoration=exact noRaise=ok");

            m.mode.setIndex(3);m.setEnabled(true);m.onTick();
            long[] now={System.nanoTime()+2_000_000_000L};
            steps(m,mc,now,30,12);
            require((Integer)field(m,"sampledTarget")==30 && detail(m)==2 && mc.options.renderDistance().get()==12,
                    "intentional FPS cap incorrectly reduced quality");
            steps(m,mc,now,10,2);
            require(detail(m)==1 && mc.options.renderDistance().get()==12,"adaptive must lower visual detail before chunks");
            steps(m,mc,now,10,130);
            require(detail(m)==0 && pressure(m)==2 && mc.options.renderDistance().get()==4,"sustained overload didn't hit bounds");
            require(OptimizationModule.neonDetail(2)==0 && particleAllowance(mc)==3,"critical FX budget");
            System.out.println("CV_ADAPTIVE_LOW target=30 syntheticFps=10 render=4 detail=0 pressure=2 particles=3");

            // A menu and AFK limitation must not recover or reduce adaptive quality.
            mc.setScreen(new MyModMenuScreen());
            steps(m,mc,now,60,20);
            require(mc.options.renderDistance().get()==4 && detail(m)==0 && !(Boolean)field(m,"sampling"),"menu samples polluted controller");
            mc.setScreen(null);
            var afk=ModuleManager.all().stream().filter(x->x.name().equals("AFK FPS Limit")).findFirst().orElseThrow();
            afk.setEnabled(true);write(afk,"lastActive",System.currentTimeMillis()-700_000L);
            require(QolPackModules.AfkFpsModule.limit()>0,"AFK fixture didn't activate");
            steps(m,mc,now,60,20);
            require(mc.options.renderDistance().get()==4 && detail(m)==0 && !(Boolean)field(m,"sampling"),"AFK samples polluted controller");
            afk.setEnabled(false);

            // Keep the target 30 but allow true headroom. Inject a stable 50 as a
            // synthetic report; actual frame benchmark later restores the real getter.
            m.targetFps.set(30);
            mc.options.framerateLimit().set(120);
            if(heapLoad()>=0.70)System.gc();
            double heap=heapLoad();
            require(heap<0.78,"QA heap too pressured for a deterministic recovery test: "+heap);
            steps(m,mc,now,50,165);
            require(mc.options.renderDistance().get()==12 && detail(m)==2,"sustained headroom didn't restore render/detail");
            require(pressure(m)==0 && particleAllowance(mc)==48,"sustained headroom didn't restore FX budget");
            System.out.println("CV_ADAPTIVE_RECOVER target=30 syntheticFps=50 render=12 detail=2 pressure=0 particles=48 observedHeapFraction="+heap);

            ModConfig.battery=true;
            m.targetFps.set(120);
            steps(m,mc,now,30,12);
            require((Integer)field(m,"sampledTarget")==30 && detail(m)==2 && mc.options.renderDistance().get()==12,
                    "battery cap mistaken for overload");
            ModConfig.battery=false;
            m.setEnabled(false);restored(original,mc.options);
            System.out.println("CV_ADAPTIVE_PASS menu=ok afk=ok cap=ok battery=ok recovery=ok");
        }finally{
            PerfInputs.FPS=-1;
            ModConfig.battery=false;
            m.setEnabled(false);
            if(mc.screen instanceof MyModMenuScreen)mc.setScreen(null);
        }
        require(PerfInputs.FPS==-1,"fake FPS leaked into benchmark");
    }
}
