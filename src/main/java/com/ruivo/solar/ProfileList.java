package com.ruivo.solar;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// One snapshot per login or data pack reload. The client never consults integrated-server statics.
public record ProfileList(List<Profiles.Spec> entries) implements CustomPacketPayload {
    public static volatile List<ResourceLocation> client = List.of();
    public static volatile Map<ResourceLocation, Profiles.Spec> specs = Map.of();
    static final Type<ProfileList> TYPE = new Type<>(SolarArmor.id("profiles"));
    static final StreamCodec<FriendlyByteBuf, ProfileList> CODEC = ByteBufCodecs.fromCodec(Profiles.Spec.CODEC.listOf())
            .map(ProfileList::new, ProfileList::entries).cast();
    @Override public Type<ProfileList> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("3");
        registrar.playToClient(TYPE, CODEC, (data, ctx) -> install(data.entries));
        registrar.playToClient(RangePreview.TYPE, RangePreview.CODEC,
                (data, ctx) -> com.ruivo.solar.client.CollectorPreview.show(data));
    }
    public static void install(List<Profiles.Spec> entries) {
        client = entries.stream().map(Profiles.Spec::entity).toList();
        specs = entries.stream().collect(Collectors.toUnmodifiableMap(Profiles.Spec::entity, Function.identity()));
    }
    static void send(OnDatapackSyncEvent event) {
        ProfileList list = new ProfileList(Profiles.specs());
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, list));
    }
}
