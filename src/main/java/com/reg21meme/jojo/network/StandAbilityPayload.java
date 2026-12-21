package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: an ability key (Z/X/C/V) was pressed, with the movement keys held at that moment
 * ({@link AbilityInput}). The server decides whether anything happens.
 */
public record StandAbilityPayload(AbilitySlot slot, byte forward, byte strafe) implements CustomPacketPayload {
    public static final Type<StandAbilityPayload> TYPE = new Type<>(CraftingRequiem.id("stand_ability"));
    public static final StreamCodec<ByteBuf, StandAbilityPayload> STREAM_CODEC = StreamCodec.composite(
            AbilitySlot.STREAM_CODEC, StandAbilityPayload::slot,
            ByteBufCodecs.BYTE, StandAbilityPayload::forward,
            ByteBufCodecs.BYTE, StandAbilityPayload::strafe,
            StandAbilityPayload::new);

    public StandAbilityPayload(AbilitySlot slot, AbilityInput input) {
        this(slot, (byte) input.forward(), (byte) input.strafe());
    }

    public AbilityInput input() {
        return new AbilityInput(forward, strafe);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
