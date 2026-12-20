package net.chakrajutsu.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.ChakraJutsuMod;

/**
 * Клиент → сервер: слот «в зубах». HAND — клавиша: предмет в руке и в зубах меняются; TAKE — ПКМ пустой рукой: из зубов в руку;
 * CLICK — щелчок по слоту в инвентаре; QUICK — с Shift; CREATIVE — щелчок в творческом инвентаре (там предмет на курсоре знает
 * только клиент, он и присылает его в stack); SLOT — клавиша над ячейкой окна: slot — её номер в меню, BAG — её место в инвентаре.
 */
public record TeethActionPayload(int kind, ItemStack stack, int slot) implements CustomPacketPayload {
    public static final int HAND = 0, TAKE = 1, CLICK = 2, QUICK = 3, CREATIVE = 4, SLOT = 5, BAG = 6;
    public static final Type<TeethActionPayload> TYPE = new Type<>(ChakraJutsuMod.id("teeth_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TeethActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TeethActionPayload::kind, ItemStack.OPTIONAL_STREAM_CODEC, TeethActionPayload::stack, ByteBufCodecs.VAR_INT, TeethActionPayload::slot,
            TeethActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
