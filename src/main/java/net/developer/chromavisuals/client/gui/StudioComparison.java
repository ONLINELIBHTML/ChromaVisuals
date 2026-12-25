package net.developer.chromavisuals.client.gui;

import java.util.function.IntConsumer;

/**
 * Menu-only draft. It owns no references to live modules or config, so leaving the
 * panel (even via disconnect/resize) cannot strand a temporary preset in the world.
 */
public final class StudioComparison {
    private static final int[] MASK = {6, 31, 63};
    private static final int[] PALETTE = {2, 0, 3};
    private int draft = -1;
    private boolean after;

    public int draft() { return draft; }
    public boolean showingDraft() { return after && draft >= 0; }
    public static int presetMask(int id) { return MASK[id]; }
    public static int presetPalette(int id) { return PALETTE[id]; }

    public void select(int id) {
        if (id < 0 || id >= MASK.length) return;
        draft = id;
        after = true;
    }

    public void side(boolean b) { after = b && draft >= 0; }
    public void cancel() { draft = -1; after = false; }
    public int mask(int current) { return showingDraft() ? presetMask(draft) : current; }
    public int palette(int current) { return showingDraft() ? presetPalette(draft) : current; }

    /** One explicit Apply = one ordinary (undoable) Studio edit. */
    public void apply(IntConsumer commit) {
        if (draft < 0) return;
        int id = draft;
        commit.accept(id);
        cancel();
    }
}
