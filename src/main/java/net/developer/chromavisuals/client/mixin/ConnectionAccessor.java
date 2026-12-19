package net.developer.chromavisuals.client.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Доступ к каналу соединения: манекену Fake Player нужен пустой канал. */
@Mixin(Connection.class)
public interface ConnectionAccessor {

    @Accessor("channel")
    void chromavisuals$setChannel(Channel channel);
}
