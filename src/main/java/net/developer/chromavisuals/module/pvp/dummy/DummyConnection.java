package net.developer.chromavisuals.module.pvp.dummy;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.developer.chromavisuals.client.mixin.ConnectionAccessor;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;

/**
 * Соединение манекена: настоящего клиента за ним нет, поэтому всё, что сервер ему шлёт,
 * просто выбрасывается. Пустой канал нужен, чтобы игра считала соединение открытым.
 */
public final class DummyConnection extends Connection {

    /** Чей это канал: отлёт от удара сервер шлёт "клиенту" пакетом, его применяем сами. */
    DummyServerPlayer owner;

    public DummyConnection() {
        super(PacketFlow.SERVERBOUND);
        ((ConnectionAccessor) (Object) this).chromavisuals$setChannel(new EmbeddedChannel());
    }

    @Override
    public void send(Packet<?> packet) {
        this.take(packet);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener) {
        this.take(packet);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        this.take(packet);
    }

    private void take(Packet<?> packet) {
        DummyServerPlayer p = this.owner;
        if (p != null && packet instanceof ClientboundSetEntityMotionPacket motion && motion.id() == p.getId()) {
            // после удара сервер возвращает игроку старую скорость и шлёт новую клиенту,
            // а клиента у манекена нет: применяем её сами на следующем тике
            p.pendingMotion = motion.movement();
        }
    }

    @Override
    public void setListenerForServerboundHandshake(PacketListener listener) {
    }

    @Override
    public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocol, T listener) {
    }

    @Override
    public void setupOutboundProtocol(ProtocolInfo<?> protocol) {
    }

    @Override
    public void handleDisconnection() {
    }
}
