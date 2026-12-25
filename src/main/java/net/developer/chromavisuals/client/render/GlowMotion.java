package net.developer.chromavisuals.client.render;

/** Pure motion/packing helpers shared with regression checks. */
final class GlowMotion {
    private GlowMotion() {}
    static float travel(float decay,float dt) {
        return decay > 0.0001f ? (float)(-Math.expm1(-decay*dt)/decay) : dt;
    }
    static float retention(float decay,float travel) {
        return Math.max(0f,1f-decay*travel);
    }
    static float verticalTravel(float velocity,float gravity,float dt) {
        return velocity*dt-2f*gravity*dt*dt;
    }
    static int alphaColor(int rgb,float alpha) {
        return (Math.max(0,Math.min(255,Math.round(alpha*255f)))<<24)|(rgb&0xFFFFFF);
    }
}
