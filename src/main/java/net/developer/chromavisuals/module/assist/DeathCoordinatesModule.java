package net.developer.chromavisuals.module.assist;

public class DeathCoordinatesModule extends AssistModule {

    public DeathCoordinatesModule() {
        super("Death Coordinates", "Where you last died", false);
    }

    @Override
    public String line() {
        if (!DeathTracker.hasDeathPoint()) {
            return "Death: no data";
        }

        return String.format("Death: %.0f, %.0f, %.0f", DeathTracker.x(), DeathTracker.y(), DeathTracker.z());
    }
}
