package net.developer.chromavisuals.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Random;

/**
 * Светящиеся частицы в стиле Trails: квадрат с яркой рамкой и мягким ореолом.
 * Эффекты мода создают их вместо обычных частиц, когда включён Glow Effects.
 */
public final class GlowFx {

    public static final int SHAPE_SQUARE = 0;
    public static final int SHAPE_DIAMOND = 1;
    public static final int SHAPE_SOFT = 2;

    private static final int MAX = net.developer.chromavisuals.client.ChromaEngine.lowMemory() ? 640 : 4000;
    private static final float[] X = new float[MAX], Y = new float[MAX], Z = new float[MAX];
    private static final double[] BX = new double[MAX], BY = new double[MAX], BZ = new double[MAX];
    private static final float[] VX = new float[MAX], VY = new float[MAX], VZ = new float[MAX];
    private static final float[] AGE = new float[MAX], LIFE = new float[MAX], SIZE = new float[MAX];
    private static final float[] GRAV = new float[MAX], DECAY = new float[MAX], SPIN = new float[MAX], PHASE = new float[MAX];
    private static final int[] RGB = new int[MAX];
    private static final long[] STEP = new long[MAX];
    private static final byte[] MOTION = new byte[MAX];
    private static final byte BASIC = 0, DRIFT = 1, FIREFLY = 2, VAPOR = 3, EMBER = 4;
    private static final float DEFAULT_DECAY = (float)(-20.0 * Math.log(0.9f));

    // Fixed-size preparation buffers: no lists, sorting or duplicate projection/fade work for the two passes.
    private static final float[] DRAW_X = new float[MAX], DRAW_Y = new float[MAX], DRAW_Z = new float[MAX];
    private static final float[] DRAW_ALPHA = new float[MAX], DRAW_SIZE = new float[MAX], DRAW_ANGLE = new float[MAX],
            DRAW_STRETCH = new float[MAX];
    private static final byte[] DRAW_DETAIL = new byte[MAX], DRAW_BAND = new byte[MAX];
    private static final int[][] BINS = new int[3][MAX];
    private static final int[] BIN_COUNT = new int[3], VISIBLE = new int[MAX];
    private static int count;
    private static int evict;
    private static ClientLevel world;
    private static final int[] LIMITS = {192, Math.min(960,MAX), MAX};
    private static final int[] DRAW_LIMITS = {192, Math.min(640,MAX), Math.min(1600,MAX)};
    private static final Random RANDOM = new Random();
    private static long lastNanos;
    private static boolean registered;

    /** Настройки из модуля Glow Effects. */
    public static volatile boolean enabled;
    public static volatile int shape = SHAPE_SQUARE;
    public static volatile float sizeScale = 1f;
    public static volatile float brightness = 0.9f;

    private GlowFx() {
    }

