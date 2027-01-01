package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.GlowFx;
import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Random;

/** Атмосферные частицы: светлячки, падающие листья, след за вашими снарядами. Видите только вы. */
public final class NatureAmbienceModules {

    private NatureAmbienceModules() {
    }

    /** Tiny warm lights among grass: fixed tick motion, soft depth-tested glow and staggered blinks. */
    public static final class FirefliesModule extends Module {
        private final NumberSetting density = register(new NumberSetting("Density", "How many fireflies", 1, 10, 1, 4, ""));
        private final BooleanSetting nightOnly = register(new BooleanSetting("Night Only", "Only at night, like real fireflies", true));
        private final ModeSetting style = register(new ModeSetting("Style", "Luminous drifting fireflies or original vanilla particles",
                new String[]{"Vanilla", "Luminous"}, 1));
        private final Random random = new Random();
        private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        private final ArrayList<Mote> motes = new ArrayList<>();
        private ClientLevel world;
        private LocalPlayer owner;
        private int lastStyle = -1;
        private double lastX, lastY, lastZ;

        private static final class Mote {
            double x, y, z;
            int age, life, rgb;
            float phase, size;
            // Prepared exactly once per frame for the separate normal/additive batches.
            float cx, cy, cz, alpha, scale;
        }

        public FirefliesModule() {
            super("Fireflies", "Fireflies over grass at night", Category.EFFECTS, false);
            WorldDraw.add(this::render);
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                    (handler, mc) -> reset());
        }

        @Override
        protected void onDisable() {
            reset();
        }

        private void reset() {
            motes.clear();
            world = null;
            owner = null;
            lastStyle = -1;
        }

        private void sync(ClientLevel level, LocalPlayer p) {
            double x=p.getX(), y=p.getY(), z=p.getZ();
            double dx=x-lastX,dy=y-lastY,dz=z-lastZ;
            if (world != level || owner != p || lastStyle != style.index() || dx*dx+dy*dy+dz*dz>64) {
                reset();
                world=level; owner=p; lastStyle=style.index();
            }
            lastX=x; lastY=y; lastZ=z;
        }

        private float activity(ClientLevel level, float partial) {
            long t = Math.floorMod(level.getDefaultClockTime(), 24000);
            float night = nightOnly.get()
                    ? AmbientNatureMesh.smooth((t-12500)/500f)*AmbientNatureMesh.smooth((23500-t)/500f) : 1f;
            return night * (1f-0.70f*Math.max(0f, Math.min(1f, level.getRainLevel(partial))));
        }

        private boolean habitat(ClientLevel level, int x, int y, int z) {
            probe.set(x,y,z);
            BlockState here=level.getBlockState(probe);
            if (!here.getFluidState().isEmpty() || (!here.isAir() && !here.is(BlockTags.FLOWERS) && !here.is(BlockTags.REPLACEABLE))) {
                return false;
            }
            BlockState below=level.getBlockState(probe.below());
            return !below.isAir() && below.getFluidState().isEmpty()
                    && (below.is(Blocks.GRASS_BLOCK) || below.is(BlockTags.FLOWERS) || below.is(BlockTags.REPLACEABLE));
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null || level.dimension() != Level.OVERWORLD) {
                reset();
                return;
            }
            sync(level,p);
            float active=activity(level,0f);
            if (active <= 0.001f) { motes.clear(); return; }

            int tier=NeonStudioModule.detailLevel();
            int radius=8+2*tier;
            int amount=Math.round(density.get());
            boolean luminous=style.index()==1;
            int cap=amount*(2+tier*2); // at full density: 20, 40, 60.
            if (luminous) {
                for (int i=motes.size()-1;i>=0;i--) {
                    Mote m=motes.get(i);
                    double dx=m.x-p.getX(),dy=m.y-p.getY(),dz=m.z-p.getZ();
                    if (++m.age>=m.life || dx*dx+dz*dz>(radius+2)*(radius+2) || Math.abs(dy)>7) motes.remove(i);
                }
                while (motes.size()>cap) motes.remove(motes.size()-1);
                if (motes.size()>=cap) return;
            }

