package net.developer.chromavisuals.module.qol;

public final class QolQaChecks {
    public static void main(String[] args) {
        assert MediaKeyRouting.localPlayback(0xB0);
        assert MediaKeyRouting.localPlayback(0xB1);
        assert MediaKeyRouting.localPlayback(0xB3);
        assert !MediaKeyRouting.localPlayback(0xAD);
        assert !MediaKeyRouting.localPlayback(0xAE);
        assert !MediaKeyRouting.localPlayback(0xAF);
        assert !MediaKeyRouting.localPlayback(0);
    }
}
