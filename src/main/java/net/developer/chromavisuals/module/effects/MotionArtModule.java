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
    private final ModeSetting pet = register(new ModeSetting("Companion","A floating cosmetic companion near your shoulder",new String[]{"Off","Butterfly","Wisp","Koi"},1));
    private final ModeSetting season = register(new ModeSetting("Season","Seasonal particles near you",new String[]{"Off","Spring","Summer","Autumn","Winter"},0));
    private final BooleanSetting motes = register(new BooleanSetting("Sun Dust","Slow dust in daylight",false));
    private record Step(Vec3 position,float yaw,int born) {}
    private final Step[] steps = new Step[20];
    private int next, companionMode;
    private Vec3 last,follow,prior, lastOwnerPosition;
    private Object scene, owner;
    private float petYaw, priorPetYaw;
    private final CompanionMesh companionMesh = new CompanionMesh();

    public MotionArtModule() {
        super("Motion Art","Footprints, sword trails and a floating companion",Category.EFFECTS,false);
        WorldDraw.add(this::draw);
        // Module ticks stop in the title screen; retire the former world/player on the
        // client thread without changing enabled state or any chosen cosmetic settings.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if ((mc.level==null || mc.player==null) && (scene!=null || owner!=null)) resetScene();
        });
    }

    @Override
    protected void onDisable() { resetScene(); }

    private void resetScene() {
        java.util.Arrays.fill(steps,null);
        last=follow=prior=lastOwnerPosition=null;
        owner=scene=null;
        companionMode=0;
        next=0;
    }

    @Override
    public void onTick() {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null || mc.level==null || p.isSpectator() || p.isInvisible()) {
            if (owner!=null || scene!=null) resetScene();
            return;
        }
        if (p!=owner || mc.level!=scene) {
            resetScene();
            owner=p;
            scene=mc.level;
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
        int style = pet.index();
        if (style!=0) {
            // Attach to the body, not the camera; a head turn is no longer a teleport for the pet.
            float body = p.yBodyRot;
            double yaw = Math.toRadians(body);
            double lateral = 0.77 + 0.06 * Math.sin(p.tickCount * 0.08);
            double back = 0.42;
            Vec3 goal = pos.add(Math.cos(yaw)*lateral+Math.sin(yaw)*back,
                    p.getBbHeight()*0.93, Math.sin(yaw)*lateral-Math.cos(yaw)*back);
            if (style!=companionMode || follow==null || follow.distanceToSqr(goal)>16
                    || lastOwnerPosition==null || pos.distanceToSqr(lastOwnerPosition)>16) {
                follow=prior=goal;
                petYaw=priorPetYaw=body;
            } else {
                prior=follow;
                priorPetYaw=petYaw;
                follow=follow.lerp(goal,0.26);
                petYaw+=net.minecraft.util.Mth.wrapDegrees(body-petYaw)*0.22f;
            }
        } else {
            follow=prior=null;
        }
        companionMode=style;
        lastOwnerPosition=pos;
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
                || scene!=mc.level || owner!=p) return;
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
        if (pet.index()!=0 && pet.index()==companionMode && prior!=null && follow!=null
                && !mc.options.getCameraType().isFirstPerson()) {
            Vec3 q=prior.lerp(follow,f.partial).subtract(f.cam);
            float x=(float)q.x,y=(float)q.y+(float)Math.sin(time*0.15)*0.075f,z=(float)q.z;
            float yaw = net.minecraft.util.Mth.rotLerp(f.partial, priorPetYaw, petYaw);
            companionMesh.render(f, companionMode, NeonStudioModule.detailLevel(), x,y,z,yaw,time);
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
