package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.LightMesh;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.phys.Vec3;

public final class MotionArtModule extends Module {
    private final BooleanSetting prints = register(new BooleanSetting("Footprints","Leave glowing steps on the ground",true));
    private final BooleanSetting slash = register(new BooleanSetting("Sword Trails","Draw a fading arc during sword swings",true));
    private final ModeSetting pet = register(new ModeSetting("Companion","A small light near your shoulder",new String[]{"Off","Butterfly","Wisp"},1));
    private final ModeSetting season = register(new ModeSetting("Season","Seasonal particles near you",new String[]{"Off","Spring","Summer","Autumn","Winter"},0));
    private final BooleanSetting motes = register(new BooleanSetting("Sun Dust","Slow dust in daylight",false));
    private record Step(Vec3 position,float yaw,int born) {}
    private final Step[] steps = new Step[20];
    private int next,scene;
    private Vec3 last,follow,prior;

    public MotionArtModule() {
        super("Motion Art","Footprints, sword trails and a floating companion",Category.EFFECTS,false);
        WorldDraw.add(this::draw);
    }

    @Override
    protected void onDisable() {
        java.util.Arrays.fill(steps,null);
        last=follow=prior=null;
    }

    @Override
    public void onTick() {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null || mc.level==null) return;
        int id=System.identityHashCode(mc.level);
        if (id!=scene || p.isSpectator() || p.isInvisible()) {
            onDisable();
            scene=id;
            if (p.isSpectator() || p.isInvisible()) return;
        }
        float a=(float)Math.toRadians(p.getYRot());
        double cs=Math.cos(a), sn=Math.sin(a);
        Vec3 pos=p.position();
        if (!prints.get() || !p.onGround() || p.isPassenger() || p.isInWater()) last=null;
        else if (last==null || pos.distanceToSqr(last)>9) last=pos;
        else if (pos.distanceToSqr(last)>0.38) {
            double side=next%2==0?0.13:-0.13;
            steps[next]=new Step(pos.add(cs*side,0.018,sn*side),a,p.tickCount);
            next=(next+1)%steps.length;
            last=pos;
        }
        if (pet.index()!=0) {
            Vec3 goal=pos.add(cs*0.69+sn*0.44,p.getBbHeight()*0.91,sn*0.69-cs*0.44);
            if (follow==null || follow.distanceToSqr(goal)>16) follow=goal;
            prior=follow;
            follow=follow.lerp(goal,0.26);
        }
        if (p.tickCount% (NeonStudioModule.detailLevel()==0 ? 5 : 2)!=0 || mc.options.hideGui) return;
        var random=java.util.concurrent.ThreadLocalRandom.current();
        double x=p.getX()+random.nextDouble(-4,4), y=p.getY()+random.nextDouble(0.5,4), z=p.getZ()+random.nextDouble(-4,4);
        if (!mc.level.canSeeSky(net.minecraft.core.BlockPos.containing(x,y,z))) return;
        double wind=0.024*Math.sin(p.tickCount*0.035);
        if (season.index()!=0) {
            var type=switch(season.index()) {
                case 1 -> net.minecraft.core.particles.ParticleTypes.CHERRY_LEAVES;
                case 2 -> net.minecraft.core.particles.ParticleTypes.FIREFLY;
                case 3 -> new net.minecraft.core.particles.DustParticleOptions(0xFF9637,1f);
                default -> net.minecraft.core.particles.ParticleTypes.SNOWFLAKE;
            };
            net.developer.chromavisuals.client.render.ModParticles.spawn(type,x,y,z,wind,-0.02,0.01);
        }
        if (motes.get() && mc.level.getDefaultClockTime()%24000<12000 && !mc.level.isRaining()) {
            net.developer.chromavisuals.client.render.ModParticles.spawn(
                    new net.minecraft.core.particles.DustParticleOptions(0xFFF1BA,0.36f),x,y,z,wind*0.3,0.004,0);
        }
    }

    private void draw(WorldDraw.Frame f) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (!isEnabled() || mc.options.hideGui || p==null || p.isSpectator() || p.isInvisible()
                || scene!=System.identityHashCode(mc.level)) return;
        float time=p.tickCount+f.partial;
        if (prints.get()) for (Step step:steps) {
            if (step==null) continue;
            float t=(time-step.born)/36f;
            if (t<0 || t>=1) continue;
            Vec3 q=step.position.subtract(f.cam);
            float x=(float)q.x,y=(float)q.y,z=(float)q.z;
            float c=(float)Math.cos(step.yaw),s=(float)Math.sin(step.yaw);
            int color=UiTheme.withAlpha(NeonStudioModule.spectrum(t),(1-t)*(1-t)*0.86f);
            for (int j=0;j<2;j++) {
                float w=j==0?0.072f:0.054f, l=j==0?0.08f:0.046f, off=j==0?0.06f:-0.10f;
                float u=x-s*off,v=z+c*off;
                WorldDraw.quad(f.glow(),f.pose,u-c*w-s*l,y,v-s*w+c*l,u+c*w-s*l,y,v+s*w+c*l,
                        u+c*w+s*l,y,v+s*w-c*l,u-c*w+s*l,y,v-s*w-c*l,color);
            }
        }
        if (pet.index()!=0 && prior!=null && !mc.options.getCameraType().isFirstPerson()) {
            Vec3 q=prior.lerp(follow,f.partial).subtract(f.cam);
            float x=(float)q.x,y=(float)q.y+(float)Math.sin(time*0.15)*0.09f,z=(float)q.z;
            LightMesh.crystal(f,x,y,z,0.045f,0xFFF3FBFF);
            if (pet.index()==2) {
                LightMesh.arc(f,x,y,z,0.14f,0.044f,time*0.18f,5,0.11f,0.9f,
                        NeonStudioModule.spectrum(0),NeonStudioModule.spectrum(1));
            } else {
                float a=(float)Math.toRadians(p.getYRot());
                float c=(float)Math.cos(a),s=(float)Math.sin(a), flap=0.6f+0.48f*(float)Math.sin(time*1.25f);
                for (int sign=-1;sign<=1;sign+=2) for (int k=0;k<2;k++) {
                    float span=sign*(k==0?0.22f:0.15f)*(float)Math.cos(flap);
                    float lift=(float)Math.sin(flap)*0.12f;
                    float h=k==0?0.15f:-0.14f;
                    WorldDraw.quad(f.glow(),f.pose,x,y,z,x+c*span*0.55f,y+h+lift,z+s*span*0.55f,
                            x+c*span,y+h*0.85f+lift,z+s*span,x+c*span*0.71f,y+lift,z+s*span*0.71f,
                            UiTheme.withAlpha(NeonStudioModule.spectrum(k),0.8f));
                }
            }
        }
        float progress=p.getAttackAnim(f.partial);
        if (slash.get() && progress>0 && p.getMainHandItem().is(ItemTags.SWORDS)) {
            Vec3 q=p.getPosition(f.partial).subtract(f.cam);
            float a=(float)Math.toRadians(p.getYRot())+1.57f;
            LightMesh.arc(f,(float)q.x,(float)q.y+p.getBbHeight()*0.63f,(float)q.z,1.18f,0.13f,
                    a-1.75f+progress*1.8f,1.36f,-0.65f,(float)Math.sin(progress*Math.PI),
                    NeonStudioModule.spectrum(0),NeonStudioModule.spectrum(1));
        }
    }
}
