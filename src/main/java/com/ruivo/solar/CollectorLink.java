package com.ruivo.solar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;

public record CollectorLink(GlobalPos target, UUID identity) {
    public static final Codec<CollectorLink> CODEC = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.fieldOf("target").forGetter(CollectorLink::target),
            UUIDUtil.CODEC.fieldOf("identity").forGetter(CollectorLink::identity)).apply(i, CollectorLink::new));
    public static final StreamCodec<ByteBuf, CollectorLink> STREAM_CODEC = StreamCodec.composite(
            GlobalPos.STREAM_CODEC, CollectorLink::target, UUIDUtil.STREAM_CODEC, CollectorLink::identity, CollectorLink::new);

    CollectorEntity resolve(MinecraftServer server) {
        var level = server.getLevel(target.dimension());
        if (level == null || !level.isLoaded(target.pos())) return null;
        return level.getBlockEntity(target.pos()) instanceof CollectorEntity be && be.identity().equals(identity) ? be : null;
    }
}
