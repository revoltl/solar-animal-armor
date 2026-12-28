package com.ruivo.solar;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record ProfileList(List<ResourceLocation> animals) implements CustomPacketPayload {
    public static volatile List<ResourceLocation> client = List.of();
    static final Type<ProfileList> TYPE = new Type<>(SolarArmor.id("profiles"));
    static final StreamCodec<FriendlyByteBuf, ProfileList> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), ProfileList::animals, ProfileList::new);
    @Override public Type<ProfileList> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (data, ctx) -> client = data.animals);
    }
    static void send(OnDatapackSyncEvent event) {
        ProfileList list = new ProfileList(Profiles.ids());
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, list));
    }
}
