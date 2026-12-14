package net.chakrajutsu.network;

import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сервер → клиент: свой клан для меню (пустое имя — клана нет), кто в нём, куда зовут (пусто — никуда) и кого можно позвать. */
public record ClanPayload(String name, List<Member> members, String invite, List<String> free) implements CustomPacketPayload {
    public record Member(String name, boolean online) {
        static final StreamCodec<ByteBuf, Member> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Member::name,
                ByteBufCodecs.BOOL, Member::online,
                Member::new);
    }

    public static final ClanPayload NONE = new ClanPayload("", List.of(), "", List.of());
    public static final Type<ClanPayload> TYPE = new Type<>(ChakraJutsuMod.id("clan"));
    public static final StreamCodec<ByteBuf, ClanPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ClanPayload::name,
            Member.STREAM_CODEC.apply(ByteBufCodecs.list()), ClanPayload::members,
            ByteBufCodecs.STRING_UTF8, ClanPayload::invite,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ClanPayload::free,
            ClanPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}