package net.developer.chromavisuals.client.render;

/**
 * Render-thread-only identity guard for GPU resources owned by a particular client world.
 * True means the previous session must be retired, before any resource can be reused.
 */
public final class RenderSessionOwner {
    private Object connection;
    private Object level;

    public boolean observe(Object connection, Object level) {
        // A connection without a loaded client level must not be an owner.
        if (level == null) connection = null;
        if (this.connection == connection && this.level == level) return false;
        boolean retire = this.level != null;
        this.connection = connection;
        this.level = level;
        return retire;
    }

    public boolean disconnect(Object handler) {
        if (handler == null || connection != handler) return false;
        clear();
        return true;
    }

    public void clear() {
        connection = null;
        level = null;
    }
}
