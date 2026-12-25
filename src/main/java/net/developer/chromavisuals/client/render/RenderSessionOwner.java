package net.developer.chromavisuals.client.render;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Render-thread-only identity guard for GPU resources owned by a particular client world.
 * True means the previous session must be retired, before any resource can be reused.
 */
public final class RenderSessionOwner {
    private Object connection;
    private Object level;
    // Do not retain old network handlers/worlds just to reject late renderer callbacks.
    private final List<WeakReference<Object>> disconnected = new ArrayList<>();

    public boolean observe(Object connection, Object level) {
        // A connection without a loaded client level must not be an owner.
        if (level == null) connection = null;
        if (this.connection == connection && this.level == level) return false;
        boolean retire = this.level != null;
        this.connection = connection;
        this.level = level;
        return retire;
    }

    /**
     * World-render ownership is stricter than a general resource cache: a level
     * without a live connection, or a callback after DISCONNECT, cannot allocate.
     * A different level on the same still-connected handler remains valid.
     */
    public boolean observeConnected(Object connection, Object level) {
        if (connection == null || level == null || wasDisconnected(connection)) {
            return observe(null, null);
        }
        return observe(connection, level);
    }

    public boolean active() {
        return connection != null && level != null;
    }

    private boolean wasDisconnected(Object handler) {
        boolean found = false;
        for (int i = disconnected.size() - 1; i >= 0; i--) {
            Object previous = disconnected.get(i).get();
            if (previous == null) disconnected.remove(i);
            else if (previous == handler) found = true;
        }
        return found;
    }

    public boolean disconnect(Object handler) {
        if (handler == null) return false;
        // A late disconnect can follow a level-null tick; still remember that
        // handler so no final old-world render can resurrect it.
        if (!wasDisconnected(handler)) disconnected.add(new WeakReference<>(handler));
        if (connection != handler) return false;
        connection = null;
        level = null;
        return true;
    }

    public void clear() {
        connection = null;
        level = null;
        disconnected.clear();
    }
}