            // Age and cull existing lights first, even if another effect spent this tick's budget.
            if (!OptimizationModule.hasModParticleBudget()) return;
            int tries=luminous ? (3+3*tier) : Math.min(amount,4<<tier);
            int added=0;
            for (int i=0;i<tries;i++) {
                int dx=random.nextInt(2*radius+1)-radius,dz=random.nextInt(2*radius+1)-radius;
                if (dx*dx+dz*dz>radius*radius) continue;
                int x=p.getBlockX()+dx,z=p.getBlockZ()+dz,y=p.getBlockY()+random.nextInt(7)-3;
                if (!habitat(level,x,y,z)) continue;
                double sx=x+0.15+random.nextDouble()*0.7,sy=y+0.30+random.nextDouble()*1.0,sz=z+0.15+random.nextDouble()*0.7;
                if (!luminous) {
                    ModParticles.spawn(ParticleTypes.FIREFLY,sx,sy,sz,0,0,0);
                    if (!OptimizationModule.hasModParticleBudget()) break;
                    continue;
                }
                if (!OptimizationModule.allowModParticle()) break;
                Mote m=new Mote();
                m.x=sx;m.y=sy;m.z=sz;
                m.life=90+random.nextInt(100);
                m.phase=random.nextFloat()*Mth.TWO_PI;
                m.size=0.036f+random.nextFloat()*0.024f;
                m.rgb=UiTheme.lerpColor(0xFFB2FF73,0xFFFFCF71,random.nextFloat());
                motes.add(m);
                if (++added>=1+(tier>0?1:0) || motes.size()>=cap || !OptimizationModule.hasModParticleBudget()) break;
            }
        }

        private void render(WorldDraw.Frame f) {
            if (!isEnabled() || style.index()!=1) return;
            Minecraft mc=Minecraft.getInstance();
            ClientLevel level=mc.level;
            LocalPlayer p=mc.player;
            if (level==null || p==null || level.dimension()!=Level.OVERWORLD) { reset(); return; }
            sync(level,p);
            if (mc.options.hideGui || motes.isEmpty()) return;
            float active=activity(level,f.partial);
            if (active<=0.001f) return;

            Camera camera=mc.gameRenderer.getMainCamera();
            var up=camera.upVector();
            var left=camera.leftVector();
            float rx=-left.x(),ry=-left.y(),rz=-left.z(),ux=up.x(),uy=up.y(),uz=up.z();
            int tier=NeonStudioModule.detailLevel();
            int max=Math.round(density.get())*(2+tier*2);
            int radius=8+2*tier;
            int n=Math.min(max,motes.size());
            boolean any=false;
            for (int i=0;i<n;i++) {
                Mote m=motes.get(i);
                float age=m.age+Math.max(0f,Math.min(1f,f.partial));
                float a=m.phase+age*0.085f;
                double x=m.x+0.31*Mth.sin(a),y=m.y+0.14*Mth.sin(a*1.7f+m.phase),
                        z=m.z+0.26*Mth.cos(a*0.82f);
                double cx=x-f.cam.x,cy=y-f.cam.y,cz=z-f.cam.z;
                float distance=(float)Math.sqrt(cx*cx+cy*cy+cz*cz);
                float pulse=0.5f+0.5f*Mth.sin(m.phase+age*0.13f);
                pulse*=pulse; pulse*=pulse;
                m.alpha=AmbientNatureMesh.lifetime(age,m.life)*active*(0.05f+0.95f*pulse)
                        * AmbientNatureMesh.smooth((distance-0.75f)/1.25f)
                        * AmbientNatureMesh.smooth((radius+3-distance)/3f);
                m.cx=(float)cx;m.cy=(float)cy;m.cz=(float)cz;
                m.scale=m.size*(0.8f+0.24f*pulse);
                any |= m.alpha>0.012f;
            }
            if (!any) return;
            PoseStack.Pose pose=f.pose;
            VertexConsumer solid=f.quads();
            for (int i=0;i<n;i++) {
                Mote m=motes.get(i);
                if (m.alpha<=0.012f) continue;
                GlowFx.square(solid,pose,m.cx,m.cy,m.cz,m.scale*0.55f,Mth.PI/4f,
                        UiTheme.lerpColor(m.rgb,0xFFFFF9C2,0.60f),m.alpha,rx,ry,rz,ux,uy,uz);
            }
            VertexConsumer glow=f.glow();
            for (int i=0;i<n;i++) {
                Mote m=motes.get(i);
                if (m.alpha<=0.012f) continue;
                AmbientNatureMesh.halo(glow,pose,m.cx,m.cy,m.cz,m.scale*3.8f,m.rgb,m.alpha*0.68f,
                        rx,ry,rz,ux,uy,uz);
            }
        }
    }

    /** Листья плавно падают из крон деревьев. */
    public static final class FallingLeavesModule extends Module {
        private final NumberSetting density = register(new NumberSetting("Density", "How many leaves fall", 1, 20, 1, 6, ""));
        private final Random random = new Random();

        public FallingLeavesModule() {
            super("Falling Leaves", "Leaves falling from trees", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null || !OptimizationModule.hasModParticleBudget()) {
                return;
            }
            int tries = Math.round(this.density.get()) * 6;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int spawned = 0;
            for (int i = 0; i < tries && spawned < this.density.get(); i++) {
                int x = p.getBlockX() + this.random.nextInt(21) - 10;
                int z = p.getBlockZ() + this.random.nextInt(21) - 10;
                int y = p.getBlockY() + this.random.nextInt(14) - 2;
                pos.set(x, y, z);
                BlockState state = level.getBlockState(pos);
                if (!state.is(BlockTags.LEAVES) || !level.getBlockState(pos.below()).isAir()) {
                    continue;
                }
                ParticleOptions particle;
                if (state.is(Blocks.CHERRY_LEAVES)) {
                    particle = ParticleTypes.CHERRY_LEAVES;
                } else if (state.is(Blocks.PALE_OAK_LEAVES)) {
                    particle = ParticleTypes.PALE_OAK_LEAVES;
                } else {
                    int color = level.getBiome(pos).value().getFoliageColor();
                    particle = ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF000000 | color);
                }
                ModParticles.spawn(particle, x + this.random.nextDouble(), y - 0.05, z + this.random.nextDouble(), 0, 0, 0);
                spawned++;
                if (!OptimizationModule.hasModParticleBudget()) break;
            }
        }
    }

    /** След за вашими стрелами, трезубцами, снежками и жемчугом. */
    public static final class ProjectileTrailsModule extends Module {
        private static final String[] STYLES = {"Rainbow", "Flame", "Soul Fire", "End Rod", "Hearts", "Sparks", "Studio", "Helix"};
        private final ModeSetting style = register(new ModeSetting("Style", "What the trail is made of", STYLES, 0));
        private final Random random = new Random();
        private int ticks;

        public ProjectileTrailsModule() {
            super("Projectile Trails", "Trails behind arrows and pearls", Category.EFFECTS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return;
            }
            this.ticks++;
            int detail=net.developer.chromavisuals.module.visuals.NeonStudioModule.detailLevel();
            int budget=8<<detail;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof Projectile proj) || proj.getOwner() != mc.player) {
                    continue;
                }
                Vec3 v = e.getDeltaMovement();
                if (v.lengthSqr() < 0.01 || e.distanceToSqr(mc.player) > (32<<detail)*(32<<detail)) {
                    continue; // воткнулась или далеко
                }
                ParticleOptions particle = switch (this.style.index()) {
                    case 1 -> ParticleTypes.FLAME;
                    case 2 -> ParticleTypes.SOUL_FIRE_FLAME;
                    case 3 -> ParticleTypes.END_ROD;
                    case 4 -> ParticleTypes.HEART;
                    case 5 -> ParticleTypes.ELECTRIC_SPARK;
                    case 6,7 -> new DustParticleOptions(net.developer.chromavisuals.module.visuals.NeonStudioModule.spectrum(0.5f+0.5f*(float)Math.sin(ticks*0.4)) & 0xFFFFFF, 1f);
                    default -> new DustParticleOptions(Mth.hsvToRgb((this.ticks * 7 % 360) / 360f, 0.85f, 1f), 1.0f);
                };
                int steps = Math.min(2 + net.developer.chromavisuals.module.visuals.NeonStudioModule.detailLevel(), 1 + (int)(v.length()*2));
                for (int i = 0; i < steps; i++) {
                    double k = i / (double)steps;
                    if (budget--<=0) return;
                    if (style.index()==7) {
                        double a=(ticks-k)*1.3, dx=Math.cos(a)*0.13,dz=Math.sin(a)*0.13;
                        ModParticles.spawn(particle,e.getX()-v.x*k+dx,e.getY()-v.y*k+dz,e.getZ()-v.z*k-dx,0,0,0);
                        continue;
                    }
                    ModParticles.spawn(particle, e.getX() - v.x * k, e.getY() - v.y * k, e.getZ() - v.z * k,
                            (this.random.nextDouble() - 0.5) * 0.01, 0, (this.random.nextDouble() - 0.5) * 0.01);
                }
            }
        }
    }
}
