package com.juliano.sombras;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Pacote que leva a lista de sombras do jogo para o menu. */
public record Lista(String json) implements CustomPacketPayload {
    public static final Type<Lista> TIPO = new Type<>(ResourceLocation.fromNamespaceAndPath("sombras", "lista"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Lista> CODEC =
            ByteBufCodecs.STRING_UTF8.map(Lista::new, Lista::json).cast();

    @Override
    public Type<? extends CustomPacketPayload> type() { return TIPO; }
}
