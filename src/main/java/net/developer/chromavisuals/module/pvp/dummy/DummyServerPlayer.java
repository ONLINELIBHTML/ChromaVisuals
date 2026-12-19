package net.developer.chromavisuals.module.pvp.dummy;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.GameType;

/**
 * Манекен Fake Player в одиночной игре: настоящий игрок на встроенном сервере.
 * Поэтому по нему работает всё как по живому игроку: ванильное отбрасывание, криты,
 * копьё, булава, заряд ветра, взрывы кристаллов, тотемы, его можно толкать телом.
 * Поведение (поворот к вам, лечение, снаряжение) задаёт {@link Brain}.
 */
public final class DummyServerPlayer extends ServerPlayer {

    /** Чем управляется манекен; вызывается в потоке сервера. */
    public interface Brain {
        void tick(DummyServerPlayer dummy);

        /** true - смерть обработана (манекен встал), false - убрать манекен. */
        boolean onDeath(DummyServerPlayer dummy, DamageSource source);

        boolean knockback();
    }

    private final Brain brain;
    /** Тиков с последнего полученного урона. */
    public int sinceHurt = 100;
    /** Скорость от удара, которую надо применить (см. {@link DummyConnection}). */
    volatile net.minecraft.world.phys.Vec3 pendingMotion;

    private DummyServerPlayer(MinecraftServer server, ServerLevel level, GameProfile profile, Brain brain) {
        super(server, level, profile, ClientInformation.createDefault());
        this.brain = brain;
    }

    /** Создаёт манекен и вводит его в мир как обычного игрока. Только в потоке сервера. */
    public static DummyServerPlayer spawn(MinecraftServer server, ServerLevel level, GameProfile profile, Brain brain,
                                          double x, double y, double z, float yaw) {
        DummyServerPlayer p = new DummyServerPlayer(server, level, profile, brain);
        DummyConnection connection = new DummyConnection();
        server.getPlayerList().placeNewPlayer(connection, p, CommonListenerCookie.createInitial(profile, false));
        p.teleportTo(level, x, y, z, java.util.Set.of(), yaw, 0f, true);
        p.setGameMode(GameType.SURVIVAL);
        p.setHealth(p.getMaxHealth());
        p.unsetRemoved();
        // клиента нет, поэтому сами говорим, что он "загрузился": иначе игрок неуязвим
        p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        connection.owner = p;
        return p;
    }

    public void removeFromWorld() {
        MinecraftServer server = this.level().getServer();
        if (server != null && server.getPlayerList().getPlayer(this.getUUID()) == this) {
            server.getPlayerList().remove(this);
        }
    }

    @Override
    public void tick() {
        // позицию считает сам сервер, клиента нет: раз в полсекунды запоминаем её как верную
        if (this.tickCount % 10 == 0) {
            this.connection.resetPosition();
            this.level().getChunkSource().move(this);
        }
        this.sinceHurt++;
        net.minecraft.world.phys.Vec3 motion = this.pendingMotion;
        if (motion != null) {
            this.pendingMotion = null;
            if (this.brain.knockback()) {
                this.setDeltaMovement(motion);
                this.needsSync = true;
            }
        }
        try {
            this.brain.tick(this);
            super.tick();
            this.doTick();
        } catch (NullPointerException ignored) {
            // мир выгружается
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            this.sinceHurt = 0;
        }
        return hurt;
    }

    /** Взрыв (заряд ветра, кристалл) толкает так; без урона это всё равно "удар": не идти сразу домой. */
    @Override
    public void push(net.minecraft.world.phys.Vec3 impulse) {
        if (!this.brain.knockback()) {
            return;
        }
        super.push(impulse);
        this.sinceHurt = 0;
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (this.brain.knockback()) {
            super.knockback(strength, x, z);
        }
    }

    @Override
    public void die(DamageSource source) {
        // без выпадения вещей, экрана смерти и сообщений: манекен просто встаёт заново
        if (!this.brain.onDeath(this, source)) {
            this.removeFromWorld();
        }
    }

    /** Движением манекена управляет сервер (клиента у него нет), поэтому работает физика: отлёт, толчки. */
    @Override
    public boolean isClientAuthoritative() {
        return false;
    }

    @Override
    public String getIpAddress() {
        return "127.0.0.1";
    }
}
