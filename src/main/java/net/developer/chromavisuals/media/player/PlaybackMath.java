package net.developer.chromavisuals.media.player;

/** PCM amplitude and persisted volume must never publish NaN or fabricated levels. */
public final class PlaybackMath {
    private PlaybackMath(){}
    public static float volume(float value){return Float.isFinite(value)?Math.max(0f,Math.min(1f,value)):0.6f;}
    public static float followPeak(float previous,int peak){
        float sample=Math.min(1f,Math.max(0,peak)/32768f);
        float old=Float.isFinite(previous)?Math.max(0f,Math.min(1f,previous)):0f;
        return old*0.6f+sample*0.4f;
    }
}