    public static void init() {
        if (!registered) {
            registered = true;
            WorldDraw.add(GlowFx::render);
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                    (handler, mc) -> clear());
        }
    }

    public static void clear() {
        count = 0;
        evict = 0;
        lastNanos = 0;
        world = null;
    }

    private static void syncWorld(ClientLevel level) {
        if (world != level) {
            clear();
            world = level;
        }
    }

    /** Добавляет светящуюся частицу. Скорость в блоках за тик, как у обычных частиц. */
    public static void spawn(double x, double y, double z, double vx, double vy, double vz, int rgb, float size, float lifeSec,
                             float gravity, float drag) {
        spawnMotion(x,y,z,vx,vy,vz,rgb,size,lifeSec,gravity,drag,BASIC);
    }

    private static void spawnMotion(double x, double y, double z, double vx, double vy, double vz, int rgb,
                                    float size, float lifeSec, float gravity, float drag, byte motion) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite((float)vx*20f) || !Float.isFinite((float)vy*20f) || !Float.isFinite((float)vz*20f)
                || !Float.isFinite(size) || !Float.isFinite(lifeSec*1.2f)
                || !Float.isFinite(gravity) || !Float.isFinite(drag) || lifeSec<=0 || size<=0) return;
        syncWorld(level);
        int cap = LIMITS[detail()];
        count = Math.min(count, cap);
        int i;
        if (count < cap) {
            i = count++;
        } else {
            // Prefer a new burst over stale particles, without scanning the whole pool every spawn.
            i = evict % count;
            for (int candidate = 1; candidate < 4 && candidate < count; candidate++) {
                int index = (evict + candidate) % count;
                if (AGE[index]/LIFE[index] > AGE[i]/LIFE[i]) i = index;
            }
            evict = (evict + 4) % count;
            if (AGE[i]<0.05f && AGE[i]/LIFE[i]<0.12f) return;
        }
        BX[i] = x;
        BY[i] = y;
        BZ[i] = z;
        X[i] = 0;
        Y[i] = 0;
        Z[i] = 0;
        VX[i] = (float) vx * 20f;
        VY[i] = (float) vy * 20f;
        VZ[i] = (float) vz * 20f;
        AGE[i] = 0;
        LIFE[i] = lifeSec * (0.8f + RANDOM.nextFloat() * 0.4f);
        SIZE[i] = size;
        GRAV[i] = gravity;
        DECAY[i] = drag == 0.9f ? DEFAULT_DECAY : (float)(-20.0*Math.log(Math.max(0.001f,Math.min(1f,drag))));
        SPIN[i] = (RANDOM.nextFloat() - 0.5f) * 3f;
        PHASE[i] = RANDOM.nextFloat() * Mth.TWO_PI;
        MOTION[i] = motion;
        STEP[i] = System.nanoTime();
        RGB[i] = rgb & 0xFFFFFF;
    }

    /**
     * Перевод обычной частицы в светящуюся. false: эту частицу оставляем как есть
     * (для нестандартных типов оставляем ванильный рендер).
     */
    public static boolean convert(ParticleOptions o, double x, double y, double z, double vx, double vy, double vz) {
        if (!enabled) {
            return false;
        }
        ParticleType<?> t = o.getType();
        float size = 0.07f;
        float life = 0.9f;
        float grav = 0f;
        float drag = 0.9f;
        int rgb;
        byte motion = BASIC;
        if (o instanceof DustParticleOptions d) {
            Vector3f c = d.getColor();
            rgb = (Math.round(c.x() * 255) << 16) | (Math.round(c.y() * 255) << 8) | Math.round(c.z() * 255);
            size = 0.05f + d.getScale() * 0.035f;
            life = 0.8f;
        } else if (t == ParticleTypes.FLAME || t == ParticleTypes.SMALL_FLAME) {
            rgb = 0xFF9A3C;
            motion = EMBER;
            grav = -0.3f;
            life = 0.6f;
        } else if (t == ParticleTypes.SOUL_FIRE_FLAME || t == ParticleTypes.SOUL) {
            rgb = 0x4FE3FF;
            motion = EMBER;
            grav = -0.3f;
            life = 0.8f;
        } else if (t == ParticleTypes.END_ROD) {
            rgb = 0xF4EEFF;
            life = 1.1f;
        } else if (t == ParticleTypes.ENCHANT || t == ParticleTypes.WITCH) {
            rgb = 0xB46BFF;
            life = 1f;
        } else if (t == ParticleTypes.HEART) {
            rgb = 0xFF4F7A;
            size = 0.1f;
            grav = -0.2f;
        } else if (t == ParticleTypes.TOTEM_OF_UNDYING) {
            rgb = RANDOM.nextBoolean() ? 0xFFE04F : 0x7CFF6B;
            grav = 0.4f;
            life = 1.2f;
        } else if (t == ParticleTypes.ELECTRIC_SPARK || t == ParticleTypes.ENCHANTED_HIT || t == ParticleTypes.CRIT) {
            rgb = 0x8FF4FF;
            size = 0.05f;
            life = 0.5f;
        } else if (t == ParticleTypes.LAVA) {
            rgb = 0xFF6A1C;
            grav = 1.6f;
            vy = Math.max(vy, 0.15);
        } else if (t == ParticleTypes.SPLASH || t == ParticleTypes.FALLING_WATER || t == ParticleTypes.BUBBLE
                || t == ParticleTypes.DRIPPING_WATER) {
            rgb = 0x6FC8FF;
            size = 0.05f;
            grav = t == ParticleTypes.BUBBLE ? -0.5f : 1.2f;
            life = 0.7f;
        } else if (t == ParticleTypes.CLOUD || t == ParticleTypes.POOF) {
            rgb = 0xEAF2FF;
            motion = VAPOR;
            size = 0.11f;
            life = 0.9f;
        } else if (t == ParticleTypes.FIREFLY) {
            rgb = 0xE8FF6A;
            motion = FIREFLY;
            size = 0.05f;
            life = 2.5f;
            vx = (RANDOM.nextDouble() - 0.5) * 0.02;
            vy = (RANDOM.nextDouble() - 0.5) * 0.01;
            vz = (RANDOM.nextDouble() - 0.5) * 0.02;
        } else if (t == ParticleTypes.WHITE_ASH || t == ParticleTypes.ASH) {
            rgb = 0xD8DDE8;
            motion = DRIFT;
            size = 0.03f;
            life = 3f;
            grav = 0.05f;
        } else if (t == ParticleTypes.WARPED_SPORE || t == ParticleTypes.CRIMSON_SPORE) {
            rgb = t == ParticleTypes.WARPED_SPORE ? 0x3CF2C8 : 0xFF4F6A;
            motion = DRIFT;
            size = 0.05f;
            life = 2f;
        } else if (t == ParticleTypes.SNOWFLAKE || t == ParticleTypes.CHERRY_LEAVES ||
                t == ParticleTypes.PALE_OAK_LEAVES || t == ParticleTypes.TINTED_LEAVES) {
            rgb = t == ParticleTypes.CHERRY_LEAVES ? 0xFF96CA : t == ParticleTypes.TINTED_LEAVES ? 0x9BDE86 : 0xD1ECFF;
            motion = DRIFT;
            size = 0.055f;
            life = 2.2f;
            grav = 0.1f;
            if (vy == 0) vy = -0.025;
        } else if (t == ParticleTypes.SMOKE || t == ParticleTypes.GUST_EMITTER_SMALL || t == ParticleTypes.GUST_EMITTER_LARGE) {
            rgb = 0xB2B6DA;
            motion = VAPOR;
            size = 0.13f;
            grav = -0.16f;
        } else if (t == ParticleTypes.DAMAGE_INDICATOR) {
            rgb = 0xFF5679;
            life = 0.45f;
        } else if (t == ParticleTypes.HAPPY_VILLAGER) {
            rgb = 0x88FFAE;
        } else if (t == ParticleTypes.NOTE || t == ParticleTypes.FIREWORK) {
            rgb = NeonStudioModule.spectrum(RANDOM.nextFloat());
            grav = 0.15f;
        } else {
            return false;
        }
        spawnMotion(x, y, z, vx, vy, vz, rgb, size, life, grav, drag, motion);
        return true;
    }

    private static int detail() {
        return Math.max(0, Math.min(2, NeonStudioModule.detailLevel()));
    }

    private static float elapsed(long now, long before) {
        return Math.max(0f, (now-before)/1e9f);
    }

    /** The integral of exponential tick friction, measured in seconds.
     * Identical total travel for 30 or 144 FPS at the same elapsed time. */
    private static float travel(float decay, float dt) {
        return GlowMotion.travel(decay,dt);
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f,t));
        return t*t*(3f-2f*t);
    }

    private static void remove(int i) {
        count--;
        if (i != count) copy(count,i);
    }

    private static void render(WorldDraw.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        syncWorld(mc.level);
        if (count == 0 || mc.level == null) return;
        long now = System.nanoTime();
        long previous = lastNanos;
        lastNanos = now;
        boolean paused = mc.isPaused();
        int tier = detail();
        count = Math.min(count,LIMITS[tier]);
        float commonDt = previous == 0 ? 0f : elapsed(now, previous);
        float commonTravel = travel(DEFAULT_DECAY, commonDt);

        for (int i=0;i<count;) {
            long before=STEP[i];
            STEP[i]=now;
            float dt=paused ? 0f : elapsed(now,before);
            AGE[i]+=dt;
            if (AGE[i]>=LIFE[i]) {
                remove(i);
                continue;
            }
            if (dt>0f) {
                float decay=DECAY[i];
                float move=decay==DEFAULT_DECAY && before==previous ? commonTravel : travel(decay,dt);
                float retention=GlowMotion.retention(decay,move);
                X[i]+=VX[i]*move;
                Z[i]+=VZ[i]*move;
                VX[i]*=retention;
                VZ[i]*=retention;
                // Gravity keeps the original acceleration, integrated analytically rather than Euler stepping.
                if (GRAV[i]!=0f) {
                    Y[i]+=GlowMotion.verticalTravel(VY[i],GRAV[i],dt);
                    VY[i]-=4f*GRAV[i]*dt;
                } else {
                    Y[i]+=VY[i]*move;
                    VY[i]*=retention;
                }
                if (!Float.isFinite(X[i]+Y[i]+Z[i]+VX[i]+VY[i]+VZ[i])) {
                    remove(i);
                    continue;
                }
            }
            i++;
        }
        if (count==0 || mc.options.hideGui) return;

        Camera camera=mc.gameRenderer.getMainCamera();
        Vector3fc up=camera.upVector(),left=camera.leftVector();
        float ux=up.x(),uy=up.y(),uz=up.z(),rx=-left.x(),ry=-left.y(),rz=-left.z();
        PoseStack.Pose pose=f.pose;
        float distance=24+24*tier;
        float far2=distance*distance, inner2=far2*0.67f;
        float bright=Float.isFinite(brightness)?Math.max(0f,Math.min(1f,brightness)):0.9f;
        float scale=Float.isFinite(sizeScale)?Math.max(0f,sizeScale):1f;
        int sh=Math.max(0,Math.min(4,shape));
        BIN_COUNT[0]=BIN_COUNT[1]=BIN_COUNT[2]=0;
        for (int i=0;i<count;i++) {
            float t=AGE[i]/LIFE[i];
            float alpha=smooth(Math.min(t*8f,(1f-t)*3f))*bright;
            float cx=(float)(BX[i]+X[i]-f.cam.x),cy=(float)(BY[i]+Y[i]-f.cam.y),cz=(float)(BZ[i]+Z[i]-f.cam.z);
            float s=SIZE[i]*scale*(1f-t*t*0.55f);
            byte motion=MOTION[i];
            if (motion==DRIFT || motion==FIREFLY || motion==EMBER || motion==VAPOR) {
                float phase=PHASE[i], a=phase+AGE[i]*(motion==EMBER?5f:motion==FIREFLY?2.6f:2f);
                float amp=Math.min(0.18f,SIZE[i]*(motion==FIREFLY?3.4f:motion==EMBER?0.7f:1.8f));
                cx+=amp*(Mth.sin(a)-Mth.sin(phase));
                cz+=amp*(Mth.cos(a)-Mth.cos(phase));
                cy+=amp*0.35f*(Mth.sin(a*1.6f)-Mth.sin(phase*1.6f));
                if (motion==FIREFLY) {
                    float pulse=0.5f+0.5f*Mth.sin(phase+AGE[i]*4.2f);
                    alpha*=0.22f+0.78f*pulse*pulse;
                } else if (motion==VAPOR) {
                    s=SIZE[i]*scale*(0.85f+t*0.75f);
                    alpha*=0.72f;
                } else if (motion==EMBER) {
                    alpha*=0.85f+0.15f*Mth.sin(a);
                }
            }
            float d2=cx*cx+cy*cy+cz*cz;
            if (!Float.isFinite(d2) || !Float.isFinite(s) || s<=0 || d2>=far2 || d2<=0.36f) continue;
            alpha*=smooth((d2-0.36f)/1.08f)*smooth((far2-d2)/(far2-inner2));
            if (alpha<0.012f) continue;

            int band=d2<=144f?0:d2<=784f?1:2;
            float angle=sh==SHAPE_DIAMOND?Mth.PI/4f:SPIN[i]*(AGE[i]+2f);
            float stretch=1f;
            if (sh==4) {
                float vx=VX[i]*rx+VY[i]*ry+VZ[i]*rz,vy=VX[i]*ux+VY[i]*uy+VZ[i]*uz;
                float speed2=vx*vx+vy*vy;
                if (Float.isFinite(speed2) && speed2>0.0025f) {
                    angle=(float)Math.atan2(vy,vx);
                    stretch=1f+Math.min(0.7f,0.12f*(float)Math.sqrt(speed2));
                }
            }
            DRAW_X[i]=cx;DRAW_Y[i]=cy;DRAW_Z[i]=cz;
            DRAW_ALPHA[i]=alpha;DRAW_SIZE[i]=s;DRAW_ANGLE[i]=angle;DRAW_STRETCH[i]=stretch;
            DRAW_DETAIL[i]=(byte)Math.min(tier,2-band);DRAW_BAND[i]=(byte)band;
            BINS[band][BIN_COUNT[band]++]=i;
        }
        // Spend the vertex budget on nearby particles first; distant glow sprites use cheaper geometry.
        int n=0;
        for (int band=0;band<3 && n<DRAW_LIMITS[tier];band++) {
            int take=Math.min(BIN_COUNT[band],DRAW_LIMITS[tier]-n);
            System.arraycopy(BINS[band],0,VISIBLE,n,take);
            n+=take;
        }
        if (n==0) return;
        for (int pass=0;pass<2;pass++) {
            VertexConsumer vc=pass==0?f.quads():f.glow();
            for (int slot=0;slot<n;slot++) {
                int i=VISIBLE[slot];
                float cx=DRAW_X[i],cy=DRAW_Y[i],cz=DRAW_Z[i],alpha=DRAW_ALPHA[i],s=DRAW_SIZE[i],angle=DRAW_ANGLE[i];
                int rgb=RGB[i],d=DRAW_DETAIL[i];
                if (sh>=3) {
                    if (pass==0) {
                        int hot=UiTheme.lerpColor(0xFF000000|rgb,0xFFFFFFFF,0.70f);
                        square(vc,pose,cx,cy,cz,s*0.25f,angle,hot,alpha*0.92f,rx,ry,rz,ux,uy,uz);
                    } else {
                        flareShape(vc,pose,cx,cy,cz,s,angle,rgb,alpha,rx,ry,rz,ux,uy,uz,sh==4,d,DRAW_STRETCH[i]);
                    }
                } else if (sh==SHAPE_SOFT) {
                    if (pass==0) {
                        softHalo(vc,pose,cx,cy,cz,s,angle,UiTheme.lerpColor(0xFF000000|rgb,0xFFFFFFFF,0.22f),
                                alpha*0.55f,rx,ry,rz,ux,uy,uz,d);
                    } else {
                        softHalo(vc,pose,cx,cy,cz,s*2.65f,angle,rgb,alpha*0.26f,rx,ry,rz,ux,uy,uz,d);
                    }
                } else if (pass==0) {
                    if (DRAW_BAND[i]==0 || d>0) {
                        square(vc,pose,cx,cy,cz,s,angle,rgb,alpha*0.22f,rx,ry,rz,ux,uy,uz);
                        frame(vc,pose,cx,cy,cz,s,s*0.15f,angle,rgb,alpha*0.94f,rx,ry,rz,ux,uy,uz);
                    } else {
                        square(vc,pose,cx,cy,cz,s*0.85f,angle,rgb,alpha*0.68f,rx,ry,rz,ux,uy,uz);
                    }
                } else {
                    softHalo(vc,pose,cx,cy,cz,s*2.4f,angle,rgb,alpha*0.24f,rx,ry,rz,ux,uy,uz,d);
                }
            }
        }
    }

    private static void copy(int from, int to) {
        BX[to] = BX[from];
        BY[to] = BY[from];
        BZ[to] = BZ[from];
        X[to] = X[from];
        Y[to] = Y[from];
        Z[to] = Z[from];
        VX[to] = VX[from];
        VY[to] = VY[from];
        VZ[to] = VZ[from];
        AGE[to] = AGE[from];
        LIFE[to] = LIFE[from];
        SIZE[to] = SIZE[from];
        GRAV[to] = GRAV[from];
        DECAY[to] = DECAY[from];
        SPIN[to] = SPIN[from];
        PHASE[to] = PHASE[from];
        MOTION[to] = MOTION[from];
        STEP[to] = STEP[from];
        RGB[to] = RGB[from];
    }

    /** Квадрат, повёрнутый к камере и на угол angle вокруг оси взгляда. */
    public static void square(VertexConsumer vc, PoseStack.Pose pose, float cx, float cy, float cz, float half, float angle,
                              int rgb, float alpha, float rx, float ry, float rz, float ux, float uy, float uz) {
        if (!Float.isFinite(cx+cy+cz+half+angle+alpha) || half<=0 || alpha<=0) return;
        float c = Mth.cos(angle) * half;
        float sn = Mth.sin(angle) * half;
        float ax = rx * c + ux * sn, ay = ry * c + uy * sn, az = rz * c + uz * sn;
        float bx = -rx * sn + ux * c, by = -ry * sn + uy * c, bz = -rz * sn + uz * c;
        int col = GlowMotion.alphaColor(rgb,alpha);
        vc.addVertex(pose, cx - ax - bx, cy - ay - by, cz - az - bz).setColor(col);
        vc.addVertex(pose, cx + ax - bx, cy + ay - by, cz + az - bz).setColor(col);
        vc.addVertex(pose, cx + ax + bx, cy + ay + by, cz + az + bz).setColor(col);
        vc.addVertex(pose, cx - ax + bx, cy - ay + by, cz - az + bz).setColor(col);
    }

    /** Рамка квадрата из четырёх полос. */
    public static void frame(VertexConsumer vc, PoseStack.Pose pose, float cx, float cy, float cz, float half, float th, float angle,
                             int rgb, float alpha, float rx, float ry, float rz, float ux, float uy, float uz) {
        if (!Float.isFinite(cx+cy+cz+half+th+angle+alpha) || half<=0 || th<=0 || alpha<=0) return;
        th=Math.min(half,th);
        float c = Mth.cos(angle);
        float sn = Mth.sin(angle);
        float ax = rx * c + ux * sn, ay = ry * c + uy * sn, az = rz * c + uz * sn;
        float bx = -rx * sn + ux * c, by = -ry * sn + uy * c, bz = -rz * sn + uz * c;
        int col = GlowMotion.alphaColor(rgb,alpha);
        for (int side = 0; side < 4; side++) {
            float x0 = side == 3 ? half-th : -half;
            float x1 = side == 2 ? -half+th : half;
            float y0 = side == 0 ? half-th : side == 1 ? -half : -half+th;
            float y1 = side == 0 ? half : side == 1 ? -half+th : half-th;
            vc.addVertex(pose,cx+ax*x0+bx*y0,cy+ay*x0+by*y0,cz+az*x0+bz*y0).setColor(col);
            vc.addVertex(pose,cx+ax*x1+bx*y0,cy+ay*x1+by*y0,cz+az*x1+bz*y0).setColor(col);
            vc.addVertex(pose,cx+ax*x1+bx*y1,cy+ay*x1+by*y1,cz+az*x1+bz*y1).setColor(col);
            vc.addVertex(pose,cx+ax*x0+bx*y1,cy+ay*x0+by*y1,cz+az*x0+bz*y1).setColor(col);
        }
    }

    /** Two transparent half-fans. Forward and backward extents can differ for real comet tails. */
    private static void fan(VertexConsumer v, PoseStack.Pose pose, float x,float y,float z,
                            float ax,float ay,float az,float bx,float by,float bz,
                            float front,float back,float width,int hot,int edge) {
        for (int side=-1;side<=1;side+=2) {
            float w=side*width;
            v.addVertex(pose,x,y,z).setColor(hot);
            v.addVertex(pose,x-ax*back,y-ay*back,z-az*back).setColor(edge);
            v.addVertex(pose,x+bx*w,y+by*w,z+bz*w).setColor(edge);
            v.addVertex(pose,x+ax*front,y+ay*front,z+az*front).setColor(edge);
        }
    }

    private static int alphaColor(int rgb,float alpha) {
        return GlowMotion.alphaColor(rgb,alpha);
    }

    /** Continuous gradient from a bright center to transparent perimeter, not stacked hard-edged squares. */
    private static void softHalo(VertexConsumer v,PoseStack.Pose pose,float x,float y,float z,float s,float angle,
                                 int rgb,float alpha,float rx,float ry,float rz,float ux,float uy,float uz,int tier) {
        float cos=Mth.cos(angle),sin=Mth.sin(angle);
        float ax=rx*cos+ux*sin,ay=ry*cos+uy*sin,az=rz*cos+uz*sin;
        float bx=ux*cos-rx*sin,by=uy*cos-ry*sin,bz=uz*cos-rz*sin;
        int edge=rgb&0xFFFFFF,hot=alphaColor(rgb,alpha);
        if (tier==0) {
            fan(v,pose,x,y,z,ax,ay,az,bx,by,bz,s,s,s,hot,edge);
            return;
        }
        float aX=ax*s,aY=ay*s,aZ=az*s,bX=bx*s,bY=by*s,bZ=bz*s;
        for (int p=-1;p<=1;p+=2) for (int q=-1;q<=1;q+=2) {
            float pX=p*aX,pY=p*aY,pZ=p*aZ,qX=q*bX,qY=q*bY,qZ=q*bZ;
            v.addVertex(pose,x,y,z).setColor(hot);
            v.addVertex(pose,x+pX,y+pY,z+pZ).setColor(edge);
            v.addVertex(pose,x+(pX+qX)*0.70710678f,y+(pY+qY)*0.70710678f,z+(pZ+qZ)*0.70710678f).setColor(edge);
            v.addVertex(pose,x+qX,y+qY,z+qZ).setColor(edge);
        }
    }

    /** Rays with a bright center, transparent tips, and a tapered velocity-aligned comet. */
    public static void flare(VertexConsumer v, PoseStack.Pose pose, float x, float y, float z,
                             float s, float angle, int rgb, float alpha, float rx, float ry, float rz,
                             float ux, float uy, float uz, boolean streak, int tier) {
        if (!Float.isFinite(x+y+z+s+angle+alpha) || s<=0 || alpha<=0) return;
        flareShape(v,pose,x,y,z,s,angle,rgb,alpha,rx,ry,rz,ux,uy,uz,streak,tier,1f);
    }

    private static void flareShape(VertexConsumer v,PoseStack.Pose pose,float x,float y,float z,float s,float angle,
                                   int rgb,float alpha,float rx,float ry,float rz,float ux,float uy,float uz,
                                   boolean streak,int tier,float stretch) {
        float cos=Mth.cos(angle),sin=Mth.sin(angle);
        float ax=rx*cos+ux*sin,ay=ry*cos+uy*sin,az=rz*cos+uz*sin;
        float bx=ux*cos-rx*sin,by=uy*cos-ry*sin,bz=uz*cos-rz*sin;
        int edge=rgb&0xFFFFFF;
        int center=alphaColor(UiTheme.lerpColor(0xFF000000|edge,0xFFFFFFFF,streak?0.42f:0.30f),alpha);
        fan(v,pose,x,y,z,ax,ay,az,bx,by,bz,
                s*(streak?0.75f:1.9f),s*(streak?3.8f*stretch:1.9f),s*0.30f,center,edge);
        fan(v,pose,x,y,z,bx,by,bz,ax,ay,az,
                s*(streak?0.65f:1.9f),s*(streak?0.65f:1.9f),s*0.25f,center,edge);
        if (tier>0) {
            // Broad and faint colored bloom around the hot white center; a third pair of quads at most.
            fan(v,pose,x,y,z,ax,ay,az,bx,by,bz,s*1.3f,s*(streak?2.0f:1.3f),s*1.3f,
                    alphaColor(rgb,alpha*0.24f),edge);
        }
    }
}
