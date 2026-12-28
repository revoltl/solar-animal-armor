package com.ruivo.solar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RangePreview(BlockPos center, List<Integer> entities) implements CustomPacketPayload {
    static final Type<RangePreview> TYPE = new Type<>(SolarArmor.id("range_preview"));
    static final StreamCodec<FriendlyByteBuf, RangePreview> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RangePreview::center,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), RangePreview::entities, RangePreview::new);
    @Override public Type<RangePreview> type() { return TYPE; }
}
